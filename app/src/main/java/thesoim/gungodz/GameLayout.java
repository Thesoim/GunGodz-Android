package thesoim.gungodz;

/**
 * Geometry of the game's letter-boxed 320x200 view on the screen, and of the main-menu SETTINGS plate.
 * Values come from game.droid: room menLevelSelect is 320x200 and LevelSelect creates RemapButton (now labelled SETTINGS)
 * at x = room_width/2 - 52 = 108, y = 160 with the 48x20 sprLevelButton sprite (origin 0,0).
 */
public final class GameLayout {
    private GameLayout() {}
    public static final float VIEW_W = 320f, VIEW_H = 200f;
    public static final float BTN_X = 108f, BTN_Y = 160f, BTN_W = 48f, BTN_H = 20f;

    public static float scale(int w, int h) { return Math.min(w / VIEW_W, h / VIEW_H); }
    public static float offX(int w, int h) { return (w - VIEW_W * scale(w, h)) / 2f; }
    public static float offY(int w, int h) { return (h - VIEW_H * scale(w, h)) / 2f; }

    public static boolean inSettingsButton(float x, float y, int w, int h) {
        float s = scale(w, h), ox = offX(w, h), oy = offY(w, h);
        return x >= ox + BTN_X * s && x < ox + (BTN_X + BTN_W) * s && y >= oy + BTN_Y * s && y < oy + (BTN_Y + BTN_H) * s;
    }
}
