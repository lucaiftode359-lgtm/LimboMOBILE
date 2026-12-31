#pragma once
#include <bit>
#include <cstddef>
#include <cstdint>
#include <cstring>

template <typename T> inline T mem_read(uintptr_t a) {
    T v;
    std::memcpy(&v, reinterpret_cast<const void*>(a), sizeof v);
    return v;
}
template <typename T> inline void mem_write(uintptr_t a, T v) {
    std::memcpy(reinterpret_cast<void*>(a), &v, sizeof v);
}
inline int32_t atomic_xadd32(int32_t* p, int32_t v) {
    return __atomic_fetch_add(p, v, __ATOMIC_SEQ_CST);
}
inline bool atomic_cmpxchg32(int32_t* p, int32_t& expected, int32_t desired) {
    return __atomic_compare_exchange_n(p, &expected, desired, false,
                                       __ATOMIC_SEQ_CST, __ATOMIC_SEQ_CST);
}

#include <array>
#include <atomic>
#include <string>

// Stesso ordine di GAME_OPTIONS in Kotlin. Per ogni update, verificare in Ghidra
// offset E tipo di ogni campo di Options (un bool occupa spesso 1 byte, non 4).
struct JavaStyleGameOptions {
    int32_t renderDistance, simulationDistance, graphics, smoothLighting;
    float fov;
    int32_t dynamicFov, viewBobbing, particles, clouds;
    float gamma;
    int32_t entityShadows;
    float entityDistance;
    int32_t attackIndicator, guiScale, showCoordinates, subtitles;
    float distortion, sensitivity;
    int32_t autoJump, toggleSprint, toggleSneak, mainHand;
};
constexpr int kOptionCount = 22;
static_assert(sizeof(JavaStyleGameOptions) == kOptionCount * 4);
constexpr bool is_float_option(int i) { return i == 4 || i == 9 || i == 11 || i == 16 || i == 17; }

struct GameVersionProfile {
    std::array<int32_t, kOptionCount> offsets{};  // -1 = sconosciuto
    std::string signature;                        // AOB, es. "48 8B ?? 05"
    int64_t match = -1;                           // offset nel file, -2 = ambigua
};

// Il motore ricompilato deve scriverci l'indirizzo di Options quando la crea
inline std::atomic<uintptr_t> g_optionsInstance{0};
