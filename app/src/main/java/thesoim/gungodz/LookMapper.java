package thesoim.gungodz;

/**
 * Turns the finger's movement into the mouse offset the game expects (see MainActivity.onDrawFrame).
 * The game rotates by (mouse_x - window_width/2) / 5 degrees per step, so a frame's offset is the desired rotation x 5.
 */
final class LookMapper {
    static final float MOUSE_PX_PER_DEGREE = 5f;
    static final float MAX_DEGREES_PER_FRAME = 45f;

    private float carry;

    void reset() { carry = 0f; }

    /** @param mousePx desired offset in mouse pixels for this frame  @return integer offset to add to the centre (0 when idle) */
    int next(float mousePx, int surfW) {
        float max = Math.min(surfW / 2f - 2f, MOUSE_PX_PER_DEGREE * MAX_DEGREES_PER_FRAME);
        if (mousePx > max) mousePx = max; else if (mousePx < -max) mousePx = -max;
        carry += mousePx;
        int n = Math.round(carry);
        carry -= n;
        return n;
    }
}
