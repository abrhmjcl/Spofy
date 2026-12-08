#pragma once

#include <atomic>
#include <cstddef>
#include <vector>

namespace loomplay {

/**
 * Lock-free Single-Producer Single-Consumer (SPSC) ring buffer for Float32 PCM.
 * Pre-allocated at session init so Oboe's onAudioReady performs 0 heap allocations.
 */
template <typename T>
class SpscRingBuffer {
public:
    explicit SpscRingBuffer(size_t capacityPowerOfTwo)
        : capacity_(capacityPowerOfTwo),
          mask_(capacityPowerOfTwo - 1),
          buffer_(capacityPowerOfTwo, T{}) {}

    size_t write(const T* data, size_t count) noexcept {
        const size_t head = head_.load(std::memory_order_relaxed);
        const size_t tail = tail_.load(std::memory_order_acquire);
        const size_t freeSpace = capacity_ - (head - tail);
        const size_t toWrite = count < freeSpace ? count : freeSpace;
        for (size_t i = 0; i < toWrite; ++i) {
            buffer_[(head + i) & mask_] = data[i];
        }
        head_.store(head + toWrite, std::memory_order_release);
        return toWrite;
    }

    size_t read(T* out, size_t count) noexcept {
        const size_t tail = tail_.load(std::memory_order_relaxed);
        const size_t head = head_.load(std::memory_order_acquire);
        const size_t available = head - tail;
        const size_t toRead = count < available ? count : available;
        for (size_t i = 0; i < toRead; ++i) {
            out[i] = buffer_[(tail + i) & mask_];
        }
        tail_.store(tail + toRead, std::memory_order_release);
        return toRead;
    }

private:
    const size_t capacity_;
    const size_t mask_;
    std::vector<T> buffer_;
    std::atomic<size_t> head_{0};
    std::atomic<size_t> tail_{0};
};

}  // namespace loomplay
