#include <jni.h>
#include <dlfcn.h>
#include <atomic>
#include <string>
#define VK_NO_PROTOTYPES
#include <vulkan/vulkan.h>
#ifdef HAS_ADRENOTOOLS
#include <adrenotools/driver.h>
#include <android/api-level.h>
#endif

struct EngineSettings {
    std::atomic<float> scale{1.0f};
    std::atomic<int> fpsCap{60};
    std::atomic<int> vsync{0};
};
static EngineSettings g_settings;

static std::string probe(void* lib) {
    auto gipa = reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(lib, "vkGetInstanceProcAddr"));
    if (!gipa) return {};
    auto create = reinterpret_cast<PFN_vkCreateInstance>(gipa(nullptr, "vkCreateInstance"));
    VkApplicationInfo app{};
    app.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    app.apiVersion = VK_API_VERSION_1_0;
    VkInstanceCreateInfo info{};
    info.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    info.pApplicationInfo = &app;
    VkInstance inst = VK_NULL_HANDLE;
    if (!create || create(&info, nullptr, &inst) != VK_SUCCESS) return {};
    auto destroy = reinterpret_cast<PFN_vkDestroyInstance>(gipa(inst, "vkDestroyInstance"));
    auto devices = reinterpret_cast<PFN_vkEnumeratePhysicalDevices>(gipa(inst, "vkEnumeratePhysicalDevices"));
    auto props = reinterpret_cast<PFN_vkGetPhysicalDeviceProperties>(gipa(inst, "vkGetPhysicalDeviceProperties"));
    uint32_t count = 1;
    VkPhysicalDevice dev = VK_NULL_HANDLE;
    std::string out;
    VkResult r = devices(inst, &count, &dev);
    if ((r == VK_SUCCESS || r == VK_INCOMPLETE) && count > 0) {
        VkPhysicalDeviceProperties p{};
        props(dev, &p);
        out = std::string(p.deviceName) + " (" + std::to_string(p.driverVersion) + ")";
    }
    destroy(inst, nullptr);
    return out;
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_recomp_launcher_Native_probeDriver(JNIEnv* env, jobject, jstring hooks,
                                            jstring dir, jstring name) {
#ifdef HAS_ADRENOTOOLS
    auto str = [env](jstring s) {
        const char* c = env->GetStringUTFChars(s, nullptr);
        std::string r(c ? c : "");
        if (c) env->ReleaseStringUTFChars(s, c);
        return r;
    };
    const std::string h = str(hooks), d = str(dir), n = str(name);
    if (!n.empty() && android_get_device_api_level() >= 28) {
        void* lib = adrenotools_open_libvulkan(RTLD_NOW, ADRENOTOOLS_DRIVER_CUSTOM, nullptr,
            h.c_str(), d.c_str(), n.c_str(), nullptr, nullptr);
        if (lib) {
            std::string r = probe(lib);
            if (!r.empty()) return env->NewStringUTF(("Custom: " + r).c_str());
        }
    }
#endif
    void* sys = dlopen("libvulkan.so", RTLD_NOW);
    std::string r = sys ? probe(sys) : std::string();
    return env->NewStringUTF(r.empty() ? "Vulkan non disponibile" : ("Sistema: " + r).c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_dev_recomp_launcher_Native_applySettings(JNIEnv*, jobject, jfloat scale, jint fps, jint vsync) {
    g_settings.scale = scale;
    g_settings.fpsCap = fps;
    g_settings.vsync = vsync;
}
