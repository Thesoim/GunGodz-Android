package thesoim.gungodz;

import android.content.Context;
import android.content.SharedPreferences;

/** Display / performance / gamepad preferences. Touch-control layout lives in ControlsConfig. */
public final class GameSettings {
    public static final int[] FPS_CAPS = {30, 60};                       // the game's logic is frame-locked: >60 would speed it up
    public static final int[] RESOLUTIONS = {100, 75, 50};              // % of native surface size
    public static final float[] AIM_SENS = {0.6f, 1.0f, 1.6f};

    private final SharedPreferences sp;
    public int lookSens = 100;                    // touch-look speed, percent
    public int fpsCap, resolution, aimSens;       // fpsCap value, resolution %, aim index 0..2
    public boolean showFps, sustained, haptics;

    public GameSettings(Context c) {
        sp = c.getSharedPreferences("gungodz_settings", Context.MODE_PRIVATE);
        reload();
    }
    public void reload() {
        fpsCap = sp.getInt("fps_cap", 60);
        if (fpsCap != 30) fpsCap = 60;
        resolution = sp.getInt("resolution", 100);
        aimSens = sp.getInt("aim_sens", 1);
        lookSens = Math.max(20, Math.min(300, sp.getInt("look_sens", 100)));
        showFps = sp.getBoolean("show_fps", false);
        sustained = sp.getBoolean("sustained", false);
        haptics = sp.getBoolean("haptics", true);
    }
    public void save() {
        sp.edit().putInt("fps_cap", fpsCap).putInt("resolution", resolution).putInt("aim_sens", aimSens).putInt("look_sens", lookSens)
            .putBoolean("show_fps", showFps).putBoolean("sustained", sustained).putBoolean("haptics", haptics).apply();
    }
    public float aimFactor() { return AIM_SENS[Math.max(0, Math.min(2, aimSens))]; }
}
