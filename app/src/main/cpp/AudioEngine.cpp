#include "AudioEngine.h"

#include <android/log.h>
#include <algorithm>
#include <cmath>

#define LOG_TAG "AudioStudioEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace audiostudio {

namespace {
constexpr float kInvInt16 = 1.0f / 32768.0f;
constexpr float kPi = 3.14159265358979323846f;

inline float softLimit(float x) {
    float absX = std::abs(x);
    if (absX <= 0.90f) return x;
    float sign = (x >= 0.0f) ? 1.0f : -1.0f;
    return sign * (0.90f + 0.10f * std::tanh((absX - 0.90f) / 0.10f));
}

inline int16_t floatToInt16(float x) {
    float clamped = std::clamp(softLimit(x), -1.0f, 1.0f);
    int val = static_cast<int>(std::lrintf(clamped * 32767.0f));
    return static_cast<int16_t>(std::clamp(val, -32768, 32767));
}
} // namespace

AudioEngine::AudioEngine() {
    mInL.assign(kMaxScratchInputFrames, 0.0f);
    mInR.assign(kMaxScratchInputFrames, 0.0f);
    mOutL.assign(kMaxScratchOutputFrames, 0.0f);
    mOutR.assign(kMaxScratchOutputFrames, 0.0f);
    mStretch.presetDefault(2, 44100.0f, true);
    mEq.configure(44100);
}

AudioEngine::~AudioEngine() {
    pause();
    closeStream();
}

void AudioEngine::beginTrackLoad(int sampleRate, int channels) {
    pause();
    std::lock_guard<std::mutex> lock(mBufferMutex);
    mPendingPcmStereo.clear();
    mPendingSampleRate = std::clamp(sampleRate, 8000, 192000);
    mPendingChannels = std::clamp(channels, 1, 2);
}

void AudioEngine::appendPcmChunk(const int16_t *interleaved, int numFrames) {
    if (!interleaved || numFrames <= 0) return;
    std::lock_guard<std::mutex> lock(mBufferMutex);
    size_t oldSize = mPendingPcmStereo.size();
    mPendingPcmStereo.resize(oldSize + static_cast<size_t>(numFrames) * 2);
    int16_t *dst = mPendingPcmStereo.data() + oldSize;

    if (mPendingChannels == 1) {
        for (int i = 0; i < numFrames; ++i) {
            int16_t s = interleaved[i];
            dst[i * 2] = s;
            dst[i * 2 + 1] = s;
        }
    } else {
        std::copy(interleaved, interleaved + numFrames * 2, dst);
    }
}

void AudioEngine::finishTrackLoad() {
    int newRate = 44100;
    {
        std::lock_guard<std::mutex> lock(mBufferMutex);
        mPcmStereo.swap(mPendingPcmStereo);
        mPendingPcmStereo.clear();
        mUndoStack.clear();
        newRate = mPendingSampleRate;
        int64_t frames = static_cast<int64_t>(mPcmStereo.size() / 2);
        mTotalFrames.store(frames, std::memory_order_release);
        mSampleRate.store(newRate, std::memory_order_release);
        mPlayhead = 0.0;
        mCurrentFrame.store(0, std::memory_order_release);
        mInputPhaseAcc = 0.0;
        mReachedEnd.store(false, std::memory_order_release);
    }

    {
        std::lock_guard<std::mutex> pLock(mParamMutex);
        mParams.abLoopEnabled = false;
        mParams.loopStartFrame = 0;
        mParams.loopEndFrame = mTotalFrames.load(std::memory_order_acquire);
    }

    mStretch.presetDefault(2, static_cast<float>(newRate), true);
    mEq.configure(newRate);
    mNeedStretchReset.store(true, std::memory_order_release);

    // Reopen stream if sample rate changed
    std::lock_guard<std::mutex> sLock(mStreamMutex);
    if (mStream && mStream->getSampleRate() != newRate) {
        closeStream();
    }
}

void AudioEngine::clearTrack() {
    pause();
    std::lock_guard<std::mutex> lock(mBufferMutex);
    mPcmStereo.clear();
    mPendingPcmStereo.clear();
    mUndoStack.clear();
    mTotalFrames.store(0, std::memory_order_release);
    mCurrentFrame.store(0, std::memory_order_release);
    mPlayhead = 0.0;
}

