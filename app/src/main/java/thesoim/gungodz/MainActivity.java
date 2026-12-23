package thesoim.gungodz;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import com.yoyogames.runner.RunnerJNILib;

import java.util.HashSet;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.opengles.GL10;

/**
 * Hosts the original GameMaker runner (libyoyo.so) in a GLSurfaceView.
 * Lifecycle: Pause()/Resume() are forwarded to the runner on the GL thread; the EGL context is preserved
 * across onPause so the runner's GL objects survive a trip to the Android menu / recents.
 */
public class MainActivity extends Activity implements GLSurfaceView.Renderer, OverlayView.Sink, GameState.Listener, PauseMenu.Host {
    private static final String TAG = "GunGodz";

    private RoomWatcher roomWatcher;
    private PauseMenu menu;
    private volatile boolean frozen = false;   // pause menu open: the game is not stepped
    private boolean cancelReset, contextLost;  // GL thread only
    private GLSurfaceView gl;
    private OverlayView overlay;
    private ControlsConfig cfg;
    private GameSettings gset;
    private volatile boolean inMainMenu = false;
    private final HashSet<Integer> swallowed = new HashSet<Integer>();
    private volatile long capNs = 1000000000L / 60;
    private long lastFrameNs = 0, fpsT0 = 0;
    private int fpsFrames = 0;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private volatile boolean started = false;
    private volatile boolean glPaused = true;
    private int surfW, surfH;

    // gamepad state
    private boolean gw, ga, gs, gd;
    private volatile float stickRX, stickRY;
    private boolean padFire = false, padFireInGame = false;
    private volatile int fireSources = 0;     // bit 0 = touch button, bit 1 = gamepad (UI thread writes)
    private boolean fireOn = false;           // GL thread: left button of device 0 currently held
    private float aimX, aimY;                 // menu cursor driven by the right stick

    // touch/pad look (see onDrawFrame)
    private final RoomReader roomReader = new RoomReader();
    private final Object lookLock = new Object();
    private float lookAccumPx = 0f;           // mouse pixels queued by the UI thread
    private final LookMapper look = new LookMapper();   // GL thread only
    private int lastLookN = 0;
    private int lastRoom = -1;
    private volatile boolean playingNow = false;
    private float density = 1f;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        cfg = new ControlsConfig(this);
        gset = new GameSettings(this);
        density = getResources().getDisplayMetrics().density;
        RunnerJNILib.ms_context = getApplicationContext();

        gl = new GLSurfaceView(this);
        gl.setEGLContextFactory(new GlesContextFactory());
        gl.setEGLConfigChooser(new SafeConfigChooser());
        gl.setPreserveEGLContextOnPause(true);
        gl.setRenderer(this);
        gl.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        overlay = new OverlayView(this, this, cfg);

        FrameLayout root = new FrameLayout(this);
        root.addView(gl, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        menu = new PauseMenu(this, this);
        root.addView(menu, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        GameState.setListener(this);
        roomWatcher = new RoomWatcher();
        roomWatcher.start();
    }

    @Override public void onRoomChanged(final boolean playing, final boolean mainMenu) {
        inMainMenu = mainMenu;
        ui.post(new Runnable() { public void run() { overlay.setRoomState(playing, mainMenu); } });
    }

    // ------------------------------------------------------------ lifecycle
    @Override protected void onResume() {
        super.onResume();
        hideSystemUi();
        cfg.reload();
        overlay.reloadConfig();
        gl.onResume();
        gl.post(new Runnable() { public void run() { applyDisplaySettings(); } });
        glPaused = false;
        synchronized (lookLock) { lookAccumPx = 0f; }
        queue(new Runnable() { public void run() { if (started) { RunnerJNILib.Resume(); cancelReset = true; } } });
    }

    @Override protected void onPause() {
        overlay.releaseAll();
        releaseGamepad();
        glPaused = true;
        // Pause must reach libyoyo on the GL thread before the GL thread is parked.
        final Object lock = new Object();
        final boolean[] done = {false};
        gl.queueEvent(new Runnable() {
            public void run() {
                if (started) RunnerJNILib.Pause();
                synchronized (lock) { done[0] = true; lock.notifyAll(); }
            }
        });
        synchronized (lock) {
            long end = System.currentTimeMillis() + 800;
            while (!done[0] && System.currentTimeMillis() < end) {
                try { lock.wait(50); } catch (InterruptedException e) { break; }
            }
        }
        gl.onPause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        GameState.setListener(null);
        if (roomWatcher != null) roomWatcher.shutdown();
        roomReader.close();
        super.onDestroy();
        // libyoyo.so keeps process-global state; a clean cold start is the only safe way to relaunch.
        if (isFinishing()) android.os.Process.killProcess(android.os.Process.myPid());
    }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) hideSystemUi();
        else { overlay.releaseAll(); releaseGamepad(); }
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void queue(Runnable r) { gl.queueEvent(r); }

