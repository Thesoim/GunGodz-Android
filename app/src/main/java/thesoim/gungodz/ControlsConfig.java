package thesoim.gungodz;

import android.content.Context;
import android.content.SharedPreferences;

/** Persistent touch-control settings: global opacity/size plus per-button position, size and visibility. */
public final class ControlsConfig {
    public static final String[] ELEMENTS = {"stick", "fire", "shank", "w1", "w2", "w3", "w4", "pause"};
    public static final String[] LABELS = {"MOVE", "SHOOT", "SHANK", "WEAPON 1", "WEAPON 2", "WEAPON 3", "WEAPON 4", "PAUSE"};
    // HUD (health bottom-left, ammo bottom-right) occupies the lowest ~15% of the game area, so nothing is placed there.
    private static final float[][] DEFAULT_POS = {
        {0.13f, 0.58f}, {0.90f, 0.56f}, {0.78f, 0.74f},
        {0.62f, 0.12f}, {0.71f, 0.12f}, {0.80f, 0.12f}, {0.89f, 0.12f}, {0.50f, 0.10f}
    };

    private final SharedPreferences sp;
    public int opacity;      // 10..100
    public int scale;        // 50..150 (global)
    public boolean enabled;  // master switch for all touch controls
    public boolean floating; // left-half stick appears under the thumb (PUBG style)

    public ControlsConfig(Context c) {
        sp = c.getSharedPreferences("gungodz_controls", Context.MODE_PRIVATE);
        reload();
    }

    public void reload() {
        opacity = sp.getInt("opacity", 75);
        scale = sp.getInt("scale", 100);
        enabled = sp.getBoolean("enabled", true);
        floating = sp.getBoolean("floating", true);
    }

    public void save() {
        sp.edit().putInt("opacity", opacity).putInt("scale", scale).putBoolean("enabled", enabled).putBoolean("floating", floating).apply();
    }

    public boolean isEditMode() { return sp.getBoolean("edit_mode", false); }
    public void setEditMode(boolean b) { sp.edit().putBoolean("edit_mode", b).apply(); }

    public float getX(int i) { return sp.getFloat("x_" + ELEMENTS[i], DEFAULT_POS[i][0]); }
    public float getY(int i) { return sp.getFloat("y_" + ELEMENTS[i], DEFAULT_POS[i][1]); }
    public void setPos(int i, float x, float y) {
        sp.edit().putFloat("x_" + ELEMENTS[i], x).putFloat("y_" + ELEMENTS[i], y).apply();
    }

    public boolean isVisible(int i) { return sp.getBoolean("vis_" + ELEMENTS[i], true); }
    public void setVisible(int i, boolean v) { sp.edit().putBoolean("vis_" + ELEMENTS[i], v).apply(); }

    /** Per-button size multiplier, 0.5 .. 2.0. */
    public float getElementScale(int i) { return sp.getFloat("sc_" + ELEMENTS[i], 1f); }
    public void setElementScale(int i, float s) {
        sp.edit().putFloat("sc_" + ELEMENTS[i], Math.max(0.5f, Math.min(2f, s))).apply();
    }

    public void resetLayout() {
        SharedPreferences.Editor e = sp.edit();
        for (String n : ELEMENTS) e.remove("x_" + n).remove("y_" + n).remove("sc_" + n).remove("vis_" + n);
        e.putInt("opacity", 75).putInt("scale", 100);
        e.apply();
        reload();
    }
}
