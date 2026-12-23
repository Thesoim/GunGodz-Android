package thesoim.gungodz;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.RandomAccessFile;

/**
 * Reads libyoyo.so's exported global "Current_Room" from this process's memory (/proc/self/mem at the library base + the
 * symbol's address, taken from the ELF dynamic symbol table). One instance per thread (not thread-safe).
 */
final class RoomReader {
    private static final long CURRENT_ROOM_ARM64 = 0x645810L;
    private static final long CURRENT_ROOM_ARM32 = 0x57e4a8L;

    private static final String ID_ARM64 = "117e188891d6d82306fef3fec4e0eb3ae30fdbdf";
    private static final String ID_ARM32 = "3e58f37938f8d4c6a33b7dcc14749bb8112ede71";
    static volatile String status = "not tried";   // why the room cannot be read, shown on screen

    private static final long RESUME_FLAG_ARM64 = 0x85e330L;   // libyoyo's "g_AndroidResume"
    private static final long RESUME_FLAG_ARM32 = 0x792800L;

    private RandomAccessFile mem;
    private long addr;
    private boolean lib64;
    private final byte[] buf = new byte[4];

    /** @return the current room index, or -1 if it cannot be read (yet). */
    int read() {
        try {
            if (mem == null) {
                if (!locate() && !locateById()) { status = "libyoyo not found in maps"; return -1; }
                mem = new RandomAccessFile("/proc/self/mem", "r");
            }
            mem.seek(addr);
            mem.readFully(buf);
            int room = (buf[0] & 0xff) | (buf[1] & 0xff) << 8 | (buf[2] & 0xff) << 16 | (buf[3] & 0xff) << 24;
            status = "value " + room;
            return (room >= 0 && room < 4096) ? room : -1;
        } catch (Throwable t) {
            status = String.valueOf(t);
            close();
            return -1;
        }
    }

    /**
     * After Resume() the runner assumes the GL context was lost: on the next step it rebuilds its GL objects and resets the
     * 3D settings (depth test off), so walls vanish and enemies show through them. When the context was in fact kept,
     * clearing its flag before that step leaves the graphics exactly as they were.
     */
    void cancelGraphicsReset() {
        if (read() < 0) return;
        try {
            RandomAccessFile w = new RandomAccessFile("/proc/self/mem", "rw");
            try {
                w.seek(addr + (lib64 ? RESUME_FLAG_ARM64 - CURRENT_ROOM_ARM64 : RESUME_FLAG_ARM32 - CURRENT_ROOM_ARM32));
                w.write(new byte[4]);
            } finally { w.close(); }
        } catch (Throwable t) { android.util.Log.e("GunGodz", "resume flag: " + t); }
    }

    void close() {
        try { if (mem != null) mem.close(); } catch (Throwable ignored) { }
        mem = null;
    }

    private boolean locate() throws Exception {
        BufferedReader r = new BufferedReader(new FileReader("/proc/self/maps"));
        try {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.contains("libyoyo.so")) continue;
                String[] f = line.split("\\s+");
                if (Long.parseLong(f[2], 16) != 0) continue;
                String range = f[0];
                long start = Long.parseUnsignedLong(range.substring(0, range.indexOf('-')), 16);
                lib64 = range.indexOf('-') > 8;
                addr = start + (lib64 ? CURRENT_ROOM_ARM64 : CURRENT_ROOM_ARM32);
                return true;
            }
        } finally { r.close(); }
        return false;
    }

    /** The library may be mapped under the .apk's name. Its GNU build-id survives the stripping done by the build. */
    private boolean locateById() throws Exception {
        BufferedReader r = new BufferedReader(new FileReader("/proc/self/maps"));
        RandomAccessFile m = new RandomAccessFile("/proc/self/mem", "r");
        try {
            String line;
            byte[] head = new byte[4096];
            while ((line = r.readLine()) != null) {
                if (!line.contains(".apk") && !line.contains(".so")) continue;
                String[] f = line.split("\\s+");
                if (f[1].charAt(0) != 'r') continue;
                long start = Long.parseUnsignedLong(f[0].substring(0, f[0].indexOf('-')), 16);
                try { m.seek(start); m.readFully(head); } catch (Exception unreadable) { continue; }
                if (head[0] != 0x7f || head[1] != 'E') continue;
                String text = new String(head, "ISO-8859-1");
                if (text.contains(bytes(ID_ARM64))) { lib64 = true; addr = start + CURRENT_ROOM_ARM64; return true; }
                if (text.contains(bytes(ID_ARM32))) { lib64 = false; addr = start + CURRENT_ROOM_ARM32; return true; }
            }
        } finally { r.close(); m.close(); }
        return false;
    }
    private static String bytes(String hex) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < hex.length(); i += 2) b.append((char) Integer.parseInt(hex.substring(i, i + 2), 16));
        return b.toString();
    }
}