bool AudioEngine::trimRange(int64_t startFrame, int64_t endFrame) {
    bool wasPlaying = isPlaying();
    pause();

    std::lock_guard<std::mutex> lock(mBufferMutex);
    int64_t total = static_cast<int64_t>(mPcmStereo.size() / 2);
    if (total <= 0) return false;

    int64_t s = std::clamp(startFrame, int64_t{0}, total - 1);
    int64_t e = std::clamp(endFrame, s + 1, total);
    if (e - s < 64) return false;

    if (mUndoStack.size() >= kMaxUndoDepth) {
        mUndoStack.erase(mUndoStack.begin());
    }
    mUndoStack.push_back(mPcmStereo);

    std::vector<int16_t> trimmed(
        mPcmStereo.begin() + s * 2,
        mPcmStereo.begin() + e * 2);
    mPcmStereo.swap(trimmed);

    int64_t newTotal = static_cast<int64_t>(mPcmStereo.size() / 2);
    mTotalFrames.store(newTotal, std::memory_order_release);
    mPlayhead = 0.0;
    mCurrentFrame.store(0, std::memory_order_release);
    mInputPhaseAcc = 0.0;
    mNeedStretchReset.store(true, std::memory_order_release);

    {
        std::lock_guard<std::mutex> pLock(mParamMutex);
        mParams.loopStartFrame = 0;
        mParams.loopEndFrame = newTotal;
        mParams.abLoopEnabled = false;
    }

    if (wasPlaying) play();
    return true;
}

bool AudioEngine::cutRange(int64_t startFrame, int64_t endFrame) {
    bool wasPlaying = isPlaying();
    pause();

    std::lock_guard<std::mutex> lock(mBufferMutex);
    int64_t total = static_cast<int64_t>(mPcmStereo.size() / 2);
    if (total <= 0) return false;

    int64_t s = std::clamp(startFrame, int64_t{0}, total - 1);
    int64_t e = std::clamp(endFrame, s + 1, total);
    int64_t remaining = total - (e - s);
    if (remaining < 64) return false;

    if (mUndoStack.size() >= kMaxUndoDepth) {
        mUndoStack.erase(mUndoStack.begin());
    }
    mUndoStack.push_back(mPcmStereo);

    std::vector<int16_t> result;
    result.reserve(static_cast<size_t>(remaining) * 2);
    if (s > 0) {
        result.insert(result.end(), mPcmStereo.begin(), mPcmStereo.begin() + s * 2);
    }
    if (e < total) {
        result.insert(result.end(), mPcmStereo.begin() + e * 2, mPcmStereo.end());
    }

    // Smooth 2ms splice crossfade around cut point to avoid audible click
    int spliceCrossfade = std::min<int>(88, static_cast<int>(std::min(s, total - e)));
    if (spliceCrossfade > 4 && s > spliceCrossfade && (e + spliceCrossfade) <= total) {
        for (int i = 0; i < spliceCrossfade; ++i) {
            float alpha = static_cast<float>(i) / static_cast<float>(spliceCrossfade);
            int64_t idx = (s - spliceCrossfade / 2 + i);
            if (idx >= 0 && idx < remaining) {
                float preL = static_cast<float>(mPcmStereo[(s - spliceCrossfade + i) * 2]);
                float preR = static_cast<float>(mPcmStereo[(s - spliceCrossfade + i) * 2 + 1]);
                float postL = static_cast<float>(mPcmStereo[(e + i) * 2]);
                float postR = static_cast<float>(mPcmStereo[(e + i) * 2 + 1]);
                result[idx * 2] = static_cast<int16_t>(preL * (1.0f - alpha) + postL * alpha);
                result[idx * 2 + 1] = static_cast<int16_t>(preR * (1.0f - alpha) + postR * alpha);
            }
        }
    }

    mPcmStereo.swap(result);
    int64_t newTotal = static_cast<int64_t>(mPcmStereo.size() / 2);
    mTotalFrames.store(newTotal, std::memory_order_release);
    int64_t clampedPos = std::clamp(s, int64_t{0}, newTotal - 1);
    mPlayhead = static_cast<double>(clampedPos);
    mCurrentFrame.store(clampedPos, std::memory_order_release);
    mInputPhaseAcc = 0.0;
    mNeedStretchReset.store(true, std::memory_order_release);

    {
        std::lock_guard<std::mutex> pLock(mParamMutex);
        mParams.loopStartFrame = 0;
        mParams.loopEndFrame = newTotal;
        mParams.abLoopEnabled = false;
    }

    if (wasPlaying) play();
    return true;
}

