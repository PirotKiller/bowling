package me.pirot.bowling;

import me.pirot.bowling.lane.BallPhysics;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.LaneOil;
import me.pirot.bowling.lane.OilPattern;
import me.pirot.bowling.lane.PinPhysics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Headless check of the ball + pin physics (same stepping as the entity / pinsetter).
 * Run: gradlew physicsTest
 */
public final class PhysicsTest {
    static final double DT = 0.05 / 40;
    static LaneGeometry G = new LaneGeometry(new BlockPos(0, 64, 0), Direction.NORTH);

    record Shot(double latAt15ft, double latAt40ft, double latAtHead, double entryDeg, double mphAtPins, int pinsDown, int standing) {
    }

    static double board(double lat) {
        return (0.5 - lat) * 39 + 0.5;
    }

    static Shot throwBall(OilPattern pattern, double hook, double length, double startBoard, double aimDeg,
                          double mph, double revs, double axis, boolean pins) {
        LaneOil oil = new LaneOil();
        oil.applyAll(pattern.units());
        BallPhysics b = new BallPhysics();
        b.hook = hook;
        b.length = length;
        b.massKg = 15 * 0.4536;
        double lat = 0.5 - (startBoard - 0.5) / 39.0;
        b.pos.set(G.worldX(0, lat), G.laneY + BallPhysics.RADIUS, G.worldZ(0, lat));
        // aim: angle to the left (toward higher boards) in degrees
        double a = Math.toRadians(aimDeg);
        double dx = G.fx * Math.cos(a) - G.rx * Math.sin(a);
        double dz = G.fz * Math.cos(a) - G.rz * Math.sin(a);
        b.release(dx, dz, mph / 2.23694, revs, axis, 1);
        minBoard[0] = 99;
        PinPhysics sim = new PinPhysics(G);
        PinPhysics.Ball proxy = new PinPhysics.Ball();
        double l15 = Double.NaN, l40 = Double.NaN, lHead = Double.NaN, entry = 0, mphPins = 0;
        for (int i = 0; i < 20 * 40 * 12; i++) {
            double s0 = G.s(b.pos.x, b.pos.z);
            b.stepLane(DT, G, oil, Double.NaN);
            double s = G.s(b.pos.x, b.pos.z), l = G.lat(b.pos.x, b.pos.z);
            if (s > 0 && s < G.headS) minBoard[0] = Math.min(minBoard[0], board(l));
            if (s0 < 15 * 0.3048 / G.oilScale() && s >= 15 * 0.3048 / G.oilScale()) l15 = l;
            if (s0 < 40 * 0.3048 / G.oilScale() && s >= 40 * 0.3048 / G.oilScale()) l40 = l;
            if (s0 < G.headS - 0.3 && s >= G.headS - 0.3) {
                lHead = l;
                double vf = b.vel.x * G.fx + b.vel.z * G.fz, vl = b.vel.x * G.rx + b.vel.z * G.rz;
                entry = Math.toDegrees(Math.atan2(-vl, vf));
                mphPins = b.speed() * 2.23694;
            }
            if (pins && s > G.headS - 0.5 && b.mode <= BallPhysics.GUTTER) {
                proxy.pos.set(b.pos);
                proxy.vel.set(b.vel);
                proxy.invMass = 1 / b.massKg;
                sim.step(DT, proxy);
                b.vel.x = proxy.vel.x;
                b.vel.z = proxy.vel.z;
            } else if (pins && sim.anyAwake()) {
                sim.step(DT, null);
            }
            if (b.mode == BallPhysics.DONE && !sim.anyAwake() && i > 2000) {
                break;
            }
        }
        // let the pins settle
        for (int i = 0; i < 40 * 20 * 4 && sim.anyAwake(); i++) {
            sim.step(DT, null);
        }
        int mask = sim.standingMask();
        return new Shot(l15, l40, lHead, entry, mphPins, 10 - Integer.bitCount(mask), mask);
    }

