#pragma once

#include <cstdint>

extern "C" {
#include <libavcodec/codec_par.h>
#include <libavcodec/packet.h>
}

struct ActiveSnapshot;

ActiveSnapshot *active_snapshot_start(const AVCodecParameters *parameters,
                                      const char *part_path);
void active_snapshot_offer(ActiveSnapshot *job, const AVPacket *packet,
                           int64_t received_utc_ms);
void active_snapshot_cancel(ActiveSnapshot *job);
void active_snapshot_result(ActiveSnapshot *job, int64_t out[5]);
void active_snapshot_destroy(ActiveSnapshot *job);
