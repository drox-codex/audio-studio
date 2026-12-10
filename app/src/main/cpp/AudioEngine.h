#pragma once

#include "BiquadEq.h"
#include "signalsmith-stretch/signalsmith-stretch.h"
#include <oboe/Oboe.h>

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

namespace audiostudio {

struct DspParams {
    float speed = 1.0f;           // 0.25x .. 4.0x
    float pitchSemitones = 0.0f;  // -12.0 .. +12.0
    bool varispeed = false;
    float volume = 1.0f;          // 0.0 .. 1.5
    bool reversed = false;
    bool abLoopEnabled = false;
    int64_t loopStartFrame = 0;
    int64_t loopEndFrame = 0;
    bool repeatOne = false;
    float fadeInSeconds = 0.0f;
    float fadeOutSeconds = 0.0f;
    std::array<float, BiquadEq::kNumBands> eqGainsDb = {0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
};

class AudioEngine : public oboe::AudioStreamDataCallback,
                    public oboe::AudioStreamErrorCallback {
public:
    AudioEngine();
    ~AudioEngine() override;

    // Track loading & editing
    void beginTrackLoad(int sampleRate, int channels);
    void appendPcmChunk(const int16_t *interleavedStereo, int numFrames);
    void finishTrackLoad();
    void clearTrack();

    bool trimRange(int64_t startFrame, int64_t endFrame);
    bool cutRange(int64_t startFrame, int64_t endFrame);
    bool undoEdit();
    bool canUndo() const;

    std::vector<float> computeWaveformPeaks(int numBuckets) const;

    // Transport controls
    bool play();
    void pause();
    void seekToFrame(int64_t frame);
    bool isPlaying() const { return mIsPlaying.load(std::memory_order_acquire); }
    bool hasReachedEnd() const { return mReachedEnd.exchange(false, std::memory_order_acq_rel); }

    int64_t getCurrentFrame() const { return mCurrentFrame.load(std::memory_order_acquire); }
    int64_t getTotalFrames() const { return mTotalFrames.load(std::memory_order_acquire); }
    int getSampleRate() const { return mSampleRate.load(std::memory_order_acquire); }

    // DSP parameter updates (thread-safe)
    void setSpeed(float speed);
    void setPitchSemitones(float semitones);
    void setVarispeed(bool enabled);
    void setVolume(float volume);
    void setReversed(bool reversed);
    void setAbLoop(bool enabled, int64_t startFrame, int64_t endFrame);
    void setRepeatOne(bool repeatOne);
    void setFadeDurations(float fadeInSec, float fadeOutSec);
    void setEqBandGains(const std::array<float, BiquadEq::kNumBands> &gainsDb);

    // Offline rendering for WAV / M4A export (uses isolated DSP state)
    int64_t beginOfflineExport(int64_t startFrame, int64_t endFrame);
    int readOfflineExportChunk(int16_t *outInterleavedStereo, int maxFrames);
    void endOfflineExport();

    // Oboe callbacks
    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream *audioStream,
        void *audioData,
        int32_t numFrames) override;

    void onErrorAfterClose(oboe::AudioStream *oboeStream, oboe::Result error) override;

private:
    static constexpr int kMaxScratchOutputFrames = 4096;
    static constexpr int kMaxScratchInputFrames = kMaxScratchOutputFrames * 4 + 64;
    static constexpr size_t kMaxUndoDepth = 5;

    bool openStreamLocked();
    void closeStream();

    void sampleFrameWithFade(
        const std::vector<int16_t> &pcm,
        int64_t totalFrames,
        double fractionalFrame,
        float fadeInFrames,
        float fadeOutFrames,
        float &outL,
        float &outR) const;

    mutable std::mutex mBufferMutex;
    std::vector<int16_t> mPcmStereo;
    std::vector<int16_t> mPendingPcmStereo;
    std::vector<std::vector<int16_t>> mUndoStack;
    int mPendingSampleRate = 44100;
    int mPendingChannels = 2;

    std::atomic<int> mSampleRate{44100};
    std::atomic<int64_t> mTotalFrames{0};
    std::atomic<int64_t> mCurrentFrame{0};
    std::atomic<bool> mIsPlaying{false};
    mutable std::atomic<bool> mReachedEnd{false};
    std::atomic<bool> mNeedStretchReset{true};

    // Real-time DSP parameters protected by lightweight spin/mutex or atomics
    mutable std::mutex mParamMutex;
    DspParams mParams;

    // Real-time audio thread state (never allocated inside onAudioReady)
    double mPlayhead = 0.0;
    double mInputPhaseAcc = 0.0;
    signalsmith::stretch::SignalsmithStretch<float> mStretch;
    BiquadEq mEq;
    std::vector<float> mInL;
    std::vector<float> mInR;
    std::vector<float> mOutL;
    std::vector<float> mOutR;
    float mLastPitchForStretch = 0.0f;

    std::shared_ptr<oboe::AudioStream> mStream;
    std::mutex mStreamMutex;

    // Offline export state
    struct ExportSession {
        bool active = false;
        std::vector<int16_t> sourceSnapshot;
        int64_t totalSourceFrames = 0;
        int sampleRate = 44100;
        DspParams params;
        double playhead = 0.0;
        double endFrameLimit = 0.0;
        double startFrameLimit = 0.0;
        double inputPhaseAcc = 0.0;
        int64_t producedFrames = 0;
        int64_t expectedOutputFrames = 0;
        signalsmith::stretch::SignalsmithStretch<float> stretch;
        BiquadEq eq;
        std::vector<float> inL, inR, outL, outR;
    };
    ExportSession mExport;
    std::mutex mExportMutex;
};

} // namespace audiostudio
