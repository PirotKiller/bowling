package me.pirot.bowling.lane;

import org.joml.Vector3d;

/**
 * Bowling-ball dynamics on a lane (pure maths, no Minecraft state, so it can be tested headless).
 * <p>
 * The ball's contact point slips with velocity {@code u = v + S}, where {@code S} is the surface
 * velocity of the contact point produced by the ball's rotation. Friction {@code -mu*m*g*u_hat}
 * slows the ball and, through its torque, changes the rotation; for a sphere with
 * {@code I = k*m*R^2} that gives {@code dS/dt = (1/k) dv/dt}, so the slip keeps its direction and
 * shrinks until the ball rolls. {@code mu} depends on the oil under the ball and the ball's
 * coverstock (hook) and how long it skids before reading the lane (length) - which is what
 * produces the skid / hook / roll phases of a real shot.
 */
public final class BallPhysics {
    public static final double RADIUS = 0.108;   // 8.5" ball
    public static final double G = 9.81;

    public static final int ROLL = 0, GUTTER = 1, AIR = 2, DONE = 3;

    public final Vector3d pos = new Vector3d();   // centre of the ball
    public final Vector3d vel = new Vector3d();
    public final Vector3d spin = new Vector3d();  // contact-point surface velocity from rotation (x,z)
    public int mode = ROLL;

    public double hook = 5, length = 5, massKg = 6.8;
    public double k = 0.36;                       // (RG/R)^2, RG ~ 2.55"
    public boolean onOil;

    public double muDry() {
        return 0.06 + 0.014 * hook;
    }

    public double muOil() {
        return 0.004 + 0.0011 * (10 - length) * (0.6 + hook / 25.0);
    }

    public double friction(double oilUnits) {
        // even a light film lubricates a lot; the backend only bites once it's nearly dry
        double f = 1 - Math.exp(-Math.max(0, oilUnits) / 0.06);
        double sharp = 0.6 + 0.22 * length;
        return muOil() + (muDry() - muOil()) * Math.pow(1 - f, sharp);
    }

    /**
     * Set up a release. {@code side} is +1 for a right-hander (hooks left), -1 for a left-hander.
     *
     * @param axisDeg axis rotation (0 = end-over-end, 90 = pure side roll)
     */
    public void release(double dirX, double dirZ, double speed, double revsRpm, double axisDeg, int side) {
        double len = Math.hypot(dirX, dirZ);
        dirX /= len;
        dirZ /= len;
        double rightX = -dirZ, rightZ = dirX;
        vel.set(dirX * speed, 0, dirZ * speed);
        double rw = RADIUS * revsRpm * 2 * Math.PI / 60.0;
        double a = Math.toRadians(axisDeg);
        spin.set(rw * (-Math.cos(a) * dirX + side * Math.sin(a) * rightX), 0,
                rw * (-Math.cos(a) * dirZ + side * Math.sin(a) * rightZ));
        mode = ROLL;
    }

    public double speed() {
        return Math.hypot(vel.x, vel.z);
    }

    public boolean isRolling() {
        return Math.hypot(vel.x + spin.x, vel.z + spin.z) < 0.02;
    }

    /** Friction step on a flat surface with the given oil units under the ball. */
    public void frictionStep(double dt, double oilUnits) {
        frictionStep(dt, oilUnits, 1.0);
    }

    public void frictionStep(double dt, double oilUnits, double frictionScale) {
        double ux = vel.x + spin.x, uz = vel.z + spin.z;
        double u = Math.hypot(ux, uz);
        double sp = speed();
        if (u > 1e-5) {
            double dv = friction(oilUnits) * frictionScale * G * dt;
            double shrink = dv * (1 + 1 / k);
            if (shrink >= u) {
                // slip reaches zero this step: the ball starts to roll
                double frac = u / (1 + 1 / k);
                vel.x -= frac * ux / u;
                vel.z -= frac * uz / u;
                spin.set(-vel.x, 0, -vel.z);
            } else {
                vel.x -= dv * ux / u;
                vel.z -= dv * uz / u;
                spin.x -= dv / k * ux / u;
                spin.z -= dv / k * uz / u;
            }
        } else if (sp > 1e-6) {
            // pure roll: small rolling resistance
            double nsp = Math.max(0, sp - 0.045 * dt);
            vel.x *= nsp / sp;
            vel.z *= nsp / sp;
            spin.set(-vel.x, 0, -vel.z);
        }
    }

