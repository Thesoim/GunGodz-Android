package thesoim.gungodz;

import android.graphics.Bitmap;
import android.graphics.Color;

/**
 * Pixel-art glyphs for the touch controls. Every glyph exists in two palettes (idle / pressed) and is scaled
 * only by whole pixels with nearest-neighbour filtering so the art stays crisp like the game's own sprites.
 * Palette letters: '#' white, 'y' brass yellow, 'r' red, 'g' grey, 'k' near-black, '.' transparent.
 */
public final class PixelIcons {
    private PixelIcons() {}

    public static final int YELLOW = 0xFFF2B90F, RED = 0xFFD8321E, WHITE = 0xFFF4F1E8, GREY = 0xFF8C8C96, BLACK = 0xFF15151C;

    /** Cartridge: shoot. */
    public static final String[] BULLET = {
        "...y...",
        "..yyy..",
        ".yyyyy.",
        ".y#yyy.",
        ".y#yyy.",
        ".y#yyy.",
        ".yyyyy.",
        ".ggggg.",
        ".#####.",
        ".#####.",
        ".#####.",
        ".gggggg"};
    /** Pistol silhouette, grip down-left, muzzle right. */
    public static final String[] PISTOL = {
        "############.",
        "############.",
        "############.",
        "##########...",
        "..##..###....",
        "..###.#......",
        "..###........",
        "..###........"};
    /** Combat knife, blade up-right. */
    public static final String[] KNIFE = {
        "..........#.",
        ".........###",
        "........###.",
        ".......###..",
        "......###...",
        ".....###....",
        "..y.###.....",
        "...yy##.....",
        "....yy......",
        "..ggy.......",
        ".ggg........",
        "ggg........."};
    /** Triangular direction arrow pointing up (rotated at draw time for the other directions). */
    public static final String[] ARROW_UP = {
        "...#...",
        "..###..",
        ".#####.",
        "#######"};
    public static final String[] PAUSE = {
        "###..###", "###..###", "###..###", "###..###", "###..###", "###..###", "###..###", "###..###"};

    private static int color(char c, boolean pressed) {
        switch (c) {
            case '#': return pressed ? BLACK : WHITE;
            case 'y': return pressed ? BLACK : YELLOW;
            case 'r': return pressed ? BLACK : RED;
            case 'g': return pressed ? 0xFF4A4A52 : GREY;
            case 'k': return BLACK;
            default: return Color.TRANSPARENT;
        }
    }

    public static Bitmap build(String[] rows, boolean pressed) {
        int h = rows.length, w = 0;
        for (String r : rows) w = Math.max(w, r.length());
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                b.setPixel(x, y, x < rows[y].length() ? color(rows[y].charAt(x), pressed) : Color.TRANSPARENT);
        return b;
    }

    private static final String[][] DIGITS = {
        {"..#", ".##", "..#", "..#", "..#"},      // 1
        {"###", "..#", "###", "#..", "###"},      // 2
        {"###", "..#", "###", "..#", "###"},      // 3
        {"#.#", "#.#", "###", "..#", "..#"}};     // 4

    /** Weapon slot button glyph: pistol with the key number (1-4) underneath, as the game selects weapons with 1-4. */
    public static Bitmap weaponSlot(int slot, boolean pressed) {
        Bitmap gun = build(PISTOL, pressed), num = build(DIGITS[slot - 1], pressed);
        int w = gun.getWidth(), h = gun.getHeight() + 2 + num.getHeight();
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < gun.getHeight(); y++) for (int x = 0; x < w; x++) out.setPixel(x, y, gun.getPixel(x, y));
        int ox = (w - num.getWidth()) / 2, oy = gun.getHeight() + 2;
        for (int y = 0; y < num.getHeight(); y++) for (int x = 0; x < num.getWidth(); x++) {
            int c = num.getPixel(x, y);
            if (c != Color.TRANSPARENT) out.setPixel(ox + x, oy + y, pressed ? c : YELLOW);
        }
        return out;
    }
}
