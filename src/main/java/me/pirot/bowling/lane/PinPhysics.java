package me.pirot.bowling.lane;

import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Rigid-body simulation of the ten pins on one pin deck (server side).
 * <p>
 * Each pin is a USBC-spec rigid body (1.53 kg, centre of mass 5.7" above the base)
 * whose surface is approximated by six spheres along its axis plus eight points
 * around its flat base. Contacts (floor, gutters, kickbacks, pit curtain, other
 * pins and the ball) are solved with sequential impulses, friction and restitution
 * at ~800 Hz, so pins tip, wobble, slide, bounce off the kickbacks and take out
 * their neighbours like real ones.
 */
public final class PinPhysics {
    public static final int PINS = 10;
    public static final int DECK = 0, TABLE = 1, GONE = 2;

    public static final double MASS = 1.53;
    private static final double INV_MASS = 1.0 / MASS;
    public static final double COM_HEIGHT = 0.145;
    /** Model centre (mid-height of the 15" pin) relative to the centre of mass, along the pin axis. */
    public static final double MODEL_CENTRE_OFFSET = 0.1905 - COM_HEIGHT;
    private static final double[] INV_I = {1 / 0.0165, 1 / 0.0016, 1 / 0.0165};
    private static final double[][] SPHERES = {
            {-0.085, 0.048}, {-0.031, 0.0605}, {0.033, 0.050}, {0.096, 0.026}, {0.147, 0.026}, {0.193, 0.032}
    };
    private static final double BASE_R = 0.0258;
    private static final int BASE_POINTS = 8;
    private static final double BOUND = 0.24;  // bounding sphere radius around the COM

    private static final double G = 9.81;
    private static final int ITERATIONS = 8;
    private static final double SLOP = 0.0015;

    public static final class Pin {
        public final Vector3d pos = new Vector3d();
        public final Quaterniond rot = new Quaterniond();
        public final Vector3d vel = new Vector3d();
        public final Vector3d angVel = new Vector3d();
        public int state = DECK;
        public boolean awake;
        int still;
        boolean onFloor;
        final Vector3d[] sph = new Vector3d[SPHERES.length];
        final Vector3d[] base = new Vector3d[BASE_POINTS];

        Pin() {
            for (int i = 0; i < sph.length; i++) {
                sph[i] = new Vector3d();
            }
            for (int i = 0; i < base.length; i++) {
                base[i] = new Vector3d();
            }
        }

        void updateShape() {
            for (int i = 0; i < SPHERES.length; i++) {
                rot.transform(0, SPHERES[i][0], 0, sph[i]).add(pos);
            }
            for (int i = 0; i < BASE_POINTS; i++) {
                double a = Math.PI * 2 * i / BASE_POINTS;
                rot.transform(Math.cos(a) * BASE_R, -COM_HEIGHT, Math.sin(a) * BASE_R, base[i]).add(pos);
            }
        }

        /** Angle of the pin axis from vertical, radians. */
        public double tilt() {
            Vector3d up = rot.transform(new Vector3d(0, 1, 0));
            return Math.acos(Math.max(-1, Math.min(1, up.y)));
        }

        /** out = I_world^-1 * v (out must not alias v). */
        void applyInvInertia(Vector3d v, Vector3d out) {
            rot.transformInverse(v, out);
            out.set(out.x * INV_I[0], out.y * INV_I[1], out.z * INV_I[2]);
            rot.transform(out);
        }
    }

    /** The ball as seen by the pin solver: a heavy sphere constrained to roll on the lane. */
    public static final class Ball {
        public final Vector3d pos = new Vector3d();
        public final Vector3d vel = new Vector3d();
        public double radius = 0.108;
        public double invMass = 1 / 6.8;
        public double maxImpulse;
    }

    private static final class Contact {
        int a, b;  // pin indices; b: -1 static world, -2 ball
        final Vector3d n = new Vector3d(), rA = new Vector3d(), rB = new Vector3d();
        double depth, mu, e, jn, massN, target;
    }

    public final Pin[] pins = new Pin[PINS];
    private final LaneGeometry geo;
    private final List<Contact> contacts = new ArrayList<>();
    private final List<Contact> pool = new ArrayList<>();
    /** Strongest impacts this tick, for sounds. */
    public double ballPinImpulse, pinPinImpulse, pinWallImpulse;

    public PinPhysics(LaneGeometry geo) {
        this.geo = geo;
        for (int i = 0; i < PINS; i++) {
            pins[i] = new Pin();
        }
        rackAll();
    }

    // ---------------------------------------------------------------- setup

    public void placeOnSpot(int i) {
        Pin p = pins[i];
        double s = geo.spotS(i), lat = LaneGeometry.spotLat(i);
        p.pos.set(geo.worldX(s, lat), geo.laneY + COM_HEIGHT, geo.worldZ(s, lat));
        p.rot.identity();
        p.vel.zero();
        p.angVel.zero();
        p.state = DECK;
        p.awake = false;
        p.still = 0;
    }

    public void rackAll() {
        for (int i = 0; i < PINS; i++) {
            placeOnSpot(i);
        }
    }

    /** Pins still standing on the deck (bit i = pin i+1). */
    public int standingMask() {
        int mask = 0;
        for (int i = 0; i < PINS; i++) {
            Pin p = pins[i];
            if (p.state != DECK) {
                continue;
            }
            double s = geo.s(p.pos.x, p.pos.z), lat = geo.lat(p.pos.x, p.pos.z);
            boolean onDeck = s > geo.headS - 0.6 && s < geo.deckEndS && Math.abs(lat) < LaneGeometry.HALF_WIDTH;
            if (onDeck && p.tilt() < Math.toRadians(14) && p.pos.y > geo.laneY + COM_HEIGHT - 0.03) {
                mask |= 1 << i;
            }
        }
        return mask;
    }

    public boolean anyAwake() {
        for (Pin p : pins) {
            if (p.state == DECK && p.awake) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- world

    private double floorY(double x, double z) {
        double s = geo.s(x, z);
        if (s > geo.deckEndS) {
            return geo.laneY - 1.2;               // the pit
        }
        double lat = Math.abs(geo.lat(x, z));
        if (lat <= LaneGeometry.HALF_WIDTH) {
            return geo.laneY;
        }
        if (lat <= LaneGeometry.KICKBACK) {
            return geo.laneY - LaneGeometry.GUTTER_DEPTH;
        }
        return geo.laneY;
    }

    private Contact contact() {
        Contact c = pool.isEmpty() ? new Contact() : pool.remove(pool.size() - 1);
        c.jn = 0;
        contacts.add(c);
        return c;
    }

    // ----------------------------------------------------------------- step

    public void step(double dt, Ball ball) {
        bindBall(ball);
        for (Contact c : contacts) {
            pool.add(c);
        }
        contacts.clear();

        for (Pin p : pins) {
            if (p.state != DECK) {
                continue;
            }
            if (p.awake) {
                p.vel.y -= G * dt;
            }
            p.updateShape();
            p.onFloor = false;
        }

        // pin vs world
        for (int i = 0; i < PINS; i++) {
            Pin p = pins[i];
            if (p.state != DECK || !p.awake) {
                continue;
            }
            for (int k = 0; k < SPHERES.length; k++) {
                Vector3d c = p.sph[k];
                double r = SPHERES[k][1];
                double fy = floorY(c.x, c.z);
                if (c.y - r < fy) {
                    addWorld(i, p, c.x, c.y - r, c.z, 0, 1, 0, fy - (c.y - r), 0.28, 0.2);
                    p.onFloor = true;
                }
                walls(i, p, c, r);
            }
            for (Vector3d b : p.base) {
                double fy = floorY(b.x, b.z);
                if (b.y < fy) {
                    addWorld(i, p, b.x, b.y, b.z, 0, 1, 0, fy - b.y, 0.3, 0.15);
                    p.onFloor = true;
                }
            }
        }

        // pin vs pin
        for (int i = 0; i < PINS; i++) {
            Pin a = pins[i];
            if (a.state != DECK) {
                continue;
            }
            for (int j = i + 1; j < PINS; j++) {
                Pin b = pins[j];
                if (b.state != DECK || (!a.awake && !b.awake)) {
                    continue;
                }
                if (a.pos.distanceSquared(b.pos) > (2 * BOUND) * (2 * BOUND)) {
                    continue;
                }
                for (int ka = 0; ka < SPHERES.length; ka++) {
                    for (int kb = 0; kb < SPHERES.length; kb++) {
                        Vector3d ca = a.sph[ka], cb = b.sph[kb];
                        double rs = SPHERES[ka][1] + SPHERES[kb][1];
                        double d2 = ca.distanceSquared(cb);
                        if (d2 >= rs * rs || d2 < 1e-12) {
                            continue;
                        }
                        double d = Math.sqrt(d2);
                        Contact c = contact();
                        c.a = i;
                        c.b = j;
                        c.n.set(ca).sub(cb).div(d);
                        double px = cb.x + c.n.x * SPHERES[kb][1];
                        double py = cb.y + c.n.y * SPHERES[kb][1];
                        double pz = cb.z + c.n.z * SPHERES[kb][1];
                        c.rA.set(px - a.pos.x, py - a.pos.y, pz - a.pos.z);
                        c.rB.set(px - b.pos.x, py - b.pos.y, pz - b.pos.z);
                        c.depth = rs - d;
                        c.mu = 0.25;
                        c.e = 0.55;
                        wake(a);
                        wake(b);
                    }
                }
            }
        }

        // ball vs pins
        if (ball != null) {
            for (int i = 0; i < PINS; i++) {
                Pin p = pins[i];
                if (p.state != DECK || p.pos.distanceSquared(ball.pos) > (ball.radius + BOUND) * (ball.radius + BOUND)) {
                    continue;
                }
                for (int k = 0; k < SPHERES.length; k++) {
                    Vector3d c0 = p.sph[k];
                    double rs = SPHERES[k][1] + ball.radius;
                    double d2 = c0.distanceSquared(ball.pos);
                    if (d2 >= rs * rs || d2 < 1e-12) {
                        continue;
                    }
                    double d = Math.sqrt(d2);
                    Contact c = contact();
                    c.a = i;
                    c.b = -2;
                    c.n.set(c0).sub(ball.pos).div(d);
                    double px = ball.pos.x + c.n.x * ball.radius;
                    double py = ball.pos.y + c.n.y * ball.radius;
                    double pz = ball.pos.z + c.n.z * ball.radius;
                    c.rA.set(px - p.pos.x, py - p.pos.y, pz - p.pos.z);
                    c.rB.set(px - ball.pos.x, py - ball.pos.y, pz - ball.pos.z);
                    c.depth = rs - d;
                    c.mu = 0.12;
                    c.e = 0.62;
                    wake(p);
                }
            }
        }

        // prepare
        Vector3d tmp = new Vector3d(), tmp2 = new Vector3d();
        for (Contact c : contacts) {
            c.massN = 1.0 / effMass(c, c.n, tmp, tmp2);
            double vn = relVel(c, tmp).dot(c.n);
            double bounce = vn < -0.35 ? -c.e * vn : 0;
            double push = Math.min(1.0, Math.max(0, c.depth - SLOP) * 0.25 / dt);
            c.target = Math.max(bounce, push);
        }

        // solve
        Vector3d imp = new Vector3d(), t = new Vector3d();
        for (int it = 0; it < ITERATIONS; it++) {
            for (Contact c : contacts) {
                Vector3d vr = relVel(c, tmp);
                double vn = vr.dot(c.n);
                double dj = c.massN * (c.target - vn);
                double jNew = Math.max(0, c.jn + dj);
                dj = jNew - c.jn;
                c.jn = jNew;
                apply(c, imp.set(c.n).mul(dj), ball);

                vr = relVel(c, tmp);
                t.set(vr).fma(-vr.dot(c.n), c.n);
                double vt = t.length();
                if (vt > 1e-7) {
                    t.div(vt);
                    double mt = 1.0 / effMass(c, t, tmp, tmp2);
                    double jt = Math.max(-c.mu * c.jn, -mt * vt);
                    apply(c, imp.set(t).mul(jt), ball);
                }
            }
        }

        for (Contact c : contacts) {
            if (c.b == -2) {
                ballPinImpulse = Math.max(ballPinImpulse, c.jn);
                if (ball != null) {
                    ball.maxImpulse = Math.max(ball.maxImpulse, c.jn);
                }
            } else if (c.b >= 0) {
                pinPinImpulse = Math.max(pinPinImpulse, c.jn);
            } else {
                pinWallImpulse = Math.max(pinWallImpulse, c.jn);
            }
        }

        // integrate
        Quaterniond dq = new Quaterniond();
        for (Pin p : pins) {
            if (p.state != DECK || !p.awake) {
                continue;
            }
            if (p.onFloor) {
                // rolling resistance / deck friction losses
                p.angVel.mul(1 - 1.5 * dt);
                p.vel.x *= 1 - 0.4 * dt;
                p.vel.z *= 1 - 0.4 * dt;
            }
            p.pos.fma(dt, p.vel);
            double w = p.angVel.length();
            if (w > 1e-9) {
                dq.fromAxisAngleRad(p.angVel.x / w, p.angVel.y / w, p.angVel.z / w, w * dt);
                p.rot.premul(dq).normalize();
            }
            updateSleep(p);
            double s = geo.s(p.pos.x, p.pos.z);
            if (p.pos.y < geo.laneY - 0.6 || s > geo.curtainS + 0.4 || Math.abs(geo.lat(p.pos.x, p.pos.z)) > 2.5) {
                p.state = GONE;
                p.awake = false;
            }
        }
    }

    private void walls(int i, Pin p, Vector3d c, double r) {
        double s = geo.s(c.x, c.z);
        if (s > geo.headS - 0.4 && s < geo.curtainS + 0.2 && c.y < geo.laneY + 1.5) {
            double lat = geo.lat(c.x, c.z);
            if (lat + r > LaneGeometry.KICKBACK) {
                addWorld(i, p, c.x + geo.rx * r, c.y, c.z + geo.rz * r, -geo.rx, 0, -geo.rz,
                        lat + r - LaneGeometry.KICKBACK, 0.3, 0.45);
            } else if (lat - r < -LaneGeometry.KICKBACK) {
                addWorld(i, p, c.x - geo.rx * r, c.y, c.z - geo.rz * r, geo.rx, 0, geo.rz,
                        -LaneGeometry.KICKBACK - (lat - r), 0.3, 0.45);
            }
        }
        if (s + r > geo.curtainS && Math.abs(geo.lat(c.x, c.z)) < 1.0 && c.y < geo.laneY + 1.4) {
            addWorld(i, p, c.x + geo.fx * r, c.y, c.z + geo.fz * r, -geo.fx, 0, -geo.fz,
                    s + r - geo.curtainS, 0.6, 0.05);
        }
    }

    private void addWorld(int i, Pin p, double px, double py, double pz, double nx, double ny, double nz,
                          double depth, double mu, double e) {
        Contact c = contact();
        c.a = i;
        c.b = -1;
        c.n.set(nx, ny, nz);
        c.rA.set(px - p.pos.x, py - p.pos.y, pz - p.pos.z);
        c.rB.zero();
        c.depth = depth;
        c.mu = mu;
        c.e = e;
    }

    private void wake(Pin p) {
        if (!p.awake) {
            p.awake = true;
            p.still = 0;
        }
    }

    private void updateSleep(Pin p) {
        double tilt = p.tilt();
        boolean stablePose = tilt < Math.toRadians(2.5) || tilt > Math.toRadians(55);
        if (p.vel.lengthSquared() < 0.03 * 0.03 && p.angVel.lengthSquared() < 0.25 * 0.25 && stablePose && p.onFloor) {
            if (++p.still > 160) {
                p.awake = false;
                p.vel.zero();
                p.angVel.zero();
            }
        } else {
            p.still = 0;
        }
    }

    // --------------------------------------------------------------- solver

    private double effMass(Contact c, Vector3d dir, Vector3d tmp, Vector3d tmp2) {
        Pin a = pins[c.a];
        double k = INV_MASS;
        c.rA.cross(dir, tmp);
        a.applyInvInertia(tmp, tmp2);
        tmp2.cross(c.rA);
        k += dir.dot(tmp2);
        if (c.b >= 0) {
            Pin b = pins[c.b];
            k += INV_MASS;
            c.rB.cross(dir, tmp);
            b.applyInvInertia(tmp, tmp2);
            tmp2.cross(c.rB);
            k += dir.dot(tmp2);
        } else if (c.b == -2) {
            k += ballInvMass * (1 - dir.y * dir.y);
        }
        return Math.max(k, 1e-9);
    }

    private double ballInvMass = 1 / 6.8;
    private final Vector3d ballVel = new Vector3d();

    private Vector3d relVel(Contact c, Vector3d out) {
        Pin a = pins[c.a];
        a.angVel.cross(c.rA, out).add(a.vel);
        if (c.b >= 0) {
            Pin b = pins[c.b];
            double wx = b.angVel.y * c.rB.z - b.angVel.z * c.rB.y;
            double wy = b.angVel.z * c.rB.x - b.angVel.x * c.rB.z;
            double wz = b.angVel.x * c.rB.y - b.angVel.y * c.rB.x;
            out.sub(b.vel.x + wx, b.vel.y + wy, b.vel.z + wz);
        } else if (c.b == -2) {
            out.sub(ballVel.x, 0, ballVel.z);
        }
        return out;
    }

    private final Vector3d scratch = new Vector3d();
    private final Vector3d scratch2 = new Vector3d();

    private void apply(Contact c, Vector3d j, Ball ball) {
        Pin a = pins[c.a];
        a.vel.fma(INV_MASS, j);
        c.rA.cross(j, scratch);
        a.applyInvInertia(scratch, scratch2);
        a.angVel.add(scratch2);
        if (c.b >= 0) {
            Pin b = pins[c.b];
            b.vel.fma(-INV_MASS, j);
            c.rB.cross(j, scratch);
            b.applyInvInertia(scratch, scratch2);
            b.angVel.sub(scratch2);
        } else if (c.b == -2 && ball != null) {
            ball.vel.x -= j.x * ball.invMass;
            ball.vel.z -= j.z * ball.invMass;
            ballVel.set(ball.vel);
        }
    }

    /** Call before a step that involves the ball so the solver sees its current state. */
    public void bindBall(Ball ball) {
        if (ball != null) {
            ballInvMass = ball.invMass;
            ballVel.set(ball.vel);
        }
    }

    public void clearImpulses() {
        ballPinImpulse = pinPinImpulse = pinWallImpulse = 0;
    }
}
