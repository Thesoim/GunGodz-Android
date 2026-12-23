package thesoim.gungodz;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.util.SparseIntArray;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

/**
 * Transparent layer above the GLSurfaceView.
 *  - Main menu room: Telegram badge, "Port By", "Release" (long-press the texts for Credits / Settings).
 *  - Gameplay rooms: pixel-art touch controls (move stick, shoot, shank, previous/next weapon, pause).
 * Each pointer id is bound to exactly one target on ACTION_DOWN and keeps it until UP/CANCEL, so movement,
 * shooting and the aim area never steal each other's finger (full multi-touch).
 */
public class OverlayView extends View {
    public interface Sink {
        void touch(int type, int id, float x, float y);   // MotionEvent.ACTION_DOWN/UP/MOVE (menus only)
        void fire(boolean down);                           // shoot button: left mouse button of device 0
        void look(float dxScreenPx);                       // horizontal finger movement of the look pointer (gameplay)
        void key(boolean down, int androidKeyCode);
        void openSettings();
        void pauseGame();
        void openTelegram();
    }

    private static final int T_GAME = -1, T_UI = -2, T_LOOK = -3;
    private static final int I_STICK = 0, I_FIRE = 1, I_SHANK = 2, I_W1 = 3, I_W4 = 6, I_PAUSE = 7, N = 8;
    private static final int B_MINUS = 0, B_PLUS = 1, B_RESET = 2, B_DONE = 3;

    private final Sink sink;
    private final ControlsConfig cfg;
    private final Paint fill = new Paint(), line = new Paint(), text = new Paint(), bmp = new Paint();
    private final Bitmap telegram;
    private final Bitmap[] idle = new Bitmap[N], pressedIcon = new Bitmap[N];
    private final Bitmap arrowIdle, arrowActive;
    private final Path path = new Path();
    private final SparseIntArray targets = new SparseIntArray();
    private final float[] cx = new float[N], cy = new float[N];
    private final Rect tgRect = new Rect();
    private final Rect[] editBtn = {new Rect(), new Rect(), new Rect(), new Rect()};
    private final String[] editLabel = {"SIZE -", "SIZE +", "RESET", "DONE"};

    private boolean playing = false, mainMenu = false, editMode = false;
    private volatile boolean gamepadActive = false;
    private int insL, insT, insR, insB;
    private float density;
    private final GameSettings gset;
    private final PixelUi ui;
    private int fps = -1;

    private int stickPointer = -1, lookPointer = -1;
    private float sCx, sCy, lookLastX;       // active (floating) stick centre, last look x
    private float stickDX, stickDY;
    private boolean kw, ka, ks, kd;
    private final boolean[] down = new boolean[N];
    private final int[] btnPointer = {-1, -1, -1, -1, -1, -1, -1, -1};
    private int editDrag = -1, editPointer = -1, selected = I_FIRE;
    private float aimX, aimY;