    /** Applies FPS limit, render resolution and sustained-performance mode from the saved settings. */
    private void applyDisplaySettings() {
        gset.reload();
        capNs = 1000000000L / (gset.fpsCap > 0 ? gset.fpsCap : 60);
        try {   // ask the system for a 60 Hz mode (the game's logic runs once per frame; 60 is its design speed)
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredRefreshRate = 60f;
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) { }
        int w = gl.getWidth(), h = gl.getHeight();
        // Always an even-sized surface: the game centres the camera on window_width/2, so an odd width would add a constant 0.5 px turn.
        if (w > 0 && h > 0)
            gl.getHolder().setFixedSize(Math.max(2, (w * gset.resolution / 100) & ~1), Math.max(2, (h * gset.resolution / 100) & ~1));
        if (Build.VERSION.SDK_INT >= 24) {
            try { getWindow().setSustainedPerformanceMode(gset.sustained); } catch (Throwable ignored) { }
        }
    }

    // ------------------------------------------------------------ GL renderer
    @Override public void onSurfaceCreated(GL10 g, EGLConfig c) {
        if (!started) {
            String saveDir = getFilesDir().getAbsolutePath() + "/";
            Log.i(TAG, "Startup apk=" + getPackageResourcePath() + " save=" + saveDir);
            RunnerJNILib.Startup(getPackageResourcePath(), saveDir, getPackageName(), 0);
            started = true;
        } else {
            Log.w(TAG, "EGL context was recreated; the runner rebuilds its GL resources.");
            contextLost = true;
        }
    }

    @Override public void onSurfaceChanged(GL10 g, int w, int h) {
        surfW = w; surfH = h;
        if (((w | h) & 1) != 0) {
            final int ew = Math.max(2, w & ~1), eh = Math.max(2, h & ~1);
            ui.post(new Runnable() { public void run() { gl.getHolder().setFixedSize(ew, eh); } });
        }
    }

