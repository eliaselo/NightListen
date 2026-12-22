// The bridge between StretchProcessor.kt and Rubber Band.
#include <jni.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <vector>
#include "rubberband/RubberBandStretcher.h"

using RubberBand::RubberBandStretcher;

namespace {
constexpr size_t kBlock = 1024;

struct Stretch {
    RubberBandStretcher band;
    int channels;
    size_t toDrop = 0;
    std::vector<std::vector<float>> samples;
    std::vector<float *> pointers;

    Stretch(int rate, int channels, double speed, double pitch)
        : band(rate, channels,
               RubberBandStretcher::OptionProcessRealTime |
                   RubberBandStretcher::OptionPitchHighConsistency |
                   RubberBandStretcher::OptionChannelsTogether,
               1.0 / speed, pitch),
          channels(channels), samples(channels, std::vector<float>(kBlock)) {
        for (auto &s : samples) pointers.push_back(s.data());
        band.setMaxProcessSize(kBlock);
        start();
    }

    // Rubber Band starts late by a known amount. Feed silence and drop it again.
    void start() {
        for (auto &s : samples) std::fill(s.begin(), s.end(), 0.f);
        for (size_t pad = band.getPreferredStartPad(); pad > 0;) {
            size_t n = std::min(pad, kBlock);
            band.process(pointers.data(), n, false);
            pad -= n;
        }
        toDrop = band.getStartDelay();
    }

    void drop() {
        while (toDrop > 0) {
            int ready = band.available();
            if (ready <= 0) return;
            size_t n = std::min({toDrop, static_cast<size_t>(ready), kBlock});
            toDrop -= band.retrieve(pointers.data(), n);
        }
    }
};

Stretch *from(jlong handle) { return reinterpret_cast<Stretch *>(handle); }
}  // namespace

extern "C" {
JNIEXPORT jlong JNICALL Java_com_elajazz_nightlisten_StretchProcessor_create(
    JNIEnv *, jclass, jint rate, jint channels, jdouble speed, jdouble pitch) {
    return reinterpret_cast<jlong>(new Stretch(rate, channels, speed, pitch));
}

JNIEXPORT void JNICALL Java_com_elajazz_nightlisten_StretchProcessor_destroy(
    JNIEnv *, jclass, jlong handle) {
    delete from(handle);
}

JNIEXPORT void JNICALL Java_com_elajazz_nightlisten_StretchProcessor_write(
    JNIEnv *env, jclass, jlong handle, jobject buffer, jint offset, jint frames) {
    auto *s = from(handle);
    auto *in = reinterpret_cast<const int16_t *>(
        static_cast<const uint8_t *>(env->GetDirectBufferAddress(buffer)) + offset);
    for (size_t left = frames; left > 0;) {
        size_t n = std::min(left, kBlock);
        for (size_t i = 0; i < n; i++)
            for (int c = 0; c < s->channels; c++) s->samples[c][i] = *in++ / 32768.f;
        s->band.process(s->pointers.data(), n, false);
        left -= n;
    }
}

JNIEXPORT void JNICALL Java_com_elajazz_nightlisten_StretchProcessor_finish(
    JNIEnv *, jclass, jlong handle) {
    from(handle)->band.process(from(handle)->pointers.data(), 0, true);
}

JNIEXPORT jint JNICALL Java_com_elajazz_nightlisten_StretchProcessor_available(
    JNIEnv *, jclass, jlong handle) {
    from(handle)->drop();
    return from(handle)->toDrop > 0 ? 0 : std::max(0, from(handle)->band.available());
}

JNIEXPORT void JNICALL Java_com_elajazz_nightlisten_StretchProcessor_read(
    JNIEnv *env, jclass, jlong handle, jobject buffer, jint frames) {
    auto *s = from(handle);
    auto *out = static_cast<int16_t *>(env->GetDirectBufferAddress(buffer));
    for (size_t left = frames; left > 0;) {
        size_t n = s->band.retrieve(s->pointers.data(), std::min(left, kBlock));
        if (n == 0) break;
        for (size_t i = 0; i < n; i++)
            for (int c = 0; c < s->channels; c++)
                *out++ = static_cast<int16_t>(
                    std::lrintf(std::clamp(s->samples[c][i], -1.f, 0.99997f) * 32768.f));
        left -= n;
    }
}
}
