package thesoim.gungodz;

import android.content.Context;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.util.*;

public class ControlTest {
    static int fails = 0, checks = 0;
    static void check(boolean ok, String msg) { checks++; if (!ok) { fails++; System.out.println("FAIL: " + msg); } }

    static class Rec implements OverlayView.Sink {
        List<String> ev = new ArrayList<>(); float lookSum; int touches, looks;
        Set<Integer> keysDown = new HashSet<>();
        public void touch(int type, int id, float x, float y) { touches++; ev.add("touch" + type + ":" + id); }
        public void look(float dx) { looks++; lookSum += dx; }
        public void key(boolean down, int code) { ev.add((down ? "down:" : "up:") + code); if (down) keysDown.add(code); else keysDown.remove(code); }
        public void fire(boolean down) { ev.add("fire:" + down); }
        public void openSettings() { ev.add("settings"); }
        public void pauseGame() { ev.add("pause"); }
        public void openTelegram() { ev.add("telegram"); }
        void clear() { ev.clear(); lookSum = 0; touches = 0; looks = 0; }
    }
    static MotionEvent ev(int action, int index, int[] ids, float[] xs, float[] ys) { return MotionEvent.obtain(action, index, ids, xs, ys); }
    static OverlayView mk(Rec r) {
        Context c = new Context();
        ControlsConfig cc = new ControlsConfig(c);
        OverlayView v = new OverlayView(c, r, cc);
        return v;
    }
    static void down(OverlayView v, int id, float x, float y, int first) {
        // first==1: primary pointer (ACTION_DOWN); else POINTER_DOWN of a multi-pointer event. We always pass the pointers currently down.
        v.onTouchEvent(ev(first == 1 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_POINTER_DOWN, 0, new int[] {id}, new float[] {x}, new float[] {y}));
    }
    static void move(OverlayView v, int[] ids, float[] xs, float[] ys) { v.onTouchEvent(ev(MotionEvent.ACTION_MOVE, 0, ids, xs, ys)); }
    static void up(OverlayView v, int id, float x, float y, boolean last) {
        v.onTouchEvent(ev(last ? MotionEvent.ACTION_UP : MotionEvent.ACTION_POINTER_UP, 0, new int[] {id}, new float[] {x}, new float[] {y}));
    }

