"""Performance changes, run inside winlator/ after limbo.patch. Fails if the source no longer matches."""
def sub(path, old, new):
    s = open(path).read()
    assert s.count(old) == 1, f"{path}: expected one {old!r}"
    open(path, "w").write(s.replace(old, new))

J = "app/src/main/java/com/winlator/"
A = J + "LimboActivity.java"
for key in ("box64Preset", "startupSelection"):
    assert f'"{key}"' in open(J + "container/Container.java").read(), "missing setting " + key

sub(A, 'CONTAINER = "Limbo OT6.5"', 'CONTAINER = "Limbo OT6.5 Fast"')
sub(A, 'data.put("screenSize", "960x544");', '''data.put("screenSize", "854x480");
            data.put("box64Preset", "PERFORMANCE");
            data.put("startupSelection", 2);''')
sub(A, 'DXVK_FRAME_RATE=30 DXVK_HUD=fps', 'DXVK_FRAME_RATE=30 DXVK_HUD=fps DXVK_ASYNC=1 DXVK_STATE_CACHE=1 DXVK_LOG_LEVEL=none WINEDEBUG=-all MESA_VK_WSI_PRESENT_MODE=mailbox')

cvars = """r.ShadowQuality=0 r.PostProcessAAQuality=0 r.MotionBlurQuality=0 r.BloomQuality=0
r.AmbientOcclusionLevels=0 r.SSR.Quality=0 r.DepthOfFieldQuality=0 r.LensFlareQuality=0
r.SceneColorFringeQuality=0 r.RefractionQuality=0 r.MaterialQualityLevel=0 r.DetailMode=0
r.MaxAnisotropy=0 r.ViewDistanceScale=0.6 foliage.DensityScale=0 grass.DensityScale=0
r.Streaming.PoolSize=600 r.VSync=0""".split()
ini = "\\n[SystemSettings]\\n" + "\\n".join(cvars) + "\\n"
sub(A, 'Intent intent = new Intent(this, XServerDisplayActivity.class);',
    'tune(container);\n        Intent intent = new Intent(this, XServerDisplayActivity.class);')
sub(A, '    private void launch(Container container, File main) {', '''    /** Adds low graphics settings to the game's Engine.ini, once. */
    private void tune(Container container) {
        File dir = new File(container.getRootDir(), ".wine/drive_c/users/xuser/AppData/Local/FortniteGame/Saved/Config/WindowsClient");
        File done = new File(dir, "limbo-perf.done");
        if (done.exists()) return;
        dir.mkdirs();
        try (java.io.FileWriter out = new java.io.FileWriter(new File(dir, "Engine.ini"), true)) {
            out.write("%s");
            done.createNewFile();
        }
        catch (IOException e) { android.util.Log.w("Limbo", e); }
    }

    private void launch(Container container, File main) {''' % ini)

sub("app/src/main/AndroidManifest.xml", 'android:allowAudioPlaybackCapture="true"',
    'android:allowAudioPlaybackCapture="true"\n        android:appCategory="game"\n        android:isGame="true"')
# release build: native code is compiled with optimisation (debug is not)
open("app/build.gradle", "a").write("\nandroid { buildTypes { release { signingConfig signingConfigs.debug; minifyEnabled false; shrinkResources false } } }\n")
