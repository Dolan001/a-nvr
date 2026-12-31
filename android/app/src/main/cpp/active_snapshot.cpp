#include "active_snapshot.h"
#include <condition_variable>
#include <chrono>
#include <deque>
#include <mutex>
#include <new>
#include <string>
#include <thread>
#include <unordered_map>
#include <fcntl.h>
#include <unistd.h>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavutil/time.h>
#include <libswscale/swscale.h>
}

struct SnapshotPacket {
    AVPacket *packet;
    int64_t utc_ms;
};

struct ActiveSnapshot {
    std::mutex mutex;
    std::condition_variable available;
    std::deque<SnapshotPacket> packets;
    std::thread worker;
    AVCodecParameters *parameters = nullptr;
    std::string part_path;
    int64_t deadline_us = 0;
    int64_t values[5] = {};
    size_t queued_bytes = 0;
    size_t offered_bytes = 0;
    bool collecting = false;
    bool cancelled = false;
};

static int write_jpeg(const char *path, const uint8_t *data, int size) {
    if (!path || !data || size < 100 || size > 8 * 1024 * 1024 ||
        data[0] != 0xff || data[1] != 0xd8 ||
        data[size - 2] != 0xff || data[size - 1] != 0xd9) return -8;
    const int fd = open(path, O_WRONLY | O_CREAT | O_EXCL | O_CLOEXEC, 0600);
    if (fd < 0) return -8;
    int written = 0;
    while (written < size) {
        const ssize_t count = write(fd, data + written, size - written);
        if (count <= 0) break;
        written += static_cast<int>(count);
    }
    int result = written == size && fsync(fd) == 0 ? 1 : -8;
    if (close(fd) != 0) result = -8;
    return result;
}

static int encode_frame(AVFrame *frame, const char *path,
                        int64_t utc_ms, int64_t out[5]) {
    int result = -6;
    AVFrame *scaled = av_frame_alloc();
    AVCodecContext *encoder = nullptr;
    AVPacket *jpeg = av_packet_alloc();
    SwsContext *scaler = nullptr;
    if (!scaled || !jpeg || frame->width <= 0 || frame->height <= 0 ||
        frame->width > 3840 || frame->height > 2160) goto done;
    {
        int width = frame->width > 1280 ? 1280 : frame->width;
        width &= ~1;
        const int height = static_cast<int>((int64_t(frame->height) * width /
            frame->width)) & ~1;
        if (width < 2 || height < 2 || height > 2160) goto done;
        scaled->format = AV_PIX_FMT_YUVJ420P;
        scaled->width = width;
        scaled->height = height;
        if (av_frame_get_buffer(scaled, 32) < 0) goto done;
        scaler = sws_getContext(frame->width, frame->height,
            static_cast<AVPixelFormat>(frame->format), width, height,
            AV_PIX_FMT_YUVJ420P, SWS_BILINEAR, nullptr, nullptr, nullptr);
        if (!scaler || sws_scale(scaler, frame->data, frame->linesize, 0,
                frame->height, scaled->data, scaled->linesize) != height) goto done;
        const AVCodec *codec = avcodec_find_encoder(AV_CODEC_ID_MJPEG);
        if (!codec) goto done;
        encoder = avcodec_alloc_context3(codec);
        if (!encoder) goto done;
        encoder->width = width;
        encoder->height = height;
        encoder->pix_fmt = AV_PIX_FMT_YUVJ420P;
        encoder->time_base = {1, 25};
        encoder->flags |= AV_CODEC_FLAG_QSCALE;
        encoder->global_quality = FF_QP2LAMBDA * 4;
        if (avcodec_open2(encoder, codec, nullptr) < 0 ||
            avcodec_send_frame(encoder, scaled) < 0 ||
            avcodec_receive_packet(encoder, jpeg) < 0) goto done;
        result = write_jpeg(path, jpeg->data, jpeg->size);
        if (result == 1) {
            out[1] = width;
            out[2] = height;
            out[3] = utc_ms;
            out[4] = jpeg->size;
        }
    }
done:
    sws_freeContext(scaler);
    av_packet_free(&jpeg);
    avcodec_free_context(&encoder);
    av_frame_free(&scaled);
    return result;
}

