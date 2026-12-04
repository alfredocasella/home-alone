// SPDX-License-Identifier: GPL-2.0-or-later
#include "libretro.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <dlfcn.h>
#include <string>
#include <vector>

#ifdef __ANDROID__
#include <jni.h>
#endif

namespace {
// A fresh loader instance is required for every session. DOSBox Pure keeps
// process globals that can survive retro_deinit and are unsafe on a second load.
struct Core {
    void* library = nullptr;
    #define CORE_ENTRY(name) decltype(&retro_##name) name = nullptr
    CORE_ENTRY(api_version);
    CORE_ENTRY(set_environment);
    CORE_ENTRY(set_video_refresh);
    CORE_ENTRY(set_audio_sample);
    CORE_ENTRY(set_audio_sample_batch);
    CORE_ENTRY(set_input_poll);
    CORE_ENTRY(set_input_state);
    CORE_ENTRY(init);
    CORE_ENTRY(load_game);
    CORE_ENTRY(get_system_av_info);
    CORE_ENTRY(run);
    CORE_ENTRY(unload_game);
    CORE_ENTRY(deinit);
    #undef CORE_ENTRY

    bool load(const char* path) {
        library = dlopen(path, RTLD_NOW | RTLD_LOCAL);
        if (!library) return false;
        #define LOAD_ENTRY(name) \
            name = reinterpret_cast<decltype(name)>(dlsym(library, "retro_" #name)); \
            if (!name) return false
        LOAD_ENTRY(api_version);
        LOAD_ENTRY(set_environment);
        LOAD_ENTRY(set_video_refresh);
        LOAD_ENTRY(set_audio_sample);
        LOAD_ENTRY(set_audio_sample_batch);
        LOAD_ENTRY(set_input_poll);
        LOAD_ENTRY(set_input_state);
        LOAD_ENTRY(init);
        LOAD_ENTRY(load_game);
        LOAD_ENTRY(get_system_av_info);
        LOAD_ENTRY(run);
        LOAD_ENTRY(unload_game);
        LOAD_ENTRY(deinit);
        #undef LOAD_ENTRY
        return true;
    }

    void unload() {
        if (library) dlclose(library);
        *this = Core{};
    }
};

Core core;

struct Session {
    std::string path, directory;
    retro_keyboard_event_t keyboard = nullptr;
    std::array<bool, RETROK_LAST> keys{};
    bool loaded = false, shutdown = false, frameReady = false;
    bool initialized = false;
    unsigned width = 0, height = 0;
    float aspect = 0;
    double fps = 60, sampleRate = 44100;
    std::vector<uint32_t> pixels;
    std::array<int16_t, 8192> samples{};
    size_t sampleCount = 0;
};

Session session;

void geometry(const retro_game_geometry& value) {
    session.aspect = value.aspect_ratio;
}

void timing(const retro_system_av_info& value) {
    geometry(value.geometry);
    if (std::isfinite(value.timing.fps) && value.timing.fps >= 10 && value.timing.fps <= 240)
        session.fps = value.timing.fps;
    if (value.timing.sample_rate >= 8000 && value.timing.sample_rate <= 192000)
        session.sampleRate = value.timing.sample_rate;
}

bool environment(unsigned command, void* data) {
    switch (command) {
        case RETRO_ENVIRONMENT_GET_CAN_DUPE:
            *static_cast<bool*>(data) = true;
            return true;
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
            return *static_cast<retro_pixel_format*>(data) == RETRO_PIXEL_FORMAT_XRGB8888;
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
            *static_cast<const char**>(data) = session.directory.c_str();
            return true;
        case RETRO_ENVIRONMENT_SET_KEYBOARD_CALLBACK:
            session.keyboard = static_cast<retro_keyboard_callback*>(data)->callback;
            return true;
        case RETRO_ENVIRONMENT_SET_GEOMETRY:
            geometry(*static_cast<retro_game_geometry*>(data));
            return true;
        case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO:
            timing(*static_cast<retro_system_av_info*>(data));
            return true;
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
        case RETRO_ENVIRONMENT_GET_FASTFORWARDING:
            *static_cast<bool*>(data) = false;
            return true;
        case RETRO_ENVIRONMENT_GET_VARIABLE: {
            auto& var = *static_cast<retro_variable*>(data);
            var.value = std::strcmp(var.key, "dosbox_pure_voodoo") == 0 ? "off" : nullptr;
            if (std::strcmp(var.key, "dosbox_pure_cpu_core") == 0) var.value = "normal";
            if (std::strcmp(var.key, "dosbox_pure_aspect_correction") == 0) var.value = "true";
            if (std::strcmp(var.key, "dosbox_pure_menu_time") == 0) var.value = "0";
            return var.value != nullptr;
        }
        case RETRO_ENVIRONMENT_SHUTDOWN:
            session.shutdown = true;
            return true;
        default:
            return false;
    }
}

void video(const void* data, unsigned width, unsigned height, size_t pitch) {
    if (!data || data == RETRO_HW_FRAME_BUFFER_VALID || !width || !height ||
        width > 2048 || height > 2048 || pitch < width * sizeof(uint32_t)) return;
    session.pixels.resize(static_cast<size_t>(width) * height);
    for (unsigned y = 0; y < height; ++y) {
        const auto* row = static_cast<const uint8_t*>(data) + y * pitch;
        auto* output = session.pixels.data() + y * width;
        for (unsigned x = 0; x < width; ++x) {
            uint32_t pixel;
            std::memcpy(&pixel, row + x * sizeof(pixel), sizeof(pixel));
            output[x] = pixel | 0xff000000u;
        }
    }
    session.width = width;
    session.height = height;
    session.frameReady = true;
}

size_t audioBatch(const int16_t* data, size_t frames) {
    const auto accepted = std::min(frames, (session.samples.size() - session.sampleCount) / 2);
    std::copy_n(data, accepted * 2, session.samples.begin() + session.sampleCount);
    session.sampleCount += accepted * 2;
    return frames; // Account for dropped samples when the bounded frontend buffer is full.
}

void audioSample(int16_t left, int16_t right) {
    const int16_t stereo[] = {left, right};
    audioBatch(stereo, 1);
}

int16_t inputState(unsigned port, unsigned device, unsigned index, unsigned id) {
    return port == 0 && device == RETRO_DEVICE_KEYBOARD && index == 0 &&
        id < session.keys.size() && session.keys[id];
}

void inputPoll() {}

void setKey(unsigned id, bool down, uint32_t character) {
    if (id >= session.keys.size() || session.keys[id] == down) return;
    session.keys[id] = down;
    if (session.keyboard) session.keyboard(down, id, character, 0);
}

void resetKeys() {
    for (unsigned id = 0; id < session.keys.size(); ++id) setKey(id, false, 0);
}

void closeCore() {
    if (session.loaded) core.unload_game();
    if (session.initialized) core.deinit();
    core.unload();
    session = Session{};
}

bool openCore(std::string path, std::string directory, const char* library = "libretro.so") {
    if (session.initialized) return false;
    if (!core.load(library) || core.api_version() != RETRO_API_VERSION) {
        core.unload();
        return false;
    }
    session.path = std::move(path);
    session.directory = std::move(directory);
    core.set_environment(environment);
    core.set_video_refresh(video);
    core.set_audio_sample(audioSample);
    core.set_audio_sample_batch(audioBatch);
    core.set_input_poll(inputPoll);
    core.set_input_state(inputState);
    core.init();
    session.initialized = true;
    const retro_game_info game{session.path.c_str(), nullptr, 0, nullptr};
    if (!core.load_game(&game)) {
        closeCore();
        return false;
    }
    session.loaded = true;
    retro_system_av_info info{};
    core.get_system_av_info(&info);
    timing(info);
    return true;
}

bool stepCore() {
    if (!session.loaded || session.shutdown) return false;
    session.frameReady = false;
    session.sampleCount = 0;
    core.run();
    return !session.shutdown;
}
} // namespace

#ifdef __ANDROID__
namespace {
std::string convert(JNIEnv* env, jstring value) {
    const char* text = env->GetStringUTFChars(value, nullptr);
    if (!text) return {};
    std::string result(text);
    env->ReleaseStringUTFChars(value, text);
    return result;
}
}

#define DOS_JNI(name) Java_com_ac_homealone_DosNative_##name
extern "C" {
JNIEXPORT jboolean JNICALL DOS_JNI(open)(JNIEnv* env, jobject, jstring path, jstring directory) {
    const auto archive = convert(env, path);
    if (env->ExceptionCheck()) return false;
    const auto folder = convert(env, directory);
    return !env->ExceptionCheck() && openCore(archive, folder);
}

JNIEXPORT jboolean JNICALL DOS_JNI(step)(JNIEnv*, jobject) { return stepCore(); }
JNIEXPORT void JNICALL DOS_JNI(close)(JNIEnv*, jobject) { closeCore(); }
JNIEXPORT jdouble JNICALL DOS_JNI(fps)(JNIEnv*, jobject) { return session.fps; }
JNIEXPORT jint JNICALL DOS_JNI(sampleRate)(JNIEnv*, jobject) { return static_cast<jint>(session.sampleRate); }
JNIEXPORT jfloat JNICALL DOS_JNI(aspect)(JNIEnv*, jobject) { return session.aspect; }
JNIEXPORT jint JNICALL DOS_JNI(frameSize)(JNIEnv*, jobject) {
    return session.frameReady ? static_cast<jint>((session.width << 16) | session.height) : 0;
}

JNIEXPORT void JNICALL DOS_JNI(copyFrame)(JNIEnv* env, jobject, jintArray output) {
    if (session.frameReady && static_cast<size_t>(env->GetArrayLength(output)) >= session.pixels.size())
        env->SetIntArrayRegion(output, 0, static_cast<jsize>(session.pixels.size()),
                              reinterpret_cast<const jint*>(session.pixels.data()));
}

JNIEXPORT jint JNICALL DOS_JNI(copyAudio)(JNIEnv* env, jobject, jshortArray output) {
    const auto count = static_cast<jsize>(std::min(session.sampleCount,
        static_cast<size_t>(env->GetArrayLength(output))));
    if (count) env->SetShortArrayRegion(output, 0, count, session.samples.data());
    return count;
}

JNIEXPORT void JNICALL DOS_JNI(key)(JNIEnv*, jobject, jint id, jboolean down, jint character) {
    setKey(static_cast<unsigned>(id), down, static_cast<uint32_t>(character));
}

JNIEXPORT void JNICALL DOS_JNI(releaseKeys)(JNIEnv*, jobject) { resetKeys(); }
}
#endif
