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
