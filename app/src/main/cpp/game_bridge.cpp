#include <jni.h>
#include <algorithm>
#include <cstdlib>
#include <fstream>
#include <iterator>
#include <mutex>
#include <sstream>
#include <vector>
#include "mc_ps4_recomp.hpp"

namespace {
std::mutex g_lock;
GameVersionProfile g_profile;

std::string text(JNIEnv* env, jstring s) {
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string out(c ? c : "");
    if (c) env->ReleaseStringUTFChars(s, c);
    return out;
}

std::vector<int> parse(const std::string& signature) {
    std::istringstream in(signature);
    std::vector<int> out;
    for (std::string token; in >> token;) {
        if (token[0] == '?') {
            out.push_back(-1);
            continue;
        }
        char* end = nullptr;
        const long value = std::strtol(token.c_str(), &end, 16);
        if (*end != '\0' || value < 0 || value > 255) return {};
        out.push_back(static_cast<int>(value));
    }
    return out;
}

int64_t scan(const std::string& path, const std::vector<int>& pattern) {
    if (pattern.empty()) return -1;
    std::ifstream file(path, std::ios::binary);
    const std::vector<char> data{std::istreambuf_iterator<char>(file),
                                 std::istreambuf_iterator<char>()};
    auto same = [](char byte, int want) {
        return want < 0 || static_cast<unsigned char>(byte) == want;
    };
    const auto first = std::search(data.begin(), data.end(), pattern.begin(), pattern.end(), same);
    if (first == data.end()) return -1;
    if (std::search(first + 1, data.end(), pattern.begin(), pattern.end(), same) != data.end())
        return -2;
    return first - data.begin();
}
}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_dev_recomp_launcher_NativeBridge_setActiveGameProfile(JNIEnv* env, jobject, jstring path,
                                                           jstring signature, jintArray offsets) {
    GameVersionProfile next;
    next.offsets.fill(-1);
    if (env->GetArrayLength(offsets) == kOptionCount)
        env->GetIntArrayRegion(offsets, 0, kOptionCount, next.offsets.data());
    next.signature = text(env, signature);
    next.match = scan(text(env, path), parse(next.signature));
    const std::lock_guard<std::mutex> guard(g_lock);
    g_profile = next;
    return next.match;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_recomp_launcher_NativeBridge_syncJavaOptions(JNIEnv* env, jobject, jfloatArray array) {
    if (env->GetArrayLength(array) != kOptionCount) return;
    float values[kOptionCount];
    env->GetFloatArrayRegion(array, 0, kOptionCount, values);
    const std::lock_guard<std::mutex> guard(g_lock);
    const uintptr_t base = g_optionsInstance.load();
    if (!base) return;
    for (int i = 0; i < kOptionCount; ++i) {
        const int32_t offset = g_profile.offsets[static_cast<size_t>(i)];
        if (offset < 0) continue;
        const uintptr_t address = base + static_cast<uintptr_t>(offset);
        if (is_float_option(i)) mem_write<float>(address, values[i]);
        else mem_write<int32_t>(address, static_cast<int32_t>(values[i]));
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_recomp_launcher_NativeBridge_isGameRunning(JNIEnv*, jobject) {
    return g_optionsInstance.load() != 0;
}
