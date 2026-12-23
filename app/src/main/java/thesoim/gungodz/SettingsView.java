package thesoim.gungodz;

import android.content.Context;
import android.graphics.Canvas;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings screen drawn with the game's own font and gold plates (see PixelUi), so it looks like another game menu.
 * Rows: section headers, choice buttons (tap to cycle), sliders (drag), and action buttons. The list scrolls by dragging.
 * Every change is written to SharedPreferences immediately.
 */
public class SettingsView extends View {
    public interface Host { void close(); void startEditLayout(); boolean sustainedSupported(); }
    private interface Change { void apply(Row r); }

    private static final int HEADER = 0, CHOICE = 1, SLIDER = 2, ACTION = 3;
    private static final class Row {
        int type; String label; String[] opts; int idx; int min, max, step, val; Runnable action; Change change;
        int top, bottom;   // content coordinates, filled by layout
    }

    private final PixelUi ui;
    private final ControlsConfig cc;
    private final GameSettings gs;
    private final Host host;
    private final List<Row> rows = new ArrayList<>();
    private final int slop;
    private int ts, k, insL, insT, insR, insB;
    private int barH, listTop, contentH, left, right;
    private float scroll;
    private int downRow = -2;            // -2 none, -1 back button, >=0 row index
    private float downX, downY, lastY;
    private boolean dragging, sliding;

