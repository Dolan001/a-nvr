#pragma once

#include <stdint.h>

// A finalized container is not a successful 30-second test if the source ended early.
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
