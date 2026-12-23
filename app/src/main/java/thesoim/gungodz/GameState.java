package thesoim.gungodz;

/**
 * Where the player currently is, derived from libyoyo's own "Current_Room" variable (see RoomWatcher).
 * Room indices follow game.droid's ROOM chunk: 0 romIntro, 1 menLevelSelect (main menu), 2 romCredits, 3 menRemap,
 * 4.. = playable levels.
 */
public final class GameState {
    public interface Listener { void onRoomChanged(boolean playing, boolean mainMenu); }

    public static final int ROOM_MAIN_MENU = 1;
    public static final int FIRST_PLAYABLE_ROOM = 4;

    private static volatile Listener listener;
    private GameState() {}

    public static void setListener(Listener l) { listener = l; }

    static void dispatch(int room) {
        Listener l = listener;
        if (l != null) l.onRoomChanged(room >= FIRST_PLAYABLE_ROOM, room == ROOM_MAIN_MENU);
    }
}