bool AudioEngine::undoEdit() {
    bool wasPlaying = isPlaying();
    pause();

    std::lock_guard<std::mutex> lock(mBufferMutex);
    if (mUndoStack.empty()) return false;

    mPcmStereo.swap(mUndoStack.back());
    mUndoStack.pop_back();

    int64_t newTotal = static_cast<int64_t>(mPcmStereo.size() / 2);
    mTotalFrames.store(newTotal, std::memory_order_release);
    mPlayhead = 0.0;
    mCurrentFrame.store(0, std::memory_order_release);
    mInputPhaseAcc = 0.0;
    mNeedStretchReset.store(true, std::memory_order_release);

    {
        std::lock_guard<std::mutex> pLock(mParamMutex);
        mParams.loopStartFrame = 0;
        mParams.loopEndFrame = newTotal;
        mParams.abLoopEnabled = false;
    }

    if (wasPlaying) play();
    return true;
}

bool AudioEngine::canUndo() const {
    std::lock_guard<std::mutex> lock(mBufferMutex);
    return !mUndoStack.empty();
}

std::vector<float> AudioEngine::computeWaveformPeaks(int numBuckets) const {
    if (numBuckets <= 0) return {};
    std::lock_guard<std::mutex> lock(mBufferMutex);
    int64_t total = static_cast<int64_t>(mPcmStereo.size() / 2);
    std::vector<float> peaks(static_cast<size_t>(numBuckets), 0.0f);
    if (total <= 0) return peaks;

    double framesPerBucket = static_cast<double>(total) / static_cast<double>(numBuckets);
    float globalMax = 0.001f;

    for (int b = 0; b < numBuckets; ++b) {
        int64_t startF = static_cast<int64_t>(std::floor(b * framesPerBucket));
        int64_t endF = static_cast<int64_t>(std::ceil((b + 1) * framesPerBucket));
        startF = std::clamp(startF, int64_t{0}, total - 1);
        endF = std::clamp(endF, startF + 1, total);

        int64_t step = std::max<int64_t>(1, (endF - startF) / 64);
        float maxAmp = 0.0f;
        for (int64_t f = startF; f < endF; f += step) {
            float l = std::abs(static_cast<float>(mPcmStereo[f * 2])) * kInvInt16;
            float r = std::abs(static_cast<float>(mPcmStereo[f * 2 + 1])) * kInvInt16;
            float m = std::max(l, r);
            if (m > maxAmp) maxAmp = m;
        }
        peaks[static_cast<size_t>(b)] = maxAmp;
        if (maxAmp > globalMax) globalMax = maxAmp;
    }

    // Gentle normalization so quiet tracks still show clear readable waveforms
    float normScale = (globalMax < 0.85f && globalMax > 0.05f) ? (0.90f / globalMax) : 1.0f;
    for (float &p : peaks) {
        p = std::clamp(p * normScale, 0.04f, 1.0f);
    }
    return peaks;
}

bool AudioEngine::openStreamLocked() {
    if (mStream && mStream->getState() != oboe::StreamState::Closed) {
        return true;
    }

    int sr = mSampleRate.load(std::memory_order_acquire);
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Shared)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setSampleRate(sr)
        ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    oboe::Result result = builder.openStream(mStream);
    if (result != oboe::Result::OK) {
        LOGE("Failed to open Oboe stream: %s", oboe::convertToText(result));
        mStream.reset();
        return false;
    }
    LOGI("Opened Oboe stream at %d Hz, burst=%d",
         mStream->getSampleRate(), mStream->getFramesPerBurst());
    return true;
}

