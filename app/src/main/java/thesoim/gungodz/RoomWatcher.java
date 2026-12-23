package thesoim.gungodz;

import android.util.Log;

/** Polls the current room and tells GameState when it changes (drives which overlay is shown). */
final class RoomWatcher extends Thread {
    private static final String TAG = "GunGodz";
    private volatile boolean running = true;
    private int last = Integer.MIN_VALUE;
    private final RoomReader reader = new RoomReader();

    RoomWatcher() { super("GunGodz-RoomWatcher"); setDaemon(true); }
    void shutdown() { running = false; interrupt(); }

    @Override public void run() {
        while (running) {
            int room = reader.read();
            if (room >= 0 && room != last) {
                last = room;
                Log.i(TAG, "room index = " + room);
                GameState.dispatch(room);
            }
            try { Thread.sleep(room < 0 ? 300 : 40); } catch (InterruptedException e) { break; }
        }
        reader.close();
    }
}
