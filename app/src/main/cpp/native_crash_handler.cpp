#include <dlfcn.h>
#include <fcntl.h>
#include <jni.h>
#include <signal.h>
#include <sys/stat.h>
#include <ucontext.h>
#include <unistd.h>
#include <unwind.h>
#include <atomic>
#include <cstdarg>
#include <cstdint>
#include <cstdio>
#include <ctime>

namespace {
constexpr int kSignals[] = {SIGSEGV, SIGABRT, SIGBUS, SIGFPE, SIGILL};
struct sigaction g_old[5];
char g_dirs[2][512];
char g_header[1024];
char g_report[16384];
size_t g_len = 0;
std::atomic<bool> g_busy{false};

__attribute__((format(printf, 1, 2))) void add(const char* fmt, ...) {
    va_list args;
    va_start(args, fmt);
    const int n = vsnprintf(g_report + g_len, sizeof g_report - g_len, fmt, args);
    va_end(args);
    if (n > 0) g_len += static_cast<size_t>(n);
    if (g_len >= sizeof g_report) g_len = sizeof g_report - 1;
}

void addFrame(int index, uintptr_t pc) {
    Dl_info info{};
    if (!dladdr(reinterpret_cast<void*>(pc), &info) || !info.dli_fname) {
        add("#%02d 0x%zx\n", index, static_cast<size_t>(pc));
        return;
    }
    const size_t offset = pc - reinterpret_cast<uintptr_t>(info.dli_fbase);
    add("#%02d %s +0x%zx %s\n", index, info.dli_fname, offset,
        info.dli_sname ? info.dli_sname : "?");
}

_Unwind_Reason_Code onFrame(_Unwind_Context* context, void* arg) {
    int& index = *static_cast<int*>(arg);
    const uintptr_t pc = _Unwind_GetIP(context);
    if (pc) addFrame(index++, pc);
    return index < 48 ? _URC_NO_REASON : _URC_END_OF_STACK;
}

void save(const char* dir, const char* name, bool& saved) {
    char path[600];
    mkdir(dir, 0775);
    snprintf(path, sizeof path, "%s/%s", dir, name);
    const int fd = open(path, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0644);
    if (fd < 0) return;
    saved = write(fd, g_report, g_len) >= 0;
    close(fd);
}

void writeReport(int sig, const siginfo_t* info, const void* context) {
    const time_t now = time(nullptr);
    tm local{};
    localtime_r(&now, &local);
    char name[64];
    strftime(name, sizeof name, "log_%Y-%m-%d_%H-%M-%S.txt", &local);

    g_len = 0;
    add("Crash nativo (%s)\n%sSegnale %d, codice %d, indirizzo %p\n",
        name, g_header, sig, info->si_code, info->si_addr);
#ifdef __aarch64__
    add("Punto del crash:\n");
    addFrame(0, static_cast<const ucontext_t*>(context)->uc_mcontext.pc);
#endif
    add("Backtrace:\n");
    int index = 0;
    _Unwind_Backtrace(onFrame, &index);

    for (const auto& dir : g_dirs) {
        bool saved = false;
        save(dir, name, saved);
        if (!saved) continue;
        save(dir, "log.txt", saved);
        break;
    }
}

void onSignal(int sig, siginfo_t* info, void* context) {
    if (!g_busy.exchange(true)) writeReport(sig, info, context);
    for (int i = 0; i < 5; ++i)
        if (kSignals[i] == sig) sigaction(sig, &g_old[i], nullptr);
    // abort() e raise() non si ripetono da soli
    if (info->si_code <= 0) raise(sig);
}

void copy(JNIEnv* env, jstring source, char* out, size_t size) {
    const char* chars = env->GetStringUTFChars(source, nullptr);
    if (!chars) return;
    snprintf(out, size, "%s", chars);
    env->ReleaseStringUTFChars(source, chars);
}
}  // namespace

extern "C" JNIEXPORT jint JNI_OnLoad(JavaVM*, void*) {
    struct sigaction action{};
    action.sa_sigaction = onSignal;
    action.sa_flags = SA_SIGINFO | SA_ONSTACK;
    sigemptyset(&action.sa_mask);
    for (int i = 0; i < 5; ++i) sigaction(kSignals[i], &action, &g_old[i]);
    return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_recomp_launcher_CrashNative_configure(JNIEnv* env, jobject, jstring header,
                                               jstring publicDir, jstring privateDir) {
    copy(env, header, g_header, sizeof g_header);
    copy(env, publicDir, g_dirs[0], sizeof g_dirs[0]);
    copy(env, privateDir, g_dirs[1], sizeof g_dirs[1]);
}