void AudioEngine::closeStream() {
    std::shared_ptr<oboe::AudioStream> stream;
    {
        std::lock_guard<std::mutex> lock(mStreamMutex);
        stream = mStream;
        mStream.reset();
    }
    if (stream) {
        stream->stop();
        stream->close();
    }
}

bool AudioEngine::play() {
    if (mTotalFrames.load(std::memory_order_acquire) <= 0) return false;

    std::lock_guard<std::mutex> lock(mStreamMutex);
    if (!openStreamLocked()) return false;

    mReachedEnd.store(false, std::memory_order_release);
    mIsPlaying.store(true, std::memory_order_release);

    if (mStream->getState() != oboe::StreamState::Started) {
        oboe::Result res = mStream->requestStart();
        if (res != oboe::Result::OK) {
            LOGE("Oboe requestStart failed: %s", oboe::convertToText(res));
            mIsPlaying.store(false, std::memory_order_release);
            return false;
        }
    }
    return true;
}

void AudioEngine::pause() {
    mIsPlaying.store(false, std::memory_order_release);
    std::lock_guard<std::mutex> lock(mStreamMutex);
    if (mStream && mStream->getState() == oboe::StreamState::Started) {
        mStream->requestPause();
    }
}

void AudioEngine::seekToFrame(int64_t frame) {
    int64_t total = mTotalFrames.load(std::memory_order_acquire);
    if (total <= 0) return;
    int64_t clamped = std::clamp(frame, int64_t{0}, total - 1);
    mPlayhead = static_cast<double>(clamped);
    mCurrentFrame.store(clamped, std::memory_order_release);
    mInputPhaseAcc = 0.0;
    mNeedStretchReset.store(true, std::memory_order_release);
}

void AudioEngine::setSpeed(float speed) {
    std::lock_guard<std::mutex> lock(mParamMutex);
    mParams.speed = std::clamp(speed, 0.25f, 4.0f);
}

void AudioEngine::setPitchSemitones(float semitones) {
    std::lock_guard<std::mutex> lock(mParamMutex);
    mParams.pitchSemitones = std::clamp(semitones, -12.0f, 12.0f);
}

void AudioEngine::setVarispeed(bool enabled) {
    std::lock_guard<std::mutex> lock(mParamMutex);
    if (mParams.varispeed != enabled) {
        mParams.varispeed = enabled;
        mNeedStretchReset.store(true, std::memory_order_release);
    }
}

void AudioEngine::setVolume(float volume) {
    std::lock_guard<std::mutex> lock(mParamMutex);
    mParams.volume = std::clamp(volume, 0.0f, 1.5f);
}

void AudioEngine::setReversed(bool reversed) {
    std::lock_guard<std::mutex> lock(mParamMutex);
    if (mParams.reversed != reversed) {
        mParams.reversed = reversed;
        mNeedStretchReset.store(true, std::memory_order_release);
    }
}

void AudioEngine::setAbLoop(bool enabled, int64_t startFrame, int64_t endFrame) {
    int64_t total = mTotalFrames.load(std::memory_order_acquire);
    std::lock_guard<std::mutex> lock(mParamMutex);
    mParams.abLoopEnabled = enabled && (total > 0);
    if (total > 0) {
        int64_t s = std::clamp(startFrame, int64_t{0}, total - 1);
        int64_t e = std::clamp(endFrame, s + 1, total);
        mParams.loopStartFrame = s;
        mParams.loopEndFrame = e;
    } else {
        mParams.loopStartFrame = 0;
        mParams.loopEndFrame = 0;
    }
}

void AudioEngine::setRepeatOne(bool repeatOne) {
    std::lock_guard<std::mutex> lock(mParamMutex);
    mParams.repeatOne = repeatOne;
}

void AudioEngine::setFadeDurations(float fadeInSec, float fadeOutSec) {
    std::lock_guard<std::mutex> lock(mParamMutex);
    mParams.fadeInSeconds = std::clamp(fadeInSec, 0.0f, 15.0f);
    mParams.fadeOutSeconds = std::clamp(fadeOutSec, 0.0f, 15.0f);
}

void AudioEngine::setEqBandGains(const std::array<float, BiquadEq::kNumBands> &gainsDb) {
    std::lock_guard<std::mutex> lock(mParamMutex);
    mParams.eqGainsDb = gainsDb;
}