    public SettingsView(Context c, Host host) {
        super(c);
        this.host = host; this.ui = PixelUi.get(c); this.cc = new ControlsConfig(c); this.gs = new GameSettings(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        buildRows();
    }

    // ------------------------------------------------------------ rows
    private Row header(String t) { Row r = new Row(); r.type = HEADER; r.label = t; rows.add(r); return r; }
    private Row choice(String label, String[] opts, int idx, Change ch) {
        Row r = new Row(); r.type = CHOICE; r.label = label; r.opts = opts; r.idx = idx; r.change = ch; rows.add(r); return r;
    }
    private Row slider(String label, int min, int max, int step, int val, Change ch) {
        Row r = new Row(); r.type = SLIDER; r.label = label; r.min = min; r.max = max; r.step = step; r.val = val; r.change = ch; rows.add(r); return r;
    }
    private Row action(String label, Runnable a) { Row r = new Row(); r.type = ACTION; r.label = label; r.action = a; rows.add(r); return r; }
    private static final String[] ONOFF = {"OFF", "ON"};

    private void buildRows() {
        rows.clear();
        header("DISPLAY");
        int fi = 1; for (int i = 0; i < GameSettings.FPS_CAPS.length; i++) if (GameSettings.FPS_CAPS[i] == gs.fpsCap) fi = i;
        choice("FRAME RATE", new String[] {"30", "60"}, fi, r -> { gs.fpsCap = GameSettings.FPS_CAPS[r.idx]; gs.save(); });
        int ri = 0; for (int i = 0; i < GameSettings.RESOLUTIONS.length; i++) if (GameSettings.RESOLUTIONS[i] == gs.resolution) ri = i;
        choice("RENDER RESOLUTION", new String[] {"100%", "75%", "50%"}, ri, r -> { gs.resolution = GameSettings.RESOLUTIONS[r.idx]; gs.save(); });
        choice("SHOW FPS", ONOFF, gs.showFps ? 1 : 0, r -> { gs.showFps = r.idx == 1; gs.save(); });
        if (host.sustainedSupported())
            choice("SUSTAINED PERFORMANCE", ONOFF, gs.sustained ? 1 : 0, r -> { gs.sustained = r.idx == 1; gs.save(); });

        header("TOUCH CONTROLS");
        choice("TOUCH CONTROLS", ONOFF, cc.enabled ? 1 : 0, r -> { cc.enabled = r.idx == 1; cc.save(); });
        choice("FLOATING STICK", ONOFF, cc.floating ? 1 : 0, r -> { cc.floating = r.idx == 1; cc.save(); });
        slider("LOOK SENSITIVITY", 20, 300, 10, gs.lookSens, r -> { gs.lookSens = r.val; gs.save(); });
        slider("OPACITY", 10, 100, 5, cc.opacity, r -> { cc.opacity = r.val; cc.save(); });
        slider("BUTTON SIZE", 50, 150, 5, cc.scale, r -> { cc.scale = r.val; cc.save(); });
        choice("VIBRATION", ONOFF, gs.haptics ? 1 : 0, r -> { gs.haptics = r.idx == 1; gs.save(); });
        action("MOVE / RESIZE BUTTONS", host::startEditLayout);
        action("RESET CONTROLS", () -> { cc.resetLayout(); cc.reload(); rows.clear(); buildRows(); scroll = 0; invalidate(); });

        header("SHOW BUTTONS");
        for (int i = 0; i < ControlsConfig.ELEMENTS.length; i++) {
            final int e = i;
            choice(ControlsConfig.LABELS[i], ONOFF, cc.isVisible(i) ? 1 : 0, r -> cc.setVisible(e, r.idx == 1));
        }

        header("GAMEPAD");
        choice("AIM SENSITIVITY", new String[] {"LOW", "MEDIUM", "HIGH"}, gs.aimSens, r -> { gs.aimSens = r.idx; gs.save(); });
    }

    // ------------------------------------------------------------ layout
    @Override public WindowInsets onApplyWindowInsets(WindowInsets in) {
        insL = in.getSystemWindowInsetLeft(); insT = in.getSystemWindowInsetTop();
        insR = in.getSystemWindowInsetRight(); insB = in.getSystemWindowInsetBottom();
        if (Build.VERSION.SDK_INT >= 28 && in.getDisplayCutout() != null) {
            insL = Math.max(insL, in.getDisplayCutout().getSafeInsetLeft()); insT = Math.max(insT, in.getDisplayCutout().getSafeInsetTop());
            insR = Math.max(insR, in.getDisplayCutout().getSafeInsetRight()); insB = Math.max(insB, in.getDisplayCutout().getSafeInsetBottom());
        }
        invalidate();
        return super.onApplyWindowInsets(in);
    }

    private int rowHeight(Row r) { return r.type == HEADER ? 9 * ts : 12 * ts; }
    private void layout() {
        ts = Math.max(3, getHeight() / 216); k = Math.max(2, ts / 2);
        int usable = getWidth() - insL - insR, cw = Math.min(usable, (int) (getHeight() * 1.6f));
        left = insL + (usable - cw) / 2; right = left + cw;
        barH = 14 * ts + insT; listTop = barH + 2 * ts;
        int y = 0;
        for (Row r : rows) { r.top = y; r.bottom = y + rowHeight(r); y = r.bottom + (r.type == HEADER ? ts : 2 * ts); }
        contentH = y;
        float max = Math.max(0, contentH - (getHeight() - insB - listTop));
        scroll = Math.max(0, Math.min(max, scroll));
    }
    private int backL() { return left; }
    private int backR() { return left + 34 * ts; }
    private int backT() { return insT + 2 * ts; }
    private int backB() { return insT + 12 * ts; }

    // ------------------------------------------------------------ drawing
    @Override protected void onDraw(Canvas c) {
        layout();
        c.drawColor(PixelUi.BG);
        c.save(); c.clipRect(0, listTop, getWidth(), getHeight()); c.translate(0, listTop - scroll);
        for (int i = 0; i < rows.size(); i++) drawRow(c, rows.get(i), i == downRow && !dragging);
        c.restore();
        ui.rect(c, 0, 0, getWidth(), barH, PixelUi.BG);
        ui.rect(c, left, barH - ts, right, barH, PixelUi.PANEL_LIGHT);
        ui.goldPlate(c, backL(), backT(), backR(), backB(), k);
        ui.textCentered(c, "BACK", (backL() + backR()) / 2f, (backT() + backB()) / 2f, ts, PixelUi.BLACK);
        ui.textCentered(c, "SETTINGS", (left + right) / 2f, (backT() + backB()) / 2f, ts + 1, PixelUi.WHITE);
    }

    private void drawRow(Canvas c, Row r, boolean pressed) {
        if (r.type == HEADER) {
            ui.text(c, r.label, left + 2 * ts, r.top + 2 * ts, ts, PixelUi.GOLD_TEXT);
            ui.rect(c, left, r.bottom - ts, right, r.bottom, 0xFF5C4A1E);
            return;
        }
        if (r.type == ACTION) {
            ui.goldPlate(c, left, r.top, right, r.bottom, k);
            if (pressed) ui.rect(c, left + k * 4, r.top + k * 4, right - k * 4, r.bottom - k * 4, 0x33000000);
            ui.textCentered(c, r.label, (left + right) / 2f, (r.top + r.bottom) / 2f, ts, PixelUi.BLACK);
            return;
        }
        ui.darkPlate(c, left, r.top, right, r.bottom, ts > 4 ? 2 : 1);
        if (pressed) ui.rect(c, left + 2, r.top + 2, right - 2, r.bottom - 2, 0x22FFFFFF);
        float cy = (r.top + r.bottom) / 2f;
        ui.text(c, r.label, left + 4 * ts, cy - ts * 2, ts, PixelUi.WHITE);
        if (r.type == CHOICE) {
            int vw = 34 * ts, vl = right - vw - 3 * ts, vt = r.top + 2 * ts, vb = r.bottom - 2 * ts;
            ui.goldPlate(c, vl, vt, vl + vw, vb, k);
            ui.textCentered(c, r.opts[r.idx], vl + vw / 2f, cy, ts, PixelUi.BLACK);
        } else {
            int tl = left + (right - left) * 45 / 100, tr = right - 26 * ts, th = 3 * ts;
            ui.rect(c, tl, (int) cy - th, tr, (int) cy + th, PixelUi.PANEL_DARK);
            float f = (r.val - r.min) / (float) (r.max - r.min);
            int kx = tl + (int) ((tr - tl) * f);
            ui.rect(c, tl + ts, (int) cy - th + ts, Math.max(tl + ts, kx), (int) cy + th - ts, 0xFFE7CB7E);
            ui.goldPlate(c, kx - 3 * ts, (int) cy - 5 * ts, kx + 3 * ts, (int) cy + 5 * ts, Math.max(1, k / 2));
            ui.textRight(c, r.val + "%", right - 3 * ts, cy - ts * 2, ts, PixelUi.WHITE);
        }
    }

    // ------------------------------------------------------------ input
    private int rowAt(float y) {
        float cy = y - listTop + scroll;
        if (y < listTop) return -2;
        for (int i = 0; i < rows.size(); i++) if (cy >= rows.get(i).top && cy < rows.get(i).bottom) return i;
        return -2;
    }
    private boolean inBack(float x, float y) { return x >= backL() && x < backR() && y >= backT() && y < backB(); }

    private void setSlider(Row r, float x) {
        int tl = left + (right - left) * 45 / 100, tr = right - 26 * ts;
        float f = Math.max(0f, Math.min(1f, (x - tl) / (float) (tr - tl)));
        int v = r.min + Math.round(f * (r.max - r.min) / r.step) * r.step;
        v = Math.max(r.min, Math.min(r.max, v));
        if (v != r.val) { r.val = v; r.change.apply(r); }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        layout();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = lastY = e.getY(); dragging = false; sliding = false;
                downRow = inBack(downX, downY) ? -1 : rowAt(downY);
                if (downRow >= 0 && rows.get(downRow).type == SLIDER) { sliding = true; setSlider(rows.get(downRow), downX); }
                invalidate(); return true;
            case MotionEvent.ACTION_MOVE:
                if (sliding && downRow >= 0) { setSlider(rows.get(downRow), e.getX()); invalidate(); return true; }
                if (!dragging && Math.abs(e.getY() - downY) > slop) dragging = true;
                if (dragging) { scroll -= e.getY() - lastY; layout(); }
                lastY = e.getY(); invalidate(); return true;
            case MotionEvent.ACTION_UP:
                if (!dragging && !sliding) {
                    if (downRow == -1 && inBack(e.getX(), e.getY())) host.close();
                    else if (downRow >= 0 && rowAt(e.getY()) == downRow) activate(rows.get(downRow));
                }
                downRow = -2; dragging = false; sliding = false; invalidate(); return true;
            case MotionEvent.ACTION_CANCEL:
                downRow = -2; dragging = false; sliding = false; invalidate(); return true;
            default: return true;
        }
    }

    private void activate(Row r) {
        if (r.type == CHOICE) { r.idx = (r.idx + 1) % r.opts.length; r.change.apply(r); }
        else if (r.type == ACTION && r.action != null) r.action.run();
    }
}
