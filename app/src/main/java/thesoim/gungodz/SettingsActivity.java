package thesoim.gungodz;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.view.View;
import android.view.WindowManager;

/** Hosts SettingsView. Everything it changes is persisted immediately and picked up by MainActivity.onResume. */
public class SettingsActivity extends Activity implements SettingsView.Host {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setContentView(new SettingsView(this, this));
    }
    @Override protected void onResume() { super.onResume(); hideSystemUi(); }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) hideSystemUi(); }
    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }
    @Override public void close() { finish(); }
    @Override public void startEditLayout() { new ControlsConfig(this).setEditMode(true); finish(); }
    @Override public boolean sustainedSupported() {
        if (Build.VERSION.SDK_INT < 24) return false;
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isSustainedPerformanceModeSupported();
    }
}