    @Override public void onDrawFrame(GL10 g) {
        if (started && cancelReset) {   // only reset the graphics if the context really was lost
            cancelReset = false;
            if (!contextLost) roomReader.cancelGraphicsReset();
            contextLost = false;
        }
        if (!started || glPaused || frozen) return;
        long cap = capNs, now = System.nanoTime();
        if (cap > 0 && lastFrameNs != 0) {
            long wait = lastFrameNs + cap - 1500000L - now;   // 1.5 ms early so the swap lands on the right vsync
            if (wait > 0) {
                try { Thread.sleep(wait / 1000000L, (int) (wait % 1000000L)); } catch (InterruptedException ignored) { }
                now = System.nanoTime();
            }
        }
        float dt = lastFrameNs == 0 ? 0.0167f : Math.max(0.001f, Math.min(0.05f, (now - lastFrameNs) / 1e9f));
        lastFrameNs = now;

        // ---- camera input -------------------------------------------------------------------------------------------
        // The game turns the camera by (window_mouse_get_x() - window_get_width()/2) / 5 degrees every step and then calls
        // window_mouse_set() to re-centre the mouse. On Android window_mouse_set() is an empty function, so the mouse stayed
        // wherever the last touch was and the camera kept spinning. Here the mouse is placed at "centre + this frame's finger
        // movement" before the step (hover event: type 4 never presses a button) and put back on the centre afterwards.
        int room = roomReader.read();
        if (room >= 0) lastRoom = room;
        boolean gameplay = lastRoom >= GameState.FIRST_PLAYABLE_ROOM;
        playingNow = gameplay;
        int cxm = surfW / 2, cym = surfH / 2;
        if (gameplay) {
            float px;
            synchronized (lookLock) { px = lookAccumPx; lookAccumPx = 0f; }
            px += stickRX * 160f * gset.aimFactor() * dt * 5f;                  // gamepad right stick: up to 160 deg/s
            int n = look.next(px, surfW);
            lastLookN = n;
            RunnerJNILib.TouchEvent(4, 0, cxm + n, cym);
        } else {
            synchronized (lookLock) { lookAccumPx = 0f; }
            look.reset();
        }
        // shoot = left button of device 0 (mouse_check_button reads device 0); the position it carries is overwritten every frame
        boolean wantFire = gameplay && fireSources != 0;
        if (wantFire != fireOn) {
            fireOn = wantFire;
            RunnerJNILib.TouchEvent(fireOn ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP, 0, cxm, cym);
            if (gameplay) RunnerJNILib.TouchEvent(4, 0, cxm + (lastLookN), cym);
        }
        RunnerJNILib.Process(surfW, surfH, 0, 1, 0f, 0f, 0f, 0f);
        if (gameplay) RunnerJNILib.TouchEvent(4, 0, cxm, cym);
        fpsFrames++;
        if (fpsT0 == 0) fpsT0 = now;
        if (now - fpsT0 >= 1000000000L) {
            final int f = Math.round(fpsFrames * 1e9f / (now - fpsT0));
            fpsFrames = 0; fpsT0 = now;
            ui.post(new Runnable() { public void run() { overlay.setFps(f); } });
        }
    }

    // ------------------------------------------------------------ pause menu and save slots
    private void freeze(boolean f) {
        frozen = f;
        lastFrameNs = 0;
        gl.setRenderMode(f ? GLSurfaceView.RENDERMODE_WHEN_DIRTY : GLSurfaceView.RENDERMODE_CONTINUOUSLY);
    }
    @Override public void pauseGame() {
        if (menu.isOpen()) return;
        overlay.releaseAll(); releaseGamepad();
        synchronized (lookLock) { lookAccumPx = 0f; }
        menu.show(true);
        freeze(true);
    }
    @Override public void resumeGame() { freeze(false); }
    @Override public void mainMenu() {
        freeze(false);
        key(true, KeyEvent.KEYCODE_ESCAPE);
        ui.postDelayed(new Runnable() { public void run() { key(false, KeyEvent.KEYCODE_ESCAPE); } }, 100);
    }
    @Override public void exitGame() { finish(); }

