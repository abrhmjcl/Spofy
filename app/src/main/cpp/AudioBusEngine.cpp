#include "SpscRingBuffer.h"
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <jni.h>

namespace loomplay {

constexpr float kPiOver2 = 1.5707963267948966f;
// -0.3 dBFS ceiling: 10^(-0.3/20) ~= 0.9660508
constexpr float kLimiterCeiling = 0.966f;

class SoftLimiter {
public:
    explicit SoftLimiter(float sampleRate) {
        attackCoeff_ = std::exp(-1.0f / (0.005f * sampleRate));   // 5 ms attack
        releaseCoeff_ = std::exp(-1.0f / (0.100f * sampleRate)); // 100 ms release
    }

    inline float process(float x) noexcept {
        const float absX = std::fabs(x);
        if (absX > envelope_) {
            envelope_ = attackCoeff_ * envelope_ + (1.0f - attackCoeff_) * absX;
        } else {
            envelope_ = releaseCoeff_ * envelope_ + (1.0f - releaseCoeff_) * absX;
        }
        float gain = 1.0f;
        if (envelope_ > kLimiterCeiling) {
            gain = kLimiterCeiling / envelope_;
        }
        const float y = x * gain;
        return std::clamp(y, -kLimiterCeiling, kLimiterCeiling);
    }

private:
    float attackCoeff_{0.99f};
    float releaseCoeff_{0.999f};
    float envelope_{0.0f};
};

struct MixerBusParams {
    float crossfaderPos{0.0f};      // [0.0, 1.0]
    float vocalAttenuation{0.0f};   // [0.0, 1.0]
    bool stereoInput{true};
};

/**
 * Lock-free Dual-Deck Float32 mixer render step (0 heap allocations).
 */
void renderDualDeckBlock(
    SpscRingBuffer<float>& deckA,
    SpscRingBuffer<float>& deckB,
    float* outInterleaved,
    size_t numFrames,
    const MixerBusParams& params,
    SoftLimiter& limiterL,
    SoftLimiter& limiterR
) noexcept {
    const float p = std::clamp(params.crossfaderPos, 0.0f, 1.0f);
    const float gainA = std::cos(p * kPiOver2);
    const float gainB = std::sin(p * kPiOver2);
    const float vocalScale = params.stereoInput
        ? (1.0f - std::clamp(params.vocalAttenuation, 0.0f, 1.0f))
        : 1.0f;

    float frameA[2]{0.0f, 0.0f};
    float frameB[2]{0.0f, 0.0f};

    for (size_t i = 0; i < numFrames; ++i) {
        if (deckA.read(frameA, 2) < 2) {
            frameA[0] = 0.0f;
            frameA[1] = 0.0f;
        }
        if (deckB.read(frameB, 2) < 2) {
            frameB[0] = 0.0f;
            frameB[1] = 0.0f;
        }

        float l = frameA[0] * gainA + frameB[0] * gainB;
        float r = frameA[1] * gainA + frameB[1] * gainB;

        if (params.stereoInput && vocalScale < 0.999f) {
            const float mid = (l + r) * 0.5f * vocalScale;
            const float side = (l - r) * 0.5f;
            l = mid + side;
            r = mid - side;
        }

        outInterleaved[i * 2] = limiterL.process(l);
        outInterleaved[i * 2 + 1] = limiterR.process(r);
    }
}

}  // namespace loomplay
