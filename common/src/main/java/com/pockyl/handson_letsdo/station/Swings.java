package com.pockyl.handson_letsdo.station;

/**
 * Counts how often a hand turns back as it shakes something: every time it goes back by {@link #LEAST} pixels from the farthest point
 * it reached, whichever way it shakes, up and down or from side to side.
 */
public final class Swings {
    /** How far the hand comes back before that counts as a swing, pixels: a hand that trembles shakes nothing. */
    public static final float LEAST = 1.5F;

    private boolean started;
    private float farX;
    private float farZ;
    private float wayX;
    private float wayZ;

    /** The hand is taken away: the next report starts anew. */
    public void reset() {
        started = false;
        wayX = 0.0F;
        wayZ = 0.0F;
    }

    /** The hand is at {@code x, z} now. Returns whether it has just turned back. */
    public boolean report(float x, float z) {
        if (!started) {
            started = true;
            farX = x;
            farZ = z;
            return false;
        }
        float dx = x - farX;
        float dz = z - farZ;
        boolean still = wayX == 0.0F && wayZ == 0.0F;
        if (!still && dx * wayX + dz * wayZ >= 0.0F) {
            // Farther the same way.
            farX = x;
            farZ = z;
            return false;
        }
        float length = (float) Math.sqrt(dx * dx + dz * dz);
        if (length < LEAST) {
            return false;
        }
        wayX = dx / length;
        wayZ = dz / length;
        farX = x;
        farZ = z;
        return !still;
    }
}