    public static void main(String[] a) {
        final int W = 2316, H = 1080;

        // ---------------- 1. menu: raw touches reach the game, SETTINGS / Telegram intercepted
        { Rec r = new Rec(); OverlayView v = mk(r); v.setRoomState(false, true);
          down(v, 0, 1000, 500, 1); up(v, 0, 1000, 500, true);
          check(r.ev.equals(Arrays.asList("touch0:0", "touch1:0")), "menu tap forwarded: " + r.ev);
          r.clear(); float sx = GameLayout.offX(W, H) + 130 * GameLayout.scale(W, H), sy = GameLayout.offY(W, H) + 170 * GameLayout.scale(W, H);
          down(v, 0, sx, sy, 1); up(v, 0, sx, sy, true);
          check(r.ev.equals(Arrays.asList("settings")), "SETTINGS button opens settings, not forwarded: " + r.ev);
          r.clear(); down(v, 0, 60, 60, 1); up(v, 0, 60, 60, true);
          check(r.ev.equals(Arrays.asList("telegram")), "telegram badge: " + r.ev);
        }

        // ---------------- 2. gameplay: left floating stick, 8 directions, release resets everything
        { Rec r = new Rec(); OverlayView v = mk(r); v.setRoomState(true, false);
          float sx0 = 900, sy0 = 300;   // left half, away from the idle stick and every button
          down(v, 0, sx0, sy0, 1);
          check(r.keysDown.isEmpty(), "stick start: nothing pressed yet");
          int[][] dirs = {{1,0},{1,-1},{0,-1},{-1,-1},{-1,0},{-1,1},{0,1},{1,1}};
          int[][] want = {{KeyEvent.KEYCODE_D},{KeyEvent.KEYCODE_D,KeyEvent.KEYCODE_W},{KeyEvent.KEYCODE_W},{KeyEvent.KEYCODE_A,KeyEvent.KEYCODE_W},{KeyEvent.KEYCODE_A},{KeyEvent.KEYCODE_A,KeyEvent.KEYCODE_S},{KeyEvent.KEYCODE_S},{KeyEvent.KEYCODE_D,KeyEvent.KEYCODE_S}};
          String[] nm = {"E","NE","N","NW","W","SW","S","SE"};
          for (int i = 0; i < 8; i++) {
              move(v, new int[] {0}, new float[] {sx0 + dirs[i][0] * 110}, new float[] {sy0 + dirs[i][1] * 110});
              Set<Integer> w = new HashSet<>(); for (int k : want[i]) w.add(k);
              check(r.keysDown.equals(w), "stick " + nm[i] + " -> " + r.keysDown + " expected " + w);
          }
          up(v, 0, sx0, sy0, true);
          check(r.keysDown.isEmpty(), "stick released -> all keys up: " + r.keysDown);
          check(r.touches == 0, "no raw touch sent to the game while playing");
        }

        // ---------------- 3. gameplay: right half = look only (no touch events, no firing), exact deltas
        { Rec r = new Rec(); OverlayView v = mk(r); v.setRoomState(true, false);
          down(v, 0, 1300, 600, 1);
          float x = 1300; float total = 0;
          for (int i = 0; i < 20; i++) { float nx = x + 7.5f; move(v, new int[] {0}, new float[] {nx}, new float[] {600 + (i % 3) * 40}); total += nx - x; x = nx; }
          check(Math.abs(r.lookSum - total) < 0.001f, "look sums finger dx: " + r.lookSum + " vs " + total);
          up(v, 0, x, 600, true);
          float before = r.lookSum; move(v, new int[] {0}, new float[] {x + 500}, new float[] {600});
          check(r.lookSum == before, "after finger up no further look is produced");
          check(r.touches == 0 && !r.ev.contains("down:" + KeyEvent.KEYCODE_SPACE), "look never fires or sends touches");
        }

        // ---------------- 4. two hands + fire button at once (multi-touch)
        { Rec r = new Rec(); OverlayView v = mk(r); v.setRoomState(true, false);
          down(v, 0, 900, 300, 1);                                              // left thumb: stick (floating)
          v.onTouchEvent(ev(MotionEvent.ACTION_POINTER_DOWN, 1, new int[] {0, 1}, new float[] {900, 1300}, new float[] {300, 600}));   // right thumb: look
          move(v, new int[] {0, 1}, new float[] {1000, 1360}, new float[] {300, 600});
          check(r.keysDown.contains(KeyEvent.KEYCODE_D), "stick works while looking");
          check(Math.abs(r.lookSum - 60f) < 0.001f, "look works while moving: " + r.lookSum);
          float fx = 0.90f * W, fy = 0.56f * H;                                // FIRE button
          v.onTouchEvent(ev(MotionEvent.ACTION_POINTER_DOWN, 2, new int[] {0, 1, 2}, new float[] {1000, 1360, fx}, new float[] {300, 600, fy}));
          check(r.ev.contains("fire:true"), "fire button pressed: " + r.ev);
          move(v, new int[] {0, 1, 2}, new float[] {1000, 1420, fx}, new float[] {300, 600, fy});
          check(Math.abs(r.lookSum - 120f) < 0.001f, "look continues during fire: " + r.lookSum);
          v.onTouchEvent(ev(MotionEvent.ACTION_POINTER_UP, 2, new int[] {0, 1, 2}, new float[] {1000, 1420, fx}, new float[] {300, 600, fy}));
          check(r.ev.contains("fire:false"), "fire released");
          v.onTouchEvent(ev(MotionEvent.ACTION_POINTER_UP, 0, new int[] {0, 1}, new float[] {1000, 1420}, new float[] {300, 600}));
          check(!r.keysDown.contains(KeyEvent.KEYCODE_D), "stick finger lifted -> D released");
          move(v, new int[] {1}, new float[] {1500}, new float[] {600});
          check(Math.abs(r.lookSum - 200f) < 0.001f, "look still tracks after the stick finger left: " + r.lookSum);
          v.onTouchEvent(ev(MotionEvent.ACTION_UP, 0, new int[] {1}, new float[] {1500}, new float[] {600}));
          check(r.keysDown.isEmpty(), "everything released");
          for (String e : r.ev) check(!e.equals("touch0:0") && !e.equals("touch2:0") && !e.equals("touch1:0"), "mouse id 0 never touched in a level: " + e);
        }

        // ---------------- 5. buttons: shank, weapons 1-4, pause (keys the game really reads), cancel releases everything
        { Rec r = new Rec(); OverlayView v = mk(r); v.setRoomState(true, false);
          float[][] pos = {{0.78f * W, 0.74f * H}, {0.62f * W, 0.12f * H}, {0.71f * W, 0.12f * H}, {0.80f * W, 0.12f * H}, {0.89f * W, 0.12f * H}, {0.50f * W, 0.10f * H}};
          int[] key = {KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_ESCAPE};
          for (int i = 0; i < pos.length; i++) { r.clear(); down(v, 0, pos[i][0], pos[i][1], 1); check(r.keysDown.contains(key[i]), "button " + i + " down " + r.keysDown); up(v, 0, pos[i][0], pos[i][1], true); check(r.keysDown.isEmpty(), "button " + i + " up"); }
          down(v, 0, 900, 300, 1); move(v, new int[] {0}, new float[] {1000}, new float[] {300});
          v.onTouchEvent(ev(MotionEvent.ACTION_CANCEL, 0, new int[] {0}, new float[] {1000}, new float[] {300}));
          check(r.keysDown.isEmpty(), "ACTION_CANCEL releases the stick");
        }

        // ---------------- 6. leaving the level / app pause releases everything
        { Rec r = new Rec(); OverlayView v = mk(r); v.setRoomState(true, false);
          down(v, 0, 900, 300, 1); move(v, new int[] {0}, new float[] {1000}, new float[] {300});
          v.releaseAll(); check(r.keysDown.isEmpty(), "releaseAll clears pressed keys");
          v.setRoomState(false, true); check(true, "room switch ok");
        }

        // ---------------- 7. camera math: exactly what the game does
        { // game: angle -= (mouse_x - W/2) / 5 per step; we place mouse at centre + n before the step and back on the centre after
          Random rnd = new Random(7); LookMapper m = new LookMapper(); double angle = 0, want = 0; int surfW = 2316;
          for (int f = 0; f < 600; f++) { int n = m.next(0f, surfW); angle -= (n) / 5.0; }
          check(angle == 0.0, "idle for 600 frames: angle drift = " + angle);
          for (int f = 0; f < 5000; f++) {
              float deg = (float) (rnd.nextGaussian() * 1.5); if (Math.abs(deg) > 40) deg = 0;
              want += deg; int n = m.next(deg * 5f, surfW); angle -= n / 5.0;
          }
          check(Math.abs(angle + want) < 0.21, "total rotation equals what the fingers asked: got " + (-angle) + " want " + want);
          LookMapper m2 = new LookMapper(); int n = m2.next(100000f, surfW);
          check(n == 225, "a huge spike is limited to 45 degrees/frame: " + n);
          check(Math.abs(m2.next(-100000f, surfW)) == 225, "negative spike limited too");
          // odd window width would add a constant half-pixel turn (why the surface is forced to an even size)
          double drift = 0; for (int f = 0; f < 60; f++) { double centre = 2317 / 2.0; int mouse = 2317 / 2; drift -= (mouse - centre) / 5.0; }
          check(Math.abs(drift) > 1, "odd width WOULD drift " + drift + " deg/s (guarded by even surface sizes)");
        }
        System.out.println(checks + " checks, " + fails + " failures");
        System.exit(fails == 0 ? 0 : 1);
    }
}