    public OverlayView(Context c, Sink s, ControlsConfig cfg) {
        super(c);
        this.sink = s; this.cfg = cfg; this.gset = new GameSettings(c); this.ui = PixelUi.get(c);
        density = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false); setFocusable(false);
        bmp.setFilterBitmap(false); bmp.setAntiAlias(false);
        fill.setAntiAlias(false); fill.setStyle(Paint.Style.FILL);
        line.setAntiAlias(false); line.setStyle(Paint.Style.STROKE);
        text.setAntiAlias(false); text.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        telegram = BitmapFactory.decodeResource(c.getResources(), R.drawable.telegram);
        // idle / pressed glyph for every button (the stick has its own arrows)
        idle[I_FIRE] = PixelIcons.build(PixelIcons.BULLET, false);       pressedIcon[I_FIRE] = PixelIcons.build(PixelIcons.BULLET, true);
        idle[I_SHANK] = PixelIcons.build(PixelIcons.KNIFE, false);       pressedIcon[I_SHANK] = PixelIcons.build(PixelIcons.KNIFE, true);
        for (int k = 0; k < 4; k++) { idle[I_W1 + k] = PixelIcons.weaponSlot(k + 1, false); pressedIcon[I_W1 + k] = PixelIcons.weaponSlot(k + 1, true); }
        idle[I_PAUSE] = PixelIcons.build(PixelIcons.PAUSE, false);       pressedIcon[I_PAUSE] = PixelIcons.build(PixelIcons.PAUSE, true);
        arrowIdle = PixelIcons.build(PixelIcons.ARROW_UP, false);
        String[] act = new String[PixelIcons.ARROW_UP.length];
        for (int i = 0; i < act.length; i++) act[i] = PixelIcons.ARROW_UP[i].replace('#', 'y');
        arrowActive = PixelIcons.build(act, false);
        editMode = cfg.isEditMode();
    }

    // ------------------------------------------------------------------ state
    public void setRoomState(boolean p, boolean menu) {
        playing = p; mainMenu = menu;
        if (!controlsVisible()) releaseAll();
        postInvalidate();
    }
    public void reloadConfig() {
        cfg.reload(); gset.reload();
        editMode = cfg.isEditMode();
        if (!controlsVisible()) releaseAll();
        postInvalidate();
    }
    public void setGamepadActive(boolean g) {
        if (gamepadActive == g) return;
        gamepadActive = g;
        if (g) releaseAll();
        postInvalidate();
    }
    public void setAim(float x, float y) { aimX = x; aimY = y; }
    public void setFps(int f) { if (f != fps) { fps = f; postInvalidate(); } }
    private void buzz() { if (gset.haptics) performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); }
    private boolean controlsVisible() { return editMode || (cfg.enabled && !gamepadActive && playing); }
    private boolean menuVisible() { return !editMode && mainMenu; }
    private boolean shown(int i) { return editMode || cfg.isVisible(i); }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets in) {
        insL = in.getSystemWindowInsetLeft(); insT = in.getSystemWindowInsetTop();
        insR = in.getSystemWindowInsetRight(); insB = in.getSystemWindowInsetBottom();
        if (Build.VERSION.SDK_INT >= 28 && in.getDisplayCutout() != null) {
            insL = Math.max(insL, in.getDisplayCutout().getSafeInsetLeft());
            insT = Math.max(insT, in.getDisplayCutout().getSafeInsetTop());
            insR = Math.max(insR, in.getDisplayCutout().getSafeInsetRight());
            insB = Math.max(insB, in.getDisplayCutout().getSafeInsetBottom());
        }
        postInvalidate();
        return super.onApplyWindowInsets(in);
    }

    // ------------------------------------------------------------------ layout
    private float unit() { return Math.min(getWidth(), getHeight()) * 0.13f * (cfg.scale / 100f); }
    private float baseRadius(int i) {
        switch (i) {
            case I_STICK: return 1.45f; case I_FIRE: return 1.0f; case I_SHANK: return 0.82f;
            case I_PAUSE: return 0.55f; default: return 0.56f;
        }
    }
    private float radius(int i) { return unit() * baseRadius(i) * cfg.getElementScale(i); }
    private void layoutAll() {
        float w = getWidth() - insL - insR, h = getHeight() - insT - insB;
        for (int i = 0; i < N; i++) { cx[i] = insL + cfg.getX(i) * w; cy[i] = insT + cfg.getY(i) * h; }
        int pad = (int) (10 * density);
        int tg = Math.min(getWidth(), getHeight()) / 7;
        tgRect.set(insL + pad, insT + pad, insL + pad + tg, insT + pad + tg);
        int bh = (int) (30 * density), bw = (int) (84 * density), gap = pad / 2;
        int total = 4 * bw + 3 * gap, x0 = getWidth() / 2 - total / 2;
        for (int k = 0; k < 4; k++) editBtn[k].set(x0 + k * (bw + gap), insT + pad, x0 + k * (bw + gap) + bw, insT + pad + bh);
    }

    // ------------------------------------------------------------------ drawing helpers
    /** Pixel-art octagon (stepped corners), the shape language of the game's own UI plates. */
    private void octagon(Canvas c, float x, float y, float r, Paint p) {
        float n = r * 0.34f;
        path.reset();
        path.moveTo(x - r + n, y - r); path.lineTo(x + r - n, y - r); path.lineTo(x + r, y - r + n);
        path.lineTo(x + r, y + r - n); path.lineTo(x + r - n, y + r); path.lineTo(x - r + n, y + r);
        path.lineTo(x - r, y + r - n); path.lineTo(x - r, y - r + n); path.close();
        c.drawPath(path, p);
    }
    private void plate(Canvas c, float x, float y, float r, boolean pressed, int a) {
        float px = Math.max(2f, r / 14f);
        fill.setColor(Color.BLACK); fill.setAlpha(a / 3);                 // soft drop shadow
        octagon(c, x + px, y + px * 1.5f, r, fill);
        fill.setColor(pressed ? PixelIcons.YELLOW : PixelIcons.BLACK); fill.setAlpha(pressed ? a : a * 7 / 10);
        octagon(c, x, y, r, fill);
        line.setStrokeWidth(px * 1.6f); line.setColor(Color.BLACK); line.setAlpha(a);
        octagon(c, x, y, r, line);                                          // black outline
        line.setStrokeWidth(px); line.setColor(pressed ? PixelIcons.WHITE : PixelIcons.YELLOW); line.setAlpha(a);
        octagon(c, x, y, r - px * 1.3f, line);                              // yellow rim
        fill.setAlpha(255); line.setAlpha(255);
    }
    private void glyph(Canvas c, Bitmap b, float x, float y, float maxSize, int a) {
        float s = (float) Math.max(1, Math.floor(maxSize / Math.max(b.getWidth(), b.getHeight())));
        float w = b.getWidth() * s, h = b.getHeight() * s;
        bmp.setAlpha(a);
        c.drawBitmap(b, null, new RectF(Math.round(x - w / 2), Math.round(y - h / 2), Math.round(x + w / 2), Math.round(y + h / 2)), bmp);
    }
    private void arrow(Canvas c, float x, float y, float deg, float size, boolean active, int a) {
        c.save(); c.translate(x, y); c.rotate(deg);
        glyph(c, active ? arrowActive : arrowIdle, 0, 0, size, a);
        c.restore();
    }
    private void drawStick(Canvas c, int a) {
        float r = radius(I_STICK), x = stickPointer != -1 ? sCx : cx[I_STICK], y = stickPointer != -1 ? sCy : cy[I_STICK];
        plate(c, x, y, r, false, a);
        float d = r * 0.60f, s = r * 0.30f;
        arrow(c, x, y - d, 0, s, kw, a); arrow(c, x + d, y, 90, s, kd, a);
        arrow(c, x, y + d, 180, s, ks, a); arrow(c, x - d, y, 270, s, ka, a);
        float kr = r * 0.36f, kx = x + stickDX, ky = y + stickDY, px = Math.max(2f, kr / 7f);
        fill.setColor(stickPointer != -1 ? PixelIcons.YELLOW : 0xFF3A3A44); fill.setAlpha(a);
        octagon(c, kx, ky, kr, fill);
        line.setStrokeWidth(px * 1.4f); line.setColor(Color.BLACK); line.setAlpha(a); octagon(c, kx, ky, kr, line);
        fill.setAlpha(255); line.setAlpha(255);
    }
    private void drawButton(Canvas c, int i, int a) {
        boolean p = down[i];
        float r = radius(i);
        plate(c, cx[i], cy[i], r, p, a);
        glyph(c, p ? pressedIcon[i] : idle[i], cx[i], cy[i], r * (i >= I_W1 && i <= I_W4 ? 1.25f : 1.05f), a);
    }
    private void editButton(Canvas c, Rect r, String label) {
        int ts = Math.max(2, (int) (density * 1.6f));
        ui.goldPlate(c, r.left, r.top, r.right, r.bottom, Math.max(1, ts / 2));
        ui.textCentered(c, label, r.centerX(), r.centerY(), ts, PixelUi.BLACK);
    }

    @Override protected void onDraw(Canvas c) {
        layoutAll();
        if (controlsVisible()) {
            int a = (int) (255 * cfg.opacity / 100f);
            for (int i = 0; i < N; i++) {
                if (!shown(i)) continue;
                int ai = (editMode && !cfg.isVisible(i)) ? a / 3 : a;
                if (i == I_STICK) drawStick(c, ai); else drawButton(c, i, ai);
                if (editMode && i == selected) {
                    line.setStrokeWidth(2 * density); line.setColor(Color.WHITE);
                    octagon(c, cx[i], cy[i], radius(i) + 6 * density, line);
                }
            }
            if (editMode) for (int k = 0; k < 4; k++) editButton(c, editBtn[k], editLabel[k]);
        }
        if (menuVisible()) {
            bmp.setAlpha(255);
            c.drawBitmap(telegram, null, tgRect, bmp);
            int ts = Math.max(2, Math.round(Math.min(getWidth(), getHeight()) / 200f * 0.9f));
            float pad = 8 * density;
            int base = (int) (getHeight() - insB - pad - ui.textHeight(ts));
            ui.text(c, "By Port The Soim", insL + pad + 1, base + 1, ts, PixelUi.BLACK);
            ui.text(c, "By Port The Soim", insL + pad, base, ts, PixelUi.WHITE);
            String v = "v1.0.0";
            ui.textRight(c, v, getWidth() - insR - pad + 1, base + 1, ts, PixelUi.BLACK);
            ui.textRight(c, v, getWidth() - insR - pad, base, ts, PixelUi.WHITE);
        }
        if (gset.showFps && fps >= 0) {
            int ts = Math.max(2, Math.round(Math.min(getWidth(), getHeight()) / 200f * 0.8f));
            ui.textRight(c, "FPS " + fps, getWidth() - insR - 8 * density, insT + 6 * density, ts, PixelUi.GOLD_TEXT);
        }
    }

    // ------------------------------------------------------------------ input
    private int hitElement(float x, float y) {
        for (int i = N - 1; i >= 0; i--) {
            if (!shown(i)) continue;
            float r = radius(i) * 1.12f;
            if (Math.abs(x - cx[i]) <= r && Math.abs(y - cy[i]) <= r) return i;
        }
        return -1;
    }

    @Override public boolean onTouchEvent(MotionEvent ev) {
        layoutAll();
        int act = ev.getActionMasked(), idx = ev.getActionIndex();
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            if (gamepadActive) { gamepadActive = false; postInvalidate(); }
            handleDown(ev.getPointerId(idx), ev.getX(idx), ev.getY(idx));
        } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP) {
            handleUp(ev.getPointerId(idx), ev.getX(idx), ev.getY(idx));
        } else if (act == MotionEvent.ACTION_CANCEL) {
            for (int i = 0; i < ev.getPointerCount(); i++) handleUp(ev.getPointerId(i), ev.getX(i), ev.getY(i));
        } else if (act == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < ev.getPointerCount(); i++) handleMove(ev.getPointerId(i), ev.getX(i), ev.getY(i));
        }
        postInvalidate();
        return true;
    }

    private void handleDown(int id, float x, float y) {
        if (editMode) {
            targets.put(id, T_UI);
            for (int k = 0; k < 4; k++) if (editBtn[k].contains((int) x, (int) y)) { editAction(k); return; }
            int e = hitElement(x, y);
            if (e >= 0 && editDrag == -1) { editDrag = e; editPointer = id; selected = e; }
            return;
        }
        if (menuVisible()) {
            if (tgRect.contains((int) x, (int) y)) { targets.put(id, T_UI); sink.openTelegram(); return; }
            if (GameLayout.inSettingsButton(x, y, getWidth(), getHeight())) { targets.put(id, T_UI); sink.openSettings(); return; }
        }
        if (controlsVisible()) {
            int e = hitElement(x, y);
            if (e == I_STICK && stickPointer == -1) { stickPointer = id; sCx = cx[I_STICK]; sCy = cy[I_STICK]; targets.put(id, I_STICK); updateStick(x, y); return; }
            if (e > I_STICK && btnPointer[e] == -1) { btnPointer[e] = id; targets.put(id, e); press(e, true); return; }
            // free area, PUBG style: left half = floating move stick, right half = look
            if (x < getWidth() / 2f) {
                if (cfg.floating && stickPointer == -1 && shown(I_STICK)) {
                    float r = radius(I_STICK);
                    sCx = Math.max(insL + r * 0.8f, Math.min(getWidth() / 2f - r * 0.3f, x));
                    sCy = Math.max(insT + r * 0.8f, Math.min(getHeight() - insB - r * 0.8f, y));
                    stickPointer = id; targets.put(id, I_STICK); updateStick(x, y); return;
                }
            } else if (lookPointer == -1) {
                lookPointer = id; lookLastX = x; targets.put(id, T_LOOK); return;
            }
        }
        if (playing) { targets.put(id, T_UI); return; }   // in a level a touch is never sent to the game as a mouse position
        targets.put(id, T_GAME);
        aimX = x; aimY = y;
        sink.touch(MotionEvent.ACTION_DOWN, id, x, y);
    }

    private void editAction(int k) {
        if (k == B_DONE) { cfg.setEditMode(false); editMode = false; }
        else if (k == B_RESET) { cfg.resetLayout(); }
        else cfg.setElementScale(selected, cfg.getElementScale(selected) + (k == B_PLUS ? 0.1f : -0.1f));
    }

    private void handleMove(int id, float x, float y) {
        int t = targets.get(id, T_UI);
        if (t == T_GAME) { aimX = x; aimY = y; sink.touch(MotionEvent.ACTION_MOVE, id, x, y); }
        else if (t == I_STICK) updateStick(x, y);
        else if (t == T_LOOK) { sink.look(x - lookLastX); lookLastX = x; }
        else if (editMode && id == editPointer && editDrag >= 0) {
            float w = getWidth() - insL - insR, h = getHeight() - insT - insB;
            cfg.setPos(editDrag, Math.max(0.03f, Math.min(0.97f, (x - insL) / w)), Math.max(0.05f, Math.min(0.95f, (y - insT) / h)));
        }
    }

    private void handleUp(int id, float x, float y) {
        int t = targets.get(id, T_UI);
        targets.delete(id);
        if (t == T_GAME) sink.touch(MotionEvent.ACTION_UP, id, x, y);
        else if (t == I_STICK) { stickPointer = -1; stickDX = stickDY = 0; applyStickKeys(false, false, false, false); }
        else if (t == T_LOOK) { lookPointer = -1; }
        else if (t > I_STICK) { btnPointer[t] = -1; press(t, false); }
        if (id == editPointer) { editPointer = -1; editDrag = -1; }
    }

    private void updateStick(float x, float y) {
        float r = radius(I_STICK);
        float dx = x - sCx, dy = y - sCy;
        float len = (float) Math.hypot(dx, dy);
        if (len > r * 0.7f) { dx = dx / len * r * 0.7f; dy = dy / len * r * 0.7f; len = r * 0.7f; }
        stickDX = dx; stickDY = dy;
        boolean live = len > r * 0.2f;
        float nx = live ? dx / len : 0, ny = live ? dy / len : 0;
        applyStickKeys(live && ny < -0.45f, live && nx < -0.45f, live && ny > 0.45f, live && nx > 0.45f);
    }

    private void applyStickKeys(boolean w, boolean a, boolean s, boolean d) {
        if (w != kw) { kw = w; sink.key(w, KeyEvent.KEYCODE_W); }
        if (a != ka) { ka = a; sink.key(a, KeyEvent.KEYCODE_A); }
        if (s != ks) { ks = s; sink.key(s, KeyEvent.KEYCODE_S); }
        if (d != kd) { kd = d; sink.key(d, KeyEvent.KEYCODE_D); }
    }

    private void press(int e, boolean d) {
        down[e] = d;
        if (d) buzz();
        switch (e) {
            case I_FIRE: sink.fire(d); break;
            case I_SHANK: sink.key(d, KeyEvent.KEYCODE_SPACE); break;
            case 3: sink.key(d, KeyEvent.KEYCODE_1); break;
            case 4: sink.key(d, KeyEvent.KEYCODE_2); break;
            case 5: sink.key(d, KeyEvent.KEYCODE_3); break;
            case 6: sink.key(d, KeyEvent.KEYCODE_4); break;
            case I_PAUSE: if (!d && btnPointer[I_PAUSE] == -1 && playing) sink.pauseGame(); break;
            default: break;
        }
    }

    /** Release every virtual input (controls hidden, app paused, gamepad takeover). */
    public void releaseAll() {
        applyStickKeys(false, false, false, false);
        stickPointer = -1; lookPointer = -1; stickDX = stickDY = 0;
        for (int i = 1; i < N; i++) if (down[i]) press(i, false);
        for (int i = 0; i < N; i++) btnPointer[i] = -1;
        for (int k = 0; k < targets.size(); k++)
            if (targets.valueAt(k) == T_GAME) sink.touch(MotionEvent.ACTION_UP, targets.keyAt(k), aimX, aimY);
        targets.clear();
        editDrag = -1; editPointer = -1;
    }
}
