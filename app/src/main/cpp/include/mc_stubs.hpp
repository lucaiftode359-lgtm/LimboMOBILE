#pragma once
#include <android/log.h>
#include <cstdlib>

#define DEFINE_UNIMPLEMENTED_SUB(addr)                                  \
    extern "C" [[noreturn]] void sub_##addr() {                         \
        __android_log_print(ANDROID_LOG_FATAL, "MC_PS4",                \
                            "missing sub_%s", #addr);                   \
        std::abort();                                                   \
    }