void AudioEngine::sampleFrameWithFade(
    const std::vector<int16_t> &pcm,
    int64_t totalFrames,
    double fractionalFrame,
    float fadeInFrames,
    float fadeOutFrames,
    float &outL,
    float &outR) const {

    if (totalFrames <= 0) {
        outL = 0.0f;
        outR = 0.0f;
        return;
    }

    double clamped = std::clamp(fractionalFrame, 0.0, static_cast<double>(totalFrames - 1));
    int64_t idx0 = static_cast<int64_t>(std::floor(clamped));
    int64_t idx1 = std::min(idx0 + 1, totalFrames - 1);
    float frac = static_cast<float>(clamped - static_cast<double>(idx0));

    float l0 = static_cast<float>(pcm[idx0 * 2]) * kInvInt16;
    float r0 = static_cast<float>(pcm[idx0 * 2 + 1]) * kInvInt16;
    float l1 = static_cast<float>(pcm[idx1 * 2]) * kInvInt16;
    float r1 = static_cast<float>(pcm[idx1 * 2 + 1]) * kInvInt16;

    float l = l0 + (l1 - l0) * frac;
    float r = r0 + (r1 - r0) * frac;

    float env = 1.0f;
    if (fadeInFrames > 1.0f && clamped < fadeInFrames) {
        float t = static_cast<float>(clamped) / fadeInFrames;
        env *= 0.5f * (1.0f - std::cos(kPi * t));
    }
    if (fadeOutFrames > 1.0f) {
        double distFromEnd = static_cast<double>(totalFrames - 1) - clamped;
        if (distFromEnd < fadeOutFrames) {
            float t = std::max(0.0f, static_cast<float>(distFromEnd) / fadeOutFrames);
            env *= 0.5f * (1.0f - std::cos(kPi * t));
        }
    }

    outL = l * env;
    outR = r * env;
}

