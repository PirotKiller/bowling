package me.pirot.bowling.lane;

/** Oil on a lane: 39 boards x 61 one-foot rows (foul line to the head pin). */
public final class LaneOil {
    public static final int BOARDS = 39;
    public static final int ROWS = 61;
    private static final float MAX_UNITS = 2.0f;

    private final float[] oil = new float[BOARDS * ROWS];

    public float get(int board0, int row) {
        return oil[board0 * ROWS + row];
    }

    public void set(int board0, int row, float v) {
        oil[board0 * ROWS + row] = Math.max(0, Math.min(MAX_UNITS, v));
    }

    /** Oil under a point of the lane, bilinear across rows for a smooth transition. */
    public double sample(double s, double lat) {
        if (s < 0) {
            return 0;
        }
        double ft = s / LaneGeometry.FT - 0.5;
        int r0 = (int) Math.floor(ft);
        double t = ft - r0;
        int b = LaneGeometry.board(lat) - 1;
        double a = rowValue(b, r0), c = rowValue(b, r0 + 1);
        return a + (c - a) * t;
    }

    private double rowValue(int b, int row) {
        if (row < 0) {
            row = 0;
        }
        if (row >= ROWS) {
            return 0;
        }
        return get(b, row);
    }

    public void applyRow(float[][] pattern, int row) {
        for (int b = 0; b < BOARDS; b++) {
            set(b, row, pattern[b][row]);
        }
    }

    public void applyAll(float[][] pattern) {
        for (int r = 0; r < ROWS; r++) {
            applyRow(pattern, r);
        }
    }

    /**
     * The ball soaks up some oil where it rolls (breakdown) and drags some of it
     * further down the lane (carrydown).
     */
    public boolean deplete(double s, double lat, double fraction) {
        int row = (int) Math.floor(s / LaneGeometry.FT);
        if (row < 0 || row >= ROWS) {
            return false;
        }
        int b = LaneGeometry.board(lat) - 1;
        float v = get(b, row);
        if (v <= 0.0005f) {
            return false;
        }
        float taken = (float) (v * fraction);
        set(b, row, v - taken);
        int carry = row + 3;
        if (carry < ROWS) {
            set(b, carry, get(b, carry) + taken * 0.45f);
        }
        return true;
    }

    public boolean isEmpty() {
        for (float v : oil) {
            if (v > 0.001f) {
                return false;
            }
        }
        return true;
    }

    public byte[] toBytes() {
        byte[] out = new byte[oil.length];
        for (int i = 0; i < oil.length; i++) {
            out[i] = (byte) Math.round(oil[i] / MAX_UNITS * 255f);
        }
        return out;
    }

    public void fromBytes(byte[] in) {
        if (in.length != oil.length) {
            return;
        }
        for (int i = 0; i < oil.length; i++) {
            oil[i] = (in[i] & 0xFF) / 255f * MAX_UNITS;
        }
    }
}
