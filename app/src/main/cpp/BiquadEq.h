#pragma once

#include <algorithm>
#include <array>
#include <cmath>

namespace audiostudio {

/**
 * 5-band stereo biquad equalizer (60Hz LowShelf, 230Hz, 910Hz, 3600Hz Peaking, 14kHz HighShelf)
 * implemented using Robert Bristow-Johnson Audio EQ Cookbook coefficients.
 */
class BiquadEq {
public:
    static constexpr int kNumBands = 5;
    static constexpr float kBandFrequencies[kNumBands] = {60.0f, 230.0f, 910.0f, 3600.0f, 14000.0f};

    void configure(int sampleRate) {
        mSampleRate = std::max(8000, sampleRate);
        reset();
        recomputeAllCoefficients();
    }

    void reset() {
        for (auto &band : mState) {
            for (int ch = 0; ch < 2; ++ch) {
                band.z1[ch] = 0.0f;
                band.z2[ch] = 0.0f;
            }
        }
    }

    void setBandGainsDb(const std::array<float, kNumBands> &gainsDb) {
        bool changed = false;
        for (int i = 0; i < kNumBands; ++i) {
            float clamped = std::clamp(gainsDb[i], -12.0f, 12.0f);
            if (std::abs(clamped - mGainsDb[i]) > 0.01f) {
                mGainsDb[i] = clamped;
                changed = true;
            }
        }
        if (changed) {
            recomputeAllCoefficients();
        }
    }

    bool isFlat() const {
        for (float g : mGainsDb) {
            if (std::abs(g) > 0.05f) return false;
        }
        return true;
    }

    void processBlock(float *left, float *right, int numFrames) {
        if (isFlat()) return;
        for (int b = 0; b < kNumBands; ++b) {
            if (std::abs(mGainsDb[b]) <= 0.05f) continue;
            const Coeffs &c = mCoeffs[b];
            State &s = mState[b];
            float z1L = s.z1[0], z2L = s.z2[0];
            float z1R = s.z1[1], z2R = s.z2[1];

            for (int i = 0; i < numFrames; ++i) {
                float xL = left[i];
                float yL = c.b0 * xL + z1L;
                z1L = c.b1 * xL - c.a1 * yL + z2L;
                z2L = c.b2 * xL - c.a2 * yL;
                left[i] = yL;

                float xR = right[i];
                float yR = c.b0 * xR + z1R;
                z1R = c.b1 * xR - c.a1 * yR + z2R;
                z2R = c.b2 * xR - c.a2 * yR;
                right[i] = yR;
            }

            // Flush denormals
            if (std::abs(z1L) < 1e-18f) z1L = 0.0f;
            if (std::abs(z2L) < 1e-18f) z2L = 0.0f;
            if (std::abs(z1R) < 1e-18f) z1R = 0.0f;
            if (std::abs(z2R) < 1e-18f) z2R = 0.0f;

            s.z1[0] = z1L; s.z2[0] = z2L;
            s.z1[1] = z1R; s.z2[1] = z2R;
        }
    }

private:
    struct Coeffs {
        float b0 = 1.0f, b1 = 0.0f, b2 = 0.0f;
        float a1 = 0.0f, a2 = 0.0f;
    };

    struct State {
        float z1[2] = {0.0f, 0.0f};
        float z2[2] = {0.0f, 0.0f};
    };

    int mSampleRate = 44100;
    std::array<float, kNumBands> mGainsDb = {0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
    std::array<Coeffs, kNumBands> mCoeffs{};
    std::array<State, kNumBands> mState{};

    void recomputeAllCoefficients() {
        for (int i = 0; i < kNumBands; ++i) {
            mCoeffs[i] = computeBand(i, mGainsDb[i]);
        }
    }

    Coeffs computeBand(int bandIdx, float gainDb) const {
        Coeffs out;
        if (std::abs(gainDb) <= 0.05f) {
            return out;
        }

        constexpr float kPi = 3.14159265358979323846f;
        float freq = std::min(kBandFrequencies[bandIdx], 0.45f * static_cast<float>(mSampleRate));
        float A = std::pow(10.0f, gainDb / 40.0f);
        float w0 = 2.0f * kPi * freq / static_cast<float>(mSampleRate);
        float cosW0 = std::cos(w0);
        float sinW0 = std::sin(w0);

        float a0 = 1.0f, a1 = 0.0f, a2 = 0.0f;
        float b0 = 1.0f, b1 = 0.0f, b2 = 0.0f;

        if (bandIdx == 0) {
            // Low Shelf
            float S = 0.9f;
            float alpha = sinW0 / 2.0f * std::sqrt((A + 1.0f / A) * (1.0f / S - 1.0f) + 2.0f);
            float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;
            b0 = A * ((A + 1.0f) - (A - 1.0f) * cosW0 + twoSqrtAAlpha);
            b1 = 2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosW0);
            b2 = A * ((A + 1.0f) - (A - 1.0f) * cosW0 - twoSqrtAAlpha);
            a0 = (A + 1.0f) + (A - 1.0f) * cosW0 + twoSqrtAAlpha;
            a1 = -2.0f * ((A - 1.0f) + (A + 1.0f) * cosW0);
            a2 = (A + 1.0f) + (A - 1.0f) * cosW0 - twoSqrtAAlpha;
        } else if (bandIdx == kNumBands - 1) {
            // High Shelf
            float S = 0.9f;
            float alpha = sinW0 / 2.0f * std::sqrt((A + 1.0f / A) * (1.0f / S - 1.0f) + 2.0f);
            float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;
            b0 = A * ((A + 1.0f) + (A - 1.0f) * cosW0 + twoSqrtAAlpha);
            b1 = -2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosW0);
            b2 = A * ((A + 1.0f) + (A - 1.0f) * cosW0 - twoSqrtAAlpha);
            a0 = (A + 1.0f) - (A - 1.0f) * cosW0 + twoSqrtAAlpha;
            a1 = 2.0f * ((A - 1.0f) - (A + 1.0f) * cosW0);
            a2 = (A + 1.0f) - (A - 1.0f) * cosW0 - twoSqrtAAlpha;
        } else {
            // Peaking EQ
            float Q = 1.2f;
            float alpha = sinW0 / (2.0f * Q);
            b0 = 1.0f + alpha * A;
            b1 = -2.0f * cosW0;
            b2 = 1.0f - alpha * A;
            a0 = 1.0f + alpha / A;
            a1 = -2.0f * cosW0;
            a2 = 1.0f - alpha / A;
        }

        out.b0 = b0 / a0;
        out.b1 = b1 / a0;
        out.b2 = b2 / a0;
        out.a1 = a1 / a0;
        out.a2 = a2 / a0;
        return out;
    }
};

} // namespace audiostudio