static void capture_worker(ActiveSnapshot *job) {
    int64_t result[5] = {-5, 0, 0, 0, 0};
    const AVCodec *codec = avcodec_find_decoder(AV_CODEC_ID_H264);
    AVCodecContext *decoder = codec ? avcodec_alloc_context3(codec) : nullptr;
    AVFrame *frame = av_frame_alloc();
    std::unordered_map<int64_t, int64_t> receipt_by_pts;
    if (!decoder || !frame || avcodec_parameters_to_context(decoder,
            job->parameters) < 0 || avcodec_open2(decoder, codec, nullptr) < 0) {
        result[0] = -4;
    } else {
        while (true) {
            if (av_gettime_relative() >= job->deadline_us) {
                result[0] = -5;
                break;
            }
            SnapshotPacket item = {nullptr, 0};
            {
                std::unique_lock<std::mutex> lock(job->mutex);
                while (job->packets.empty() && !job->cancelled &&
                    job->values[0] == 0 &&
                    av_gettime_relative() < job->deadline_us) {
                    job->available.wait_for(lock, std::chrono::milliseconds(100));
                }
                if (job->cancelled || job->values[0] != 0) {
                    result[0] = job->cancelled ? -7 : job->values[0];
                    break;
                }
                if (job->packets.empty()) {
                    result[0] = -5;
                    break;
                }
                item = job->packets.front();
                job->packets.pop_front();
                job->queued_bytes -= item.packet->size;
            }
            if (item.packet->pts != AV_NOPTS_VALUE)
                receipt_by_pts[item.packet->pts] = item.utc_ms;
            const int sent = avcodec_send_packet(decoder, item.packet);
            av_packet_free(&item.packet);
            if (sent < 0 && sent != AVERROR(EAGAIN)) {
                result[0] = -5;
                break;
            }
            const int decoded = avcodec_receive_frame(decoder, frame);
            if (decoded == AVERROR(EAGAIN)) continue;
            if (decoded < 0) {
                result[0] = -5;
                break;
            }
            int64_t frame_utc_ms = item.utc_ms;
            const auto matched = receipt_by_pts.find(frame->best_effort_timestamp);
            if (matched != receipt_by_pts.end()) frame_utc_ms = matched->second;
            result[0] = encode_frame(frame, job->part_path.c_str(),
                frame_utc_ms, result);
            break;
        }
    }
    av_frame_free(&frame);
    avcodec_free_context(&decoder);
    {
        std::lock_guard<std::mutex> lock(job->mutex);
        if (job->cancelled) result[0] = -7;
        for (int index = 0; index < 5; index++) job->values[index] = result[index];
        job->available.notify_all();
    }
}

ActiveSnapshot *active_snapshot_start(const AVCodecParameters *parameters,
                                      const char *part_path) {
    if (!parameters || parameters->codec_id != AV_CODEC_ID_H264 ||
        !part_path) return nullptr;
    auto *job = new (std::nothrow) ActiveSnapshot();
    if (!job) return nullptr;
    job->parameters = avcodec_parameters_alloc();
    if (!job->parameters || avcodec_parameters_copy(job->parameters,
            parameters) < 0) {
        active_snapshot_destroy(job);
        return nullptr;
    }
    job->part_path = part_path;
    job->deadline_us = av_gettime_relative() + 10000000;
    try { job->worker = std::thread(capture_worker, job); }
    catch (...) {
        active_snapshot_destroy(job);
        return nullptr;
    }
    return job;
}

void active_snapshot_offer(ActiveSnapshot *job, const AVPacket *packet,
                           int64_t received_utc_ms) {
    if (!job || !packet) return;
    std::lock_guard<std::mutex> lock(job->mutex);
    if (job->cancelled || job->values[0] != 0 ||
        av_gettime_relative() > job->deadline_us) return;
    if (!job->collecting) {
        if (!(packet->flags & AV_PKT_FLAG_KEY)) return;
        job->collecting = true;
    }
    if (packet->size < 0 ||
        job->offered_bytes + static_cast<size_t>(packet->size) > 8 * 1024 * 1024) {
        job->values[0] = -5;
        job->available.notify_all();
        return;
    }
    AVPacket *copy = av_packet_clone(packet);
    if (!copy) {
        job->values[0] = -2;
        job->available.notify_all();
        return;
    }
    job->packets.push_back({copy, received_utc_ms});
    job->queued_bytes += copy->size;
    job->offered_bytes += copy->size;
    job->available.notify_one();
}

void active_snapshot_cancel(ActiveSnapshot *job) {
    if (!job) return;
    std::lock_guard<std::mutex> lock(job->mutex);
    job->cancelled = true;
    job->available.notify_all();
}

void active_snapshot_result(ActiveSnapshot *job, int64_t out[5]) {
    if (!job) { out[0] = -1; return; }
    std::lock_guard<std::mutex> lock(job->mutex);
    for (int index = 0; index < 5; index++) out[index] = job->values[index];
}

void active_snapshot_destroy(ActiveSnapshot *job) {
    if (!job) return;
    active_snapshot_cancel(job);
    if (job->worker.joinable()) job->worker.join();
    for (auto &item : job->packets) av_packet_free(&item.packet);
    avcodec_parameters_free(&job->parameters);
    delete job;
}