    // ------------------------------------------------------------ Sink
    @Override public void touch(final int type, final int id, final float x, final float y) {
        final int vw = gl.getWidth(), vh = gl.getHeight();
        final float sx = (vw > 0 && surfW > 0) ? surfW / (float) vw : 1f, sy = (vh > 0 && surfH > 0) ? surfH / (float) vh : 1f;
        queue(new Runnable() { public void run() { if (started && !glPaused) RunnerJNILib.TouchEvent(type, id, x * sx, y * sy); } });
    }
    /** Finger movement of the look pointer (screen px). 0.28 deg per dp at 100 %; the game turns 1 deg per 5 mouse px. */
    @Override public void look(float dxScreenPx) {
        float deg = dxScreenPx / density * 0.35f * (gset.lookSens / 100f);
        synchronized (lookLock) { lookAccumPx += deg * 5f; }
    }
    /** Touches synthesised from a gamepad: the SETTINGS plate of the main menu opens the settings screen instead of the game. */
    private void padTouch(int type, int id, float x, float y) {
        if (type == MotionEvent.ACTION_DOWN && inMainMenu && GameLayout.inSettingsButton(x, y, gl.getWidth(), gl.getHeight())) {
            swallowed.add(id); openSettings(); return;
        }
        if (swallowed.contains(id)) { if (type == MotionEvent.ACTION_UP) swallowed.remove(id); return; }
        touch(type, id, x, y);
    }
    /**
     * libyoyo's Android key handler (IO_UpdateM) takes the virtual-key from the *unicode* argument for ordinary keys
     * (letters must be upper-case ASCII = GameMaker vk codes), maps BACK to vk_backspace, and needs keycode 109 for Enter.
     * Returns {androidKeyCode, unicode}.
     */
    static int[] keyMap(int code) {
        if (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) return new int[] {109, 10};
        if (code == KeyEvent.KEYCODE_ESCAPE) return new int[] {111, 27};
        if (code == KeyEvent.KEYCODE_SPACE) return new int[] {code, 32};
        if (code >= KeyEvent.KEYCODE_A && code <= KeyEvent.KEYCODE_Z) return new int[] {code, 'A' + (code - KeyEvent.KEYCODE_A)};
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) return new int[] {code, '0' + (code - KeyEvent.KEYCODE_0)};
        return new int[] {code, 0};
    }
    @Override public void key(final boolean down, final int code) {
        final int[] km = keyMap(code);
        queue(new Runnable() { public void run() {
            if (started && !glPaused) RunnerJNILib.KeyEvent(down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP, km[0], km[1], InputDevice.SOURCE_KEYBOARD);
        } });
    }
    @Override public void openSettings() { startActivity(new Intent(this, SettingsActivity.class)); }
    @Override public void openTelegram() { openTelegramLink(this); }

    public static void openTelegramLink(Activity a) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=thesoim")).setPackage("org.telegram.messenger"));
            return;
        } catch (ActivityNotFoundException ignored) {}
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=thesoim")));
            return;
        } catch (ActivityNotFoundException ignored) {}
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/thesoim"))); }
        catch (ActivityNotFoundException ignored) {}
    }

    // ------------------------------------------------------------ keyboard + gamepad
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE
            || code == KeyEvent.KEYCODE_POWER) return super.dispatchKeyEvent(e);
        if (e.getRepeatCount() > 0) return true;
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean padEvent = (e.getSource() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            || (e.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            || KeyEvent.isGamepadButton(code);
        boolean pauseKey = code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE || code == KeyEvent.KEYCODE_BUTTON_SELECT;
        if (menu.isOpen()) { if (pauseKey && !down) menu.back(); return true; }
        if (pauseKey && playingNow) { if (down) pauseGame(); return true; }
        if (code == KeyEvent.KEYCODE_BACK) { key(down, KeyEvent.KEYCODE_ESCAPE); return true; }
        if (padEvent) {
            overlay.setGamepadActive(true);
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_UP: padDir(0, down); return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: padDir(1, down); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: padDir(2, down); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: padDir(3, down); return true;
                case KeyEvent.KEYCODE_BUTTON_A:
                case KeyEvent.KEYCODE_BUTTON_R1:
                case KeyEvent.KEYCODE_BUTTON_R2: padFire(down); return true;
                case KeyEvent.KEYCODE_BUTTON_B:
                case KeyEvent.KEYCODE_BUTTON_L1:
                case KeyEvent.KEYCODE_BUTTON_L2: key(down, KeyEvent.KEYCODE_SPACE); return true;
                case KeyEvent.KEYCODE_BUTTON_X: key(down, KeyEvent.KEYCODE_Q); return true;
                case KeyEvent.KEYCODE_BUTTON_Y: key(down, KeyEvent.KEYCODE_E); return true;
                case KeyEvent.KEYCODE_BUTTON_START: key(down, KeyEvent.KEYCODE_ENTER); return true;
                case KeyEvent.KEYCODE_BUTTON_SELECT: key(down, KeyEvent.KEYCODE_ESCAPE); return true;
                default: return true;
            }
        }
        // hardware keyboard: same translation as the on-screen controls
        final int[] km = keyMap(code);
        int uni = km[1];
        if (uni == 0) { int u = Character.toUpperCase(e.getUnicodeChar()); if (u > 0 && u <= 255) uni = u; }
        final int action = e.getAction(), funi = uni, src = e.getSource() == -1 ? InputDevice.SOURCE_KEYBOARD : e.getSource();
        queue(new Runnable() { public void run() { if (started && !glPaused) RunnerJNILib.KeyEvent(action, km[0], funi, src); } });
        return true;
    }

    private void padDir(int which, boolean down) {
        // 0=W 1=A 2=S 3=D, combined later with the left stick
        if (which == 0) { if (gw != down) { gw = down; key(down, KeyEvent.KEYCODE_W); } }
        else if (which == 1) { if (ga != down) { ga = down; key(down, KeyEvent.KEYCODE_A); } }
        else if (which == 2) { if (gs != down) { gs = down; key(down, KeyEvent.KEYCODE_S); } }
        else { if (gd != down) { gd = down; key(down, KeyEvent.KEYCODE_D); } }
    }

    /**
     * In a level the pad's fire button is the same virtual left button as the touch fire button.
     * In menus it clicks at the pad cursor (mouse id 0).
     */
    private void padFire(boolean down) {
        if (padFire == down) return;
        padFire = down;
        if (down) {
            padFireInGame = playingNow;
            if (aimX <= 0) { aimX = gl.getWidth() / 2f; aimY = gl.getHeight() / 2f; }
        }
        if (padFireInGame) setFire(2, down);
        else padTouch(down ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP, 0, aimX, aimY);
    }

    private void setFire(int bit, boolean on) {
        fireSources = on ? (fireSources | bit) : (fireSources & ~bit);
    }
    @Override public void fire(boolean down) { setFire(1, down); }

    private static float axis(MotionEvent e, int a) {
        float v = e.getAxisValue(a);
        return Math.abs(v) < 0.25f ? 0f : v;
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (menu.isOpen()) return true;
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK && e.getAction() == MotionEvent.ACTION_MOVE) {
            float lx = axis(e, MotionEvent.AXIS_X) + axis(e, MotionEvent.AXIS_HAT_X);
            float ly = axis(e, MotionEvent.AXIS_Y) + axis(e, MotionEvent.AXIS_HAT_Y);
            float rx = axis(e, MotionEvent.AXIS_Z), ry = axis(e, MotionEvent.AXIS_RZ);
            if (rx == 0f && ry == 0f) { rx = axis(e, MotionEvent.AXIS_RX); ry = axis(e, MotionEvent.AXIS_RY); }
            float rt = e.getAxisValue(MotionEvent.AXIS_RTRIGGER) + e.getAxisValue(MotionEvent.AXIS_GAS);
            float lt = e.getAxisValue(MotionEvent.AXIS_LTRIGGER) + e.getAxisValue(MotionEvent.AXIS_BRAKE);
            if (lx != 0f || ly != 0f || rx != 0f || ry != 0f || rt > 0.5f || lt > 0.5f) overlay.setGamepadActive(true);
            padDir(0, ly < -0.4f); padDir(2, ly > 0.4f); padDir(1, lx < -0.4f); padDir(3, lx > 0.4f);
            padFire(rt > 0.5f);
            if (lt > 0.5f != (stickLT)) { stickLT = lt > 0.5f; key(stickLT, KeyEvent.KEYCODE_SPACE); }
            stickRX = rx; stickRY = ry;
            ui.removeCallbacks(aimTick);
            if (rx != 0f || ry != 0f) ui.post(aimTick); else endAim();
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    private boolean stickLT = false;

    /** Menus only: the right stick moves a hover cursor (type 4 = position without a button press). Levels use onDrawFrame. */
    private final Runnable aimTick = new Runnable() {
        public void run() {
            if (stickRX == 0f && stickRY == 0f) return;
            if (!playingNow) {
                if (aimX <= 0) { aimX = gl.getWidth() / 2f; aimY = gl.getHeight() / 2f; }
                float speed = Math.max(gl.getWidth(), gl.getHeight()) * 0.012f * gset.aimFactor();
                aimX = Math.max(0, Math.min(gl.getWidth() - 1, aimX + stickRX * speed));
                aimY = Math.max(0, Math.min(gl.getHeight() - 1, aimY + stickRY * speed));
                touch(4, 0, aimX, aimY);
            }
            ui.postDelayed(this, 16);
        }
    };
    private void endAim() { ui.removeCallbacks(aimTick); }

    private void releaseGamepad() {
        padDir(0, false); padDir(1, false); padDir(2, false); padDir(3, false);
        padFire(false); endAim();
        if (stickLT) { stickLT = false; key(false, KeyEvent.KEYCODE_SPACE); }
    }

    /** Tries RGBA8888+depth24+stencil8 first, then progressively lighter configs, so start-up never fails on EGL. */
    private static final class SafeConfigChooser implements GLSurfaceView.EGLConfigChooser {
        private static final int RENDERABLE_ES2 = 4; // EGL_OPENGL_ES2_BIT also matches ES3 contexts
        private static final int[][] WANTED = {
            {8, 8, 8, 8, 24, 8}, {8, 8, 8, 8, 16, 8}, {8, 8, 8, 0, 24, 8},
            {5, 6, 5, 0, 16, 8}, {5, 6, 5, 0, 16, 0}, {5, 6, 5, 0, 0, 0}};
        @Override public EGLConfig chooseConfig(EGL10 egl, EGLDisplay display) {
            for (int[] w : WANTED) {
                int[] attr = {EGL10.EGL_RED_SIZE, w[0], EGL10.EGL_GREEN_SIZE, w[1], EGL10.EGL_BLUE_SIZE, w[2],
                    EGL10.EGL_ALPHA_SIZE, w[3], EGL10.EGL_DEPTH_SIZE, w[4], EGL10.EGL_STENCIL_SIZE, w[5],
                    EGL10.EGL_RENDERABLE_TYPE, RENDERABLE_ES2, EGL10.EGL_NONE};
                int[] num = new int[1];
                if (egl.eglChooseConfig(display, attr, null, 0, num) && num[0] > 0) {
                    EGLConfig[] cfgs = new EGLConfig[num[0]];
                    if (egl.eglChooseConfig(display, attr, cfgs, num[0], num)) return cfgs[0];
                }
            }
            throw new IllegalStateException("No usable OpenGL ES 2.0 EGL config");
        }
    }

    /** ES 3.0 context when available (non-power-of-two repeat/mipmap textures are legal there), else ES 2.0. */
    private static final class GlesContextFactory implements GLSurfaceView.EGLContextFactory {
        private static final int EGL_CONTEXT_CLIENT_VERSION = 0x3098;
        @Override public javax.microedition.khronos.egl.EGLContext createContext(EGL10 egl, EGLDisplay display, EGLConfig config) {
            int[] es3 = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL10.EGL_NONE};
            javax.microedition.khronos.egl.EGLContext c = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, es3);
            if (c == null || c == EGL10.EGL_NO_CONTEXT || egl.eglGetError() != EGL10.EGL_SUCCESS) {
                int[] es2 = {EGL_CONTEXT_CLIENT_VERSION, 2, EGL10.EGL_NONE};
                c = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, es2);
            }
            return c;
        }
        @Override public void destroyContext(EGL10 egl, EGLDisplay display, javax.microedition.khronos.egl.EGLContext ctx) {
            egl.eglDestroyContext(display, ctx);
        }
    }
}