    /**
     * Advance the ball on a lane.
     *
     * @param sweepS down-lane position of the pinsetter's sweep bar if it is lowered, else NaN
     * @return true if oil was disturbed
     */
    public boolean stepLane(double dt, LaneGeometry g, LaneOil oil, double sweepS) {
        double s = g.s(pos.x, pos.z), lat = g.lat(pos.x, pos.z);
        boolean oilChanged = false;
        switch (mode) {
            case ROLL -> {
                if (s > g.deckEndS) {
                    mode = AIR;
                    break;
                }
                if (Math.abs(lat) > LaneGeometry.HALF_WIDTH && s > -0.05) {
                    mode = GUTTER;
                    break;
                }
                double os = g.oilS(s);
                double oilU = (s >= 0 && s <= g.headS) ? oil.sample(os, lat) : 0;
                onOil = oilU > 0.05;
                frictionStep(dt, oilU, g.frictionScale());
                if (oilU > 0.002 && !isRolling()) {
                    oilChanged = oil.deplete(os, lat, 0.0007);
                } else if (oilU > 0.002) {
                    oilChanged = oil.deplete(os, lat, 0.0003);
                }
                pos.x += vel.x * dt;
                pos.z += vel.z * dt;
                pos.y = g.laneY + RADIUS;
            }
            case GUTTER -> {
                double vf = Math.max(0, vel.x * g.fx + vel.z * g.fz);
                vf = Math.max(0, vf - 0.12 * dt);
                vel.set(g.fx * vf, 0, g.fz * vf);
                spin.set(-vel.x, 0, -vel.z);
                double side = Math.signum(lat == 0 ? 1 : lat);
                double gl = side * (LaneGeometry.HALF_WIDTH + LaneGeometry.GUTTER_WIDTH * 0.5);
                double ns = s + vf * dt;
                pos.x = g.worldX(ns, gl);
                pos.z = g.worldZ(ns, gl);
                pos.y = g.laneY - LaneGeometry.GUTTER_DEPTH + RADIUS * 0.8;
                if (ns > g.deckEndS) {
                    mode = AIR;
                }
            }
            case AIR -> {
                vel.y -= G * dt;
                pos.fma(dt, vel);
                double floor = s > g.deckEndS ? g.laneY - 1.2
                        : Math.abs(lat) <= LaneGeometry.HALF_WIDTH ? g.laneY : g.laneY - LaneGeometry.GUTTER_DEPTH;
                if (pos.y - RADIUS <= floor) {
                    pos.y = floor + RADIUS;
                    if (s > g.deckEndS) {
                        mode = DONE;
                    } else {
                        vel.y = vel.y < -1.5 ? -vel.y * 0.15 : 0;
                        if (vel.y == 0) {
                            mode = Math.abs(lat) > LaneGeometry.HALF_WIDTH ? GUTTER : ROLL;
                        }
                    }
                }
                if (pos.y < g.laneY - 0.9) {
                    mode = DONE;
                }
            }
            default -> {
            }
        }
        s = g.s(pos.x, pos.z);
        lat = g.lat(pos.x, pos.z);
        // kickbacks along the pin deck
        if (s > g.headS - 0.4 && s < g.curtainS && Math.abs(lat) + RADIUS > LaneGeometry.KICKBACK) {
            double vl = vel.x * g.rx + vel.z * g.rz;
            if (vl * lat > 0) {
                vel.x -= g.rx * vl * 1.4;
                vel.z -= g.rz * vl * 1.4;
            }
        }
        // pit curtain
        if (s + RADIUS > g.curtainS && mode != DONE) {
            double vf = vel.x * g.fx + vel.z * g.fz;
            if (vf > 0) {
                vel.x -= g.fx * vf * 1.15;
                vel.z -= g.fz * vf * 1.15;
            }
            mode = AIR;
        }
        // lowered sweep bar
        if (!Double.isNaN(sweepS) && mode == ROLL && s + RADIUS > sweepS && s < sweepS + 0.15
                && Math.abs(lat) < LaneGeometry.KICKBACK) {
            double vf = vel.x * g.fx + vel.z * g.fz;
            if (vf > 0) {
                vel.x -= g.fx * vf * 1.3;
                vel.z -= g.fz * vf * 1.3;
                spin.set(-vel.x, 0, -vel.z);
            }
        }
        return oilChanged;
    }
}
