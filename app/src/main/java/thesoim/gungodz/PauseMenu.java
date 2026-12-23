package thesoim.gungodz;

import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

/** Pause menu. Progress needs no buttons: the game writes it by itself when a level is won. */
final class PauseMenu extends View {
    interface Host { void resumeGame(); void openSettings(); void mainMenu(); void exitGame(); }

    private static final String[] LABELS = {"RESUME", "SETTINGS", "MAIN MENU", "EXIT GAME"};
    private final Host host;
    private final PixelUi ui;
    private final int[][] box = new int[LABELS.length][4];

    PauseMenu(Context c, Host h) {
        super(c);
        host = h; ui = PixelUi.get(c);
        setVisibility(GONE);
    }

    void show(boolean open) { setVisibility(open ? VISIBLE : GONE); invalidate(); }
    boolean isOpen() { return getVisibility() == VISIBLE; }
    void back() { show(false); host.resumeGame(); }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight(), ts = Math.max(2, h / 110);
        ui.rect(c, 0, 0, w, h, 0xE6000000);
        ui.textCentered(c, "PAUSED", w / 2f, h * 0.13f, ts + 1, PixelUi.GOLD_TEXT);
        int bw = Math.min(w * 3 / 4, h), bh = h * 12 / 100, gap = h * 4 / 100, y = h * 26 / 100;
        for (int i = 0; i < LABELS.length; i++, y += bh + gap) {
            box[i][0] = (w - bw) / 2; box[i][1] = y; box[i][2] = (w + bw) / 2; box[i][3] = y + bh;
            ui.goldPlate(c, box[i][0], y, box[i][2], y + bh, Math.max(1, ts / 2));
            ui.textCentered(c, LABELS[i], w / 2f, y + bh / 2f, ts, PixelUi.BLACK);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
        for (int i = 0; i < LABELS.length; i++) {
            if (e.getX() < box[i][0] || e.getX() >= box[i][2] || e.getY() < box[i][1] || e.getY() >= box[i][3]) continue;
            if (i == 0) back();
            else if (i == 1) host.openSettings();
            else if (i == 2) { show(false); host.mainMenu(); }
            else host.exitGame();
            break;
        }
        return true;
    }
}