oboe::DataCallbackResult AudioEngine::onAudioReady(
    oboe::AudioStream *audioStream,
    void *audioData,
    int32_t numFrames) {

    float *output = static_cast<float *>(audioData);
    std::fill(output, output + numFrames * 2, 0.0f);

    if (!mIsPlaying.load(std::memory_order_acquire)) {
        return oboe::DataCallbackResult::Continue;
    }

    std::unique_lock<std::mutex> bufLock(mBufferMutex, std::try_to_lock);
    if (!bufLock.owns_lock() || mPcmStereo.empty()) {
        return oboe::DataCallbackResult::Continue;
    }

    DspParams params;
    {
        std::unique_lock<std::mutex> pLock(mParamMutex, std::try_to_lock);
        if (pLock.owns_lock()) {
            params = mParams;
        } else {
            return oboe::DataCallbackResult::Continue;
        }
    }

    int64_t totalFrames = static_cast<int64_t>(mPcmStereo.size() / 2);
    int sr = mSampleRate.load(std::memory_order_acquire);
    float fadeInFrames = params.fadeInSeconds * static_cast<float>(sr);
    float fadeOutFrames = params.fadeOutSeconds * static_cast<float>(sr);

    int64_t rangeStart = params.abLoopEnabled
        ? std::clamp(params.loopStartFrame, int64_t{0}, totalFrames - 1)
        : 0;
    int64_t rangeEnd = params.abLoopEnabled
        ? std::clamp(params.loopEndFrame, rangeStart + 1, totalFrames)
        : totalFrames;

    if (mNeedStretchReset.exchange(false, std::memory_order_acq_rel)) {
        mStretch.reset();
        mEq.reset();
        mInputPhaseAcc = 0.0;
    }

    int framesRemaining = numFrames;
    int outOffset = 0;
    bool stoppedAtEnd = false;

    while (framesRemaining > 0 && !stoppedAtEnd) {
        int chunk = std::min(framesRemaining, kMaxScratchOutputFrames);

        if (params.varispeed) {
            // Linked Speed + Pitch via high-precision fractional resampling
            double step = (params.reversed ? -1.0 : 1.0) * static_cast<double>(params.speed);
            for (int i = 0; i < chunk; ++i) {
                if (!params.reversed && mPlayhead >= static_cast<double>(rangeEnd)) {
                    if (params.abLoopEnabled || params.repeatOne) {
                        mPlayhead = static_cast<double>(rangeStart);
                    } else {
                        mOutL[i] = 0.0f;
                        mOutR[i] = 0.0f;
                        stoppedAtEnd = true;
                        continue;
                    }
                } else if (params.reversed && mPlayhead < static_cast<double>(rangeStart)) {
                    if (params.abLoopEnabled || params.repeatOne) {
                        mPlayhead = static_cast<double>(rangeEnd - 1);
                    } else {
                        mOutL[i] = 0.0f;
                        mOutR[i] = 0.0f;
                        stoppedAtEnd = true;
                        continue;
                    }
                }

                sampleFrameWithFade(
                    mPcmStereo, totalFrames, mPlayhead,
                    fadeInFrames, fadeOutFrames,
                    mOutL[i], mOutR[i]);
                mPlayhead += step;
            }
        } else if (std::abs(params.speed - 1.0f) < 0.002f &&
                   std::abs(params.pitchSemitones) < 0.02f) {
            // Bit-clean unity speed & pitch path
            double step = params.reversed ? -1.0 : 1.0;
            for (int i = 0; i < chunk; ++i) {
                if (!params.reversed && mPlayhead >= static_cast<double>(rangeEnd)) {
                    if (params.abLoopEnabled || params.repeatOne) {
                        mPlayhead = static_cast<double>(rangeStart);
                    } else {
                        mOutL[i] = 0.0f;
                        mOutR[i] = 0.0f;
                        stoppedAtEnd = true;
                        continue;
                    }
                } else if (params.reversed && mPlayhead < static_cast<double>(rangeStart)) {
                    if (params.abLoopEnabled || params.repeatOne) {
                        mPlayhead = static_cast<double>(rangeEnd - 1);
                    } else {
                        mOutL[i] = 0.0f;
                        mOutR[i] = 0.0f;
                        stoppedAtEnd = true;
                        continue;
                    }
                }

                sampleFrameWithFade(
                    mPcmStereo, totalFrames, mPlayhead,
                    fadeInFrames, fadeOutFrames,
                    mOutL[i], mOutR[i]);
                mPlayhead += step;
            }
        } else {
            // Signalsmith Stretch for independent Speed (0.25x..4.0x) and Pitch (-12..+12 st)
            if (std::abs(params.pitchSemitones - mLastPitchForStretch) > 0.01f) {
                mStretch.setTransposeSemitones(params.pitchSemitones, 8000.0f / static_cast<float>(sr));
                mLastPitchForStretch = params.pitchSemitones;
            }

            mInputPhaseAcc += static_cast<double>(chunk) * static_cast<double>(params.speed);
            int inputFrames = std::clamp(
                static_cast<int>(std::floor(mInputPhaseAcc)),
                0,
                kMaxScratchInputFrames);
            mInputPhaseAcc -= static_cast<double>(inputFrames);

            double step = params.reversed ? -1.0 : 1.0;
            for (int i = 0; i < inputFrames; ++i) {
                if (!params.reversed && mPlayhead >= static_cast<double>(rangeEnd)) {
                    if (params.abLoopEnabled || params.repeatOne) {
                        mPlayhead = static_cast<double>(rangeStart);
                    } else {
                        mInL[i] = 0.0f;
                        mInR[i] = 0.0f;
                        stoppedAtEnd = true;
                        continue;
                    }
                } else if (params.reversed && mPlayhead < static_cast<double>(rangeStart)) {
                    if (params.abLoopEnabled || params.repeatOne) {
                        mPlayhead = static_cast<double>(rangeEnd - 1);
                    } else {
                        mInL[i] = 0.0f;
                        mInR[i] = 0.0f;
                        stoppedAtEnd = true;
                        continue;
                    }
                }

                sampleFrameWithFade(
                    mPcmStereo, totalFrames, mPlayhead,
                    fadeInFrames, fadeOutFrames,
                    mInL[i], mInR[i]);
                mPlayhead += step;
            }

            float *inPtrs[2] = {mInL.data(), mInR.data()};
            float *outPtrs[2] = {mOutL.data(), mOutR.data()};
            mStretch.process(inPtrs, inputFrames, outPtrs, chunk);
        }

        // Apply 5-band Equalizer
        mEq.setBandGainsDb(params.eqGainsDb);
        mEq.processBlock(mOutL.data(), mOutR.data(), chunk);

        // Apply Volume + Soft Limiter & interleave to Oboe output
        float vol = params.volume;
        for (int i = 0; i < chunk; ++i) {
            output[(outOffset + i) * 2] = softLimit(mOutL[i] * vol);
            output[(outOffset + i) * 2 + 1] = softLimit(mOutR[i] * vol);
        }

        outOffset += chunk;
        framesRemaining -= chunk;
    }

    int64_t currentPos = std::clamp(
        static_cast<int64_t>(std::llround(mPlayhead)),
        int64_t{0},
        std::max<int64_t>(0, totalFrames - 1));
    mCurrentFrame.store(currentPos, std::memory_order_release);

    if (stoppedAtEnd) {
        mIsPlaying.store(false, std::memory_order_release);
        mReachedEnd.store(true, std::memory_order_release);
    }

    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream *oboeStream, oboe::Result error) {
    LOGE("Oboe stream error after close: %s", oboe::convertToText(error));
    if (error == oboe::Result::ErrorDisconnected && isPlaying()) {
        std::lock_guard<std::mutex> lock(mStreamMutex);
        mStream.reset();
        if (openStreamLocked() && mStream) {
            mStream->requestStart();
        }
    }
}