    public static void main(String[] args) {
        // 1. standing pins must stay standing
        PinPhysics idle = new PinPhysics(G);
        for (PinPhysics.Pin p : idle.pins) {
            p.awake = true;
        }
        for (int i = 0; i < 40 * 20 * 5; i++) {
            idle.step(DT, null);
        }
        System.out.printf("Idle rack after 5 s: %d standing, awake=%s%n", Integer.bitCount(idle.standingMask()), idle.anyAwake());

        // 2. for each ball: aim from board 10 so it reaches the 1-3 pocket (board 17.5), then show the path
        System.out.println();
        System.out.println("ball         pattern     aim(deg)  b@15ft  breakpt  b@head  entry  mph@pins  pins");
        Object[][] balls = {{"Motiv Jackal", 9.0, 4.0, 340.0, 45.0}, {"Apex Jackal", 8.0, 6.0, 340.0, 45.0},
                {"Pitch Black", 4.5, 2.5, 340.0, 45.0}, {"House ball", 2.0, 8.5, 340.0, 45.0}, {"Storm Ice", 1.5, 9.0, 90.0, 10.0}};
        int strikes = 0, shots = 0;
        for (OilPattern pat : new OilPattern[]{OilPattern.get(0), OilPattern.get(5), OilPattern.get(2)}) {
            for (Object[] bl : balls) {
                double hook = (double) bl[1], len = (double) bl[2], revs = (double) bl[3], axis = (double) bl[4];
                double bestAim = 0, bestErr = 99;
                for (double aim = -5; aim <= 3; aim += 0.02) {
                    Shot s = throwBall(pat, hook, len, 10, aim, 17, revs, axis, false);
                    double err = Double.isNaN(s.latAtHead()) ? 99 : Math.abs(board(s.latAtHead()) - 17.5);
                    if (err < bestErr) {
                        bestErr = err;
                        bestAim = aim;
                    }
                }
                Shot s = throwBall(pat, hook, len, 10, bestAim, 17, revs, axis, true);
                shots++;
                if (s.pinsDown() == 10) strikes++;
                System.out.printf("%-12s %-10s %8.2f %7.1f %8.1f %7.1f %6.1f %8.1f %5d%n", bl[0], pat.id(), bestAim,
                        board(s.latAt15ft()), minBoard[0], board(s.latAtHead()), s.entryDeg(), s.mphAtPins(), s.pinsDown());
            }
        }
        System.out.printf("Pocket hits that struck: %d / %d%n", strikes, shots);

        // 3. sensitivity: Jackal on the house shot, small aim errors around the pocket line
        OilPattern house = OilPattern.get(0);
        double bestAim = 0, bestErr = 99;
        for (double aim = -5; aim <= 3; aim += 0.02) {
            Shot s = throwBall(house, 9, 4, 20, aim, 17, 340, 45, false);
            double err = Double.isNaN(s.latAtHead()) ? 99 : Math.abs(board(s.latAtHead()) - 17.5);
            if (err < bestErr) {
                bestErr = err;
                bestAim = aim;
            }
        }
        int total = 0, pinsTotal = 0;
        strikes = 0;
        System.out.printf("Jackal on house from board 20, pocket aim %.2f deg%n", bestAim);
        for (double jitter = -0.3; jitter <= 0.3001; jitter += 0.05) {
            Shot s = throwBall(house, 9, 4, 20, bestAim + jitter, 17, 340, 45, true);
            total++;
            pinsTotal += s.pinsDown();
            if (s.pinsDown() == 10) strikes++;
            StringBuilder leave = new StringBuilder();
            for (int i = 0; i < 10; i++) if ((s.standing() & (1 << i)) != 0) leave.append(i + 1).append(' ');
            System.out.printf("  aim %+5.2f  hits board %5.1f  entry %4.1f deg  -> %2d pins  leave: %s%n", jitter,
                    board(s.latAtHead()), s.entryDeg(), s.pinsDown(), leave.length() == 0 ? "STRIKE" : leave);
        }
        System.out.printf("Strikes %d / %d, average %.1f pins%n", strikes, total, pinsTotal / (double) total);

        // short "house" lane: 8.1 m from foul line to head pin (like a basement build)
        G = new LaneGeometry(new BlockPos(0, 64, 0), Direction.NORTH, 8.1);
        System.out.printf("%nShort lane %.1f ft (oil x%.2f, friction x%.2f)%n", G.lengthFeet(), G.oilScale(), G.frictionScale());
        System.out.println("ball         aim(deg)  breakpt  b@head  entry  pins");
        Object[][] shortBalls = {{"Motiv Jackal", 9.0, 4.0, 340.0, 45.0}, {"House ball", 2.0, 8.5, 340.0, 45.0},
                {"Storm Ice", 1.5, 9.0, 90.0, 10.0}};
        int shortStrikes = 0;
        for (Object[] bl : shortBalls) {
            double hk = (double) bl[1], ln = (double) bl[2], rv = (double) bl[3], ax = (double) bl[4];
            double aimBest = 0, errBest = 99;
            for (double aim = -8; aim <= 4; aim += 0.02) {
                Shot t = throwBall(house, hk, ln, 12, aim, 15, rv, ax, false);
                double err = Double.isNaN(t.latAtHead()) ? 99 : Math.abs(board(t.latAtHead()) - 17.5);
                if (err < errBest) {
                    errBest = err;
                    aimBest = aim;
                }
            }
            Shot t = throwBall(house, hk, ln, 12, aimBest, 15, rv, ax, true);
            if (t.pinsDown() == 10) shortStrikes++;
            System.out.printf("%-12s %8.2f %8.1f %7.1f %6.1f %5d%n", bl[0], aimBest, minBoard[0], board(t.latAtHead()), t.entryDeg(), t.pinsDown());
        }
        System.out.printf("Short-lane pocket strikes: %d / %d%n", shortStrikes, shortBalls.length);
        G = new LaneGeometry(new BlockPos(0, 64, 0), Direction.NORTH);

        Shot head = throwBall(house, 1.5, 9, 20, 0, 17, 90, 10, true);
        System.out.printf("Straight spare ball at the head pin: %d pins (board %.1f)%n", head.pinsDown(), board(head.latAtHead()));
    }

    static final double[] minBoard = {0};
}
