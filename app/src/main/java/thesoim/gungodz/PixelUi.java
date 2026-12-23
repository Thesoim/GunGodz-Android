package thesoim.gungodz;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Locale;

/**
 * Draws text and plates with the game's own assets: the real in-game bitmap font (fntS, 3x4 px glyphs) and the real
 * gold button plate (sprLevelButton, as used by CREDITS / SETTINGS), both extracted unchanged from game.droid.
 * Everything is scaled by whole pixels, nearest-neighbour, exactly like the game does.
 */
public final class PixelUi {
    private static PixelUi instance;
    public static synchronized PixelUi get(Context c) {
        if (instance == null) instance = new PixelUi(c.getApplicationContext());
        return instance;
    }

    public static final int GOLD_TEXT = 0xFFE7CB7E, WHITE = 0xFFFFFFFF, BLACK = 0xFF000000;
    public static final int PANEL = 0xFF161616, PANEL_LIGHT = 0xFF2A2A2A, PANEL_DARK = 0xFF080808, BG = 0xFF0C0C0C;

    private final Bitmap font, plate;
    private final int[] gx = new int[128], gy = new int[128], gw = new int[128], gh = new int[128], gs = new int[128], go = new int[128];
    private final boolean[] has = new boolean[128];
    private final Paint paint = new Paint();
    private final Rect src = new Rect(), dst = new Rect();

    private PixelUi(Context c) {
        Bitmap f = null, p = null;
        try {
            InputStream in = c.getAssets().open("ui/font.png"); f = BitmapFactory.decodeStream(in); in.close();
            in = c.getAssets().open("ui/plate_gold.png"); p = BitmapFactory.decodeStream(in); in.close();
            BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("ui/font.txt"), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                String[] t = line.trim().split(" ");
                if (t.length < 7) continue;
                int ch = Integer.parseInt(t[0]);
                if (ch < 0 || ch >= 128) continue;
                gx[ch] = Integer.parseInt(t[1]); gy[ch] = Integer.parseInt(t[2]);
                gw[ch] = Integer.parseInt(t[3]); gh[ch] = Integer.parseInt(t[4]);
                gs[ch] = Integer.parseInt(t[5]); go[ch] = Integer.parseInt(t[6]);
                has[ch] = true;
            }
            r.close();
        } catch (Exception e) {
            throw new IllegalStateException("UI assets missing: " + e);
        }
        font = f; plate = p;
        paint.setAntiAlias(false); paint.setFilterBitmap(false);
    }

    public int textWidth(String s, int scale) {
        s = s.toUpperCase(Locale.ROOT);
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            w += (ch < 128 && has[ch] ? gs[ch] : 4) * scale;
        }
        return w;
    }
    public int textHeight(int scale) { return 4 * scale; }

    public void text(Canvas c, String s, float x, float y, int scale, int color) {
        s = s.toUpperCase(Locale.ROOT);
        paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        int cx = Math.round(x), cy = Math.round(y);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= 128 || !has[ch]) { cx += 4 * scale; continue; }
            if (gw[ch] > 0 && ch != ' ') {
                src.set(gx[ch], gy[ch], gx[ch] + gw[ch], gy[ch] + gh[ch]);
                dst.set(cx + go[ch] * scale, cy, cx + (go[ch] + gw[ch]) * scale, cy + gh[ch] * scale);
                c.drawBitmap(font, src, dst, paint);
            }
            cx += gs[ch] * scale;
        }
        paint.setColorFilter(null);
    }
    public void textCentered(Canvas c, String s, float cx, float cy, int scale, int color) {
        text(c, s, cx - textWidth(s, scale) / 2f, cy - textHeight(scale) / 2f, scale, color);
    }
    public void textRight(Canvas c, String s, float right, float y, int scale, int color) {
        text(c, s, right - textWidth(s, scale), y, scale, color);
    }

    /** Game's gold plate, 9-slice (4 px source border) scaled by whole pixels. */
    public void goldPlate(Canvas c, int l, int t, int r, int b, int k) {
        final int B = 4, pw = plate.getWidth(), ph = plate.getHeight(), e = B * k;
        int[] sx = {0, B, pw - B, pw}, sy = {0, B, ph - B, ph};
        int[] dx = {l, l + e, r - e, r}, dy = {t, t + e, b - e, b};
        if (dx[2] < dx[1]) { dx[1] = dx[2] = (l + r) / 2; }
        if (dy[2] < dy[1]) { dy[1] = dy[2] = (t + b) / 2; }
        for (int j = 0; j < 3; j++)
            for (int i = 0; i < 3; i++) {
                if (dx[i + 1] <= dx[i] || dy[j + 1] <= dy[j]) continue;
                src.set(sx[i], sy[j], sx[i + 1], sy[j + 1]); dst.set(dx[i], dy[j], dx[i + 1], dy[j + 1]);
                c.drawBitmap(plate, src, dst, paint);
            }
    }

    private final Paint fill = new Paint();
    /** Dark beveled panel, same look as the level-select tiles. */
    public void darkPlate(Canvas c, int l, int t, int r, int b, int k) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(PANEL_DARK); c.drawRect(l, t, r, b, fill);
        fill.setColor(PANEL_LIGHT); c.drawRect(l, t, r - k, t + k, fill); c.drawRect(l, t, l + k, b - k, fill);
        fill.setColor(PANEL); c.drawRect(l + k, t + k, r - k, b - k, fill);
    }
    public void rect(Canvas c, int l, int t, int r, int b, int color) {
        fill.setStyle(Paint.Style.FILL); fill.setColor(color); c.drawRect(l, t, r, b, fill);
    }
}