int64_t AudioEngine::beginOfflineExport(int64_t startFrame, int64_t endFrame) {
    std::lock_guard<std::mutex> eLock(mExportMutex);
    {
        std::lock_guard<std::mutex> bLock(mBufferMutex);
        if (mPcmStereo.empty()) return 0;
        mExport.sourceSnapshot = mPcmStereo;
        mExport.totalSourceFrames = static_cast<int64_t>(mPcmStereo.size() / 2);
        mExport.sampleRate = mSampleRate.load(std::memory_order_acquire);
    }
    {
        std::lock_guard<std::mutex> pLock(mParamMutex);
        mExport.params = mParams;
    }

    int64_t s = std::clamp(startFrame, int64_t{0}, mExport.totalSourceFrames - 1);
    int64_t e = std::clamp(endFrame, s + 1, mExport.totalSourceFrames);
    int64_t span = e - s;
    double speed = std::clamp(static_cast<double>(mExport.params.speed), 0.25, 4.0);
    if (!mExport.params.varispeed) {
        // Signalsmith Stretch changes duration inversely with speed
    }

    mExport.startFrameLimit = static_cast<double>(s);
    mExport.endFrameLimit = static_cast<double>(e);
    mExport.playhead = mExport.params.reversed
        ? static_cast<double>(e - 1)
        : static_cast<double>(s);
    mExport.inputPhaseAcc = 0.0;
    mExport.producedFrames = 0;
    mExport.expectedOutputFrames = std::max<int64_t>(1, static_cast<int64_t>(std::llround(span / speed)));

    mExport.inL.assign(kMaxScratchInputFrames, 0.0f);
    mExport.inR.assign(kMaxScratchInputFrames, 0.0f);
    mExport.outL.assign(kMaxScratchOutputFrames, 0.0f);
    mExport.outR.assign(kMaxScratchOutputFrames, 0.0f);

    mExport.stretch.presetDefault(2, static_cast<float>(mExport.sampleRate), false);
    mExport.stretch.setTransposeSemitones(
        mExport.params.pitchSemitones,
        8000.0f / static_cast<float>(mExport.sampleRate));
    mExport.eq.configure(mExport.sampleRate);
    mExport.eq.setBandGainsDb(mExport.params.eqGainsDb);
    mExport.active = true;

    return mExport.expectedOutputFrames;
}

