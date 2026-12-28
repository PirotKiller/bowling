package me.pirot.bowling.lane;

import java.util.List;

/**
 * Lane conditioning patterns. Length / volume / ratio come from published PBA and
 * USBC sheets (house shot, Shark ratio and U.S. Open #2 volume/ratio are estimates).
 * The per-board distribution mirrors tools/assetgen/lane.py so the oil machine
 * graphs match what the ball actually feels.
 */
public record OilPattern(String id, String name, double lengthFt, double volumeMl, double ratio) {
    public static final List<OilPattern> ALL = List.of(
            new OilPattern("house", "House Shot", 40, 22.0, 8.0),
            new OilPattern("cheetah", "PBA Cheetah 33", 33, 25.43, 1.48),
            new OilPattern("wolf", "PBA Wolf 33", 33, 21.73, 1.21),
            new OilPattern("bear", "PBA Bear 39", 39, 24.62, 2.10),
            new OilPattern("scorpion", "PBA Scorpion 42", 42, 28.90, 2.30),
            new OilPattern("shark", "PBA Shark 48", 48, 26.35, 2.50),
            new OilPattern("us_open_2025_1", "2025 U.S. Open #1", 44, 30.43, 2.09),
            new OilPattern("us_open_2025_2", "2025 U.S. Open #2", 37, 27.0, 1.30),
            new OilPattern("us_open_2025_3", "2025 U.S. Open #3", 52, 32.0, 1.22),
            new OilPattern("us_open_2025_4", "2025 U.S. Open #4", 41, 22.76, 1.57)
    );

    public static OilPattern get(int index) {
        return ALL.get(Math.floorMod(index, ALL.size()));
    }

    /** Oil units for each [board 0..38][foot 0..60]. ~1.0 = full oil, 0 = dry. */
    public float[][] units() {
        float[][] out = new float[LaneOil.BOARDS][LaneOil.ROWS];
        double max = 0;
        double[][] raw = new double[LaneOil.BOARDS][LaneOil.ROWS];
        for (int b = 0; b < LaneOil.BOARDS; b++) {
            double board = b + 1;
            double centre = Math.exp(-sq((board - 20) / (6.5 + 9 / Math.max(ratio, 1.0))));
            double lateral = 1 + (ratio - 1) * centre;
            double endShape = Math.pow(Math.exp(-sq((board - 20) / 12.0)), ratio < 2 ? 0.6 : 1.0);
            double end = lengthFt * (0.72 + 0.28 * endShape);
            for (int f = 0; f < LaneOil.ROWS; f++) {
                double d = f + 0.5;
                double taper = clamp((end - d) / (0.28 * end), 0, 1);
                double heads = 1.25 - 0.35 * clamp(d / lengthFt, 0, 1);
                raw[b][f] = lateral * taper * heads;
                max = Math.max(max, raw[b][f]);
            }
        }
        double scale = volumeMl / 25.0;
        for (int b = 0; b < LaneOil.BOARDS; b++) {
            for (int f = 0; f < LaneOil.ROWS; f++) {
                out[b][f] = (float) (raw[b][f] / max * scale);
            }
        }
        return out;
    }

    private static double sq(double v) {
        return v * v;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
