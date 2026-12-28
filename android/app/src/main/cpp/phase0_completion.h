#pragma once

#include <stdint.h>

// A finalized container is not a successful bounded test if the source ended early.
inline int phase0_completion_result(bool cancelled, int packets, bool trailer_ok,
                                    int64_t wall_span_us, int64_t pts_span_us,
                                    int requested_seconds) {
    if (cancelled) return -4;
    if (packets < 1) return -8;
    if (!trailer_ok) return -2;
    const int minimum_seconds = requested_seconds > 5 ? requested_seconds - 5 : 1;
    const int64_t minimum_us = int64_t(minimum_seconds) * 1000000;
    if (wall_span_us < minimum_us || pts_span_us < minimum_us) return -9;
    return 0;
}

inline int phase0_storage_limit_result(int64_t output_bytes, int64_t available_bytes) {
    constexpr int64_t max_output_bytes = int64_t(768) * 1024 * 1024;
    constexpr int64_t min_available_bytes = int64_t(1024) * 1024 * 1024;
    if (output_bytes < 0) return -11;
    if (output_bytes >= max_output_bytes) return -10;
    if (available_bytes >= 0 && available_bytes < min_available_bytes) return -11;
    return 0;
}