int AudioEngine::readOfflineExportChunk(int16_t *outInterleavedStereo, int maxFrames) {
    std::lock_guard<std::mutex> eLock(mExportMutex);
    if (!mExport.active || !outInterleavedStereo || maxFrames <= 0) return 0;

    int64_t remaining = mExport.expectedOutputFrames - mExport.producedFrames;
    if (remaining <= 0) return 0;

    int chunk = static_cast<int>(std::min<int64_t>({
        remaining,
        static_cast<int64_t>(maxFrames),
        static_cast<int64_t>(kMaxScratchOutputFrames)
    }));

    float fadeInFrames = mExport.params.fadeInSeconds * static_cast<float>(mExport.sampleRate);
    float fadeOutFrames = mExport.params.fadeOutSeconds * static_cast<float>(mExport.sampleRate);

    if (mExport.params.varispeed) {
        double step = (mExport.params.reversed ? -1.0 : 1.0) * static_cast<double>(mExport.params.speed);
        for (int i = 0; i < chunk; ++i) {
            if ((!mExport.params.reversed && mExport.playhead >= mExport.endFrameLimit) ||
                (mExport.params.reversed && mExport.playhead < mExport.startFrameLimit)) {
                mExport.outL[i] = 0.0f;
                mExport.outR[i] = 0.0f;
            } else {
                sampleFrameWithFade(
                    mExport.sourceSnapshot, mExport.totalSourceFrames, mExport.playhead,
                    fadeInFrames, fadeOutFrames,
                    mExport.outL[i], mExport.outR[i]);
                mExport.playhead += step;
            }
        }
    } else if (std::abs(mExport.params.speed - 1.0f) < 0.002f &&
               std::abs(mExport.params.pitchSemitones) < 0.02f) {
        double step = mExport.params.reversed ? -1.0 : 1.0;
        for (int i = 0; i < chunk; ++i) {
            if ((!mExport.params.reversed && mExport.playhead >= mExport.endFrameLimit) ||
                (mExport.params.reversed && mExport.playhead < mExport.startFrameLimit)) {
                mExport.outL[i] = 0.0f;
                mExport.outR[i] = 0.0f;
            } else {
                sampleFrameWithFade(
                    mExport.sourceSnapshot, mExport.totalSourceFrames, mExport.playhead,
                    fadeInFrames, fadeOutFrames,
                    mExport.outL[i], mExport.outR[i]);
                mExport.playhead += step;
            }
        }
    } else {
        mExport.inputPhaseAcc += static_cast<double>(chunk) * static_cast<double>(mExport.params.speed);
        int inputFrames = std::clamp(
            static_cast<int>(std::floor(mExport.inputPhaseAcc)),
            0,
            kMaxScratchInputFrames);
        mExport.inputPhaseAcc -= static_cast<double>(inputFrames);

        double step = mExport.params.reversed ? -1.0 : 1.0;
        for (int i = 0; i < inputFrames; ++i) {
            if ((!mExport.params.reversed && mExport.playhead >= mExport.endFrameLimit) ||
                (mExport.params.reversed && mExport.playhead < mExport.startFrameLimit)) {
                mExport.inL[i] = 0.0f;
                mExport.inR[i] = 0.0f;
            } else {
                sampleFrameWithFade(
                    mExport.sourceSnapshot, mExport.totalSourceFrames, mExport.playhead,
                    fadeInFrames, fadeOutFrames,
                    mExport.inL[i], mExport.inR[i]);
                mExport.playhead += step;
            }
        }

        float *inPtrs[2] = {mExport.inL.data(), mExport.inR.data()};
        float *outPtrs[2] = {mExport.outL.data(), mExport.outR.data()};
        mExport.stretch.process(inPtrs, inputFrames, outPtrs, chunk);
    }

    mExport.eq.processBlock(mExport.outL.data(), mExport.outR.data(), chunk);

    float vol = mExport.params.volume;
    for (int i = 0; i < chunk; ++i) {
        outInterleavedStereo[i * 2] = floatToInt16(mExport.outL[i] * vol);
        outInterleavedStereo[i * 2 + 1] = floatToInt16(mExport.outR[i] * vol);
    }

    mExport.producedFrames += chunk;
    return chunk;
}

void AudioEngine::endOfflineExport() {
    std::lock_guard<std::mutex> eLock(mExportMutex);
    mExport.active = false;
    mExport.sourceSnapshot.clear();
    mExport.sourceSnapshot.shrink_to_fit();
}

} // namespace audiostudio
