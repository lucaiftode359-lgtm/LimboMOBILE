#include "android_shims.hpp"
#include <fcntl.h>
#include <jni.h>
#include <string>

static std::string g_root;

extern "C" int AndroidFS_OpenAsset(const char* relative) {
    return open((g_root + "/" + relative).c_str(), O_RDONLY | O_CLOEXEC);
}
extern "C" JNIEXPORT void JNICALL
Java_dev_recomp_launcher_Native_setRoot(JNIEnv* env, jobject, jstring path) {
    const char* c = env->GetStringUTFChars(path, nullptr);
    if (!c) return;
    g_root = c;
    env->ReleaseStringUTFChars(path, c);
}
