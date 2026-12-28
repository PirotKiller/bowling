package me.pirot.bowling.lane;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Ten-pin scoring for everyone bowling on one lane. A foul is stored as -1 (scores 0, shows "F").
 */
public final class BowlingGame {
    public static final int MAX_BOWLERS = 6;

    public static final class Bowler {
        public UUID id;
        public String name;
        public final List<Integer> rolls = new ArrayList<>();
        public int lastGame = -1;

        Bowler(UUID id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    public final List<Bowler> bowlers = new ArrayList<>();
    public UUID current;

    public Bowler bowler(UUID id, String name) {
        for (Bowler b : bowlers) {
            if (b.id.equals(id)) {
                b.name = name;
                return b;
            }
        }
        if (bowlers.size() >= MAX_BOWLERS) {
            bowlers.remove(0);
        }
        Bowler b = new Bowler(id, name);
        bowlers.add(b);
        return b;
    }

    public Bowler find(UUID id) {
        for (Bowler b : bowlers) {
            if (b.id.equals(id)) {
                return b;
            }
        }
        return null;
    }

    public void clear() {
        bowlers.clear();
        current = null;
    }

    // ------------------------------------------------------------- scoring

    private static int pins(List<Integer> rolls, int i) {
        return i < rolls.size() ? Math.max(0, rolls.get(i)) : 0;
    }

    /** Index into rolls where the 10th frame starts, or -1 if it has not been reached. */
    private static int tenthStart(List<Integer> rolls) {
        int i = 0;
        for (int frame = 0; frame < 9; frame++) {
            if (i >= rolls.size()) {
                return -1;
            }
            if (pins(rolls, i) == 10) {
                i += 1;
            } else {
                if (i + 1 >= rolls.size()) {
                    return -1;
                }
                i += 2;
            }
        }
        return i <= rolls.size() ? i : -1;
    }

    public static boolean isComplete(List<Integer> rolls) {
        int t = tenthStart(rolls);
        if (t < 0) {
            return false;
        }
        int k = rolls.size() - t;
        if (k >= 3) {
            return true;
        }
        if (k == 2) {
            int a = pins(rolls, t), b = pins(rolls, t + 1);
            return a < 10 && a + b < 10;
        }
        return false;
    }

    /** After the given rolls, does the next ball get a full rack of ten (true) or a respot (false)? */
    public static boolean nextBallFreshRack(List<Integer> rolls) {
        int i = 0;
        for (int frame = 0; frame < 9; frame++) {
            if (i >= rolls.size()) {
                return true;
            }
            if (pins(rolls, i) == 10) {
                i++;
                continue;
            }
            if (i + 1 >= rolls.size()) {
                return false;
            }
            i += 2;
        }
        int k = rolls.size() - i;
        if (k <= 0) {
            return true;
        }
        int a = pins(rolls, i);
        if (k == 1) {
            return a == 10;
        }
        int b = pins(rolls, i + 1);
        if (k == 2) {
            if (a == 10) {
                return b == 10;
            }
            return true; // spare -> fresh rack for the bonus ball, open -> game over
        }
        return true;
    }

    /** Pins standing at the start of the next ball, given what fell on the last one. */
    public static int currentFrame(List<Integer> rolls) {
        int i = 0;
        for (int frame = 0; frame < 9; frame++) {
            if (i >= rolls.size()) {
                return frame;
            }
            if (pins(rolls, i) == 10) {
                i++;
            } else {
                if (i + 1 >= rolls.size()) {
                    return frame;
                }
                i += 2;
            }
        }
        return 9;
    }

    /** Running totals per frame; -1 where the score is not known yet. */
    public static int[] frameTotals(List<Integer> rolls) {
        int[] out = new int[10];
        java.util.Arrays.fill(out, -1);
        int i = 0, total = 0;
        for (int frame = 0; frame < 10; frame++) {
            if (i >= rolls.size()) {
                break;
            }
            int a = pins(rolls, i);
            if (frame == 9) {
                int k = rolls.size() - i;
                boolean done = isComplete(rolls);
                if (!done) {
                    break;
                }
                for (int j = 0; j < Math.min(3, k); j++) {
                    total += pins(rolls, i + j);
                }
                out[frame] = total;
                break;
            }
            if (a == 10) {
                if (i + 2 >= rolls.size()) {
                    break;
                }
                total += 10 + pins(rolls, i + 1) + pins(rolls, i + 2);
                i += 1;
            } else {
                if (i + 1 >= rolls.size()) {
                    break;
                }
                int b = pins(rolls, i + 1);
                if (a + b == 10) {
                    if (i + 2 >= rolls.size()) {
                        break;
                    }
                    total += 10 + pins(rolls, i + 2);
                } else {
                    total += a + b;
                }
                i += 2;
            }
            out[frame] = total;
        }
        return out;
    }

    /** Scoresheet marks per frame (2 boxes, 3 in the 10th). Empty string = not bowled. */
    public static String[][] frameMarks(List<Integer> rolls) {
        String[][] out = new String[10][];
        for (int f = 0; f < 10; f++) {
            out[f] = f < 9 ? new String[]{"", ""} : new String[]{"", "", ""};
        }
        int i = 0;
        for (int frame = 0; frame < 9; frame++) {
            if (i >= rolls.size()) {
                return out;
            }
            int a = rolls.get(i);
            if (a == 10) {
                out[frame][1] = "X";
                i++;
                continue;
            }
            out[frame][0] = mark(a);
            if (i + 1 >= rolls.size()) {
                return out;
            }
            int b = rolls.get(i + 1);
            out[frame][1] = Math.max(0, a) + Math.max(0, b) == 10 && b >= 0 ? "/" : mark(b);
            i += 2;
        }
        int k = rolls.size() - i;
        if (k >= 1) {
            int a = rolls.get(i);
            out[9][0] = a == 10 ? "X" : mark(a);
            if (k >= 2) {
                int b = rolls.get(i + 1);
                if (a == 10) {
                    out[9][1] = b == 10 ? "X" : mark(b);
                } else {
                    out[9][1] = Math.max(0, a) + Math.max(0, b) == 10 && b >= 0 ? "/" : mark(b);
                }
                if (k >= 3) {
                    int c = rolls.get(i + 2);
                    boolean fresh = (a == 10 && b == 10) || (a < 10 && Math.max(0, a) + Math.max(0, b) == 10);
                    if (fresh) {
                        out[9][2] = c == 10 ? "X" : mark(c);
                    } else {
                        out[9][2] = Math.max(0, b) + Math.max(0, c) == 10 && c >= 0 ? "/" : mark(c);
                    }
                }
            }
        }
        return out;
    }

    private static String mark(int v) {
        if (v < 0) {
            return "F";
        }
        return v == 0 ? "-" : Integer.toString(v);
    }

    public static int total(List<Integer> rolls) {
        int[] t = frameTotals(rolls);
        int best = 0;
        for (int v : t) {
            if (v >= 0) {
                best = v;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ NBT

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Bowler b : bowlers) {
            CompoundTag bt = new CompoundTag();
            bt.putUUID("id", b.id);
            bt.putString("name", b.name);
            bt.putIntArray("rolls", b.rolls.stream().mapToInt(Integer::intValue).toArray());
            bt.putInt("last", b.lastGame);
            list.add(bt);
        }
        tag.put("bowlers", list);
        if (current != null) {
            tag.putUUID("current", current);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        bowlers.clear();
        for (Tag t : tag.getList("bowlers", Tag.TAG_COMPOUND)) {
            CompoundTag bt = (CompoundTag) t;
            Bowler b = new Bowler(bt.getUUID("id"), bt.getString("name"));
            for (int v : bt.getIntArray("rolls")) {
                b.rolls.add(v);
            }
            b.lastGame = bt.getInt("last");
            bowlers.add(b);
        }
        current = tag.hasUUID("current") ? tag.getUUID("current") : null;
    }
}
