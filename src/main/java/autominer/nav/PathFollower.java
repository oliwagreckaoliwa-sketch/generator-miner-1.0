package autominer.nav;

import java.util.List;
import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Prowadzi gracza po trasie zwykłymi klawiszami (W, sprint, skok, A/D przy odblokowywaniu).
 * Płynnie obraca kamerę, skacze we właściwym momencie, schodzi po drabinach, pływa,
 * wykrywa utknięcie (odblokowanie, potem wniosek o nową trasę), zejście z trasy i zmiany w terenie.
 */
public final class PathFollower {
    private List<PathNode> nodes = List.of();
    private int idx;
    private Vec3d prev = Vec3d.ZERO;
    private Vec3d lastCheck = Vec3d.ZERO;
    private int age;
    private int stuck;
    private int recover;
    private int strafe;
    private boolean replan;
    private boolean keysDown;
    private final Random rnd = new Random();

    public void set(List<PathNode> path, Vec3d from) {
        nodes = path;
        idx = 0;
        prev = from;
        lastCheck = from;
        age = 0;
        stuck = 0;
        recover = 0;
        replan = false;
    }

    public void clear() {
        nodes = List.of();
        idx = 0;
        replan = false;
    }

    public boolean done() {
        return idx >= nodes.size();
    }

    public boolean needsReplan() {
        return replan;
    }

    public void tick(MinecraftClient mc, boolean sprintAllowed, double yawSpeed) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null || done()) {
            release(mc);
            return;
        }
        age++;
        Vec3d pos = new Vec3d(p.getX(), p.getY(), p.getZ());

        advance(pos);
        if (done()) {
            release(mc);
            return;
        }

        PathNode node = nodes.get(idx);
        double tx = node.x() + 0.5, tz = node.z() + 0.5;
        double dx = tx - pos.x, dz = tz - pos.z;
        double h = Math.hypot(dx, dz);
        double dy = node.y() - pos.y;

        // zejście z trasy (odepchnięcie, zepchnięcie, teleport)
        if (offPath(pos, node) || Math.abs(dy) > 5.0 && node.move() != Move.FALL) {
            replan = true;
        }
        if (age % 8 == 0 && terrainChanged(mc, p)) replan = true;

        // obrót
        double remaining = 0.0;
        if (h > 0.06) {
            float want = (float) (MathHelper.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
            float diff = MathHelper.wrapDegrees(want - p.getYaw());
            float step = MathHelper.clamp(diff, (float) -yawSpeed, (float) yawSpeed);
            p.setYaw(p.getYaw() + step);
            remaining = Math.abs(diff) - Math.abs(step);
        }

        Move m = node.move();
        boolean climbingDown = m == Move.CLIMB && dy < -0.3;
        boolean forward = remaining < 60.0 && !climbingDown;
        boolean sprint = sprintAllowed && forward && remaining < 20.0 && h > 1.2
                && m != Move.CLIMB && m != Move.SWIM && !p.isTouchingWater() && !sharpTurn(pos, node);
        boolean jump = false;

        boolean ground = p.isOnGround();
        if (m == Move.CLIMB) {
            jump = dy > 0.3;
        } else if (p.isTouchingWater()) {
            jump = dy > -1.0;
        } else if (ground) {
            if (dy > 0.6 && h < 1.5) jump = true;
            else if (p.horizontalCollision && forward && dy > 0.3) jump = true;
        }

        // odblokowanie: skok + krok w bok
        boolean left = false, right = false;
        if (age % 6 == 0) {
            double moved = pos.distanceTo(lastCheck);
            if (forward && moved < 0.12 && !(m == Move.CLIMB)) stuck += 6;
            else stuck = Math.max(0, stuck - 6);
            lastCheck = pos;
            if (stuck >= 12 && recover <= 0) {
                recover = 12;
                strafe = rnd.nextBoolean() ? 1 : -1;
            }
            if (stuck >= 60) {
                replan = true;
                stuck = 0;
            }
        }
        if (recover > 0) {
            recover--;
            if (ground) jump = true;
            left = strafe < 0;
            right = strafe > 0;
        }

        mc.options.forwardKey.setPressed(forward);
        mc.options.sprintKey.setPressed(sprint);
        mc.options.jumpKey.setPressed(jump);
        mc.options.leftKey.setPressed(left);
        mc.options.rightKey.setPressed(right);
        keysDown = true;
    }

    private void advance(Vec3d pos) {
        while (idx < nodes.size()) {
            PathNode n = nodes.get(idx);
            double cx = n.x() + 0.5, cz = n.z() + 0.5;
            double h = Math.hypot(cx - pos.x, cz - pos.z);
            double dy = n.y() - pos.y;
            boolean last = idx == nodes.size() - 1;
            double radius = last ? 0.28 : (n.move() == Move.FALL ? 0.30 : 0.45);

            boolean reached = h < radius && Math.abs(dy) < 1.2;
            if (!reached && !last && n.move() == Move.WALK && Math.abs(dy) < 1.2) {
                PathNode nx = nodes.get(idx + 1);
                if (nx.move() == Move.WALK) {
                    // minęliśmy węzeł (iloczyn skalarny z kierunkiem do następnego) - nie zawracaj po niego
                    double ex = nx.x() - n.x(), ez = nx.z() - n.z();
                    double along = (pos.x - cx) * ex + (pos.z - cz) * ez;
                    reached = along > 0.0 && h < 1.0;
                }
            }
            if (!reached) break;
            prev = new Vec3d(cx, n.y(), cz);
            idx++;
            stuck = 0;
        }
    }

    private boolean offPath(Vec3d pos, PathNode node) {
        double ax = prev.x, az = prev.z;
        double bx = node.x() + 0.5, bz = node.z() + 0.5;
        double vx = bx - ax, vz = bz - az;
        double len2 = vx * vx + vz * vz;
        double t = len2 < 1e-6 ? 0.0 : MathHelper.clamp(((pos.x - ax) * vx + (pos.z - az) * vz) / len2, 0.0, 1.0);
        double qx = ax + vx * t, qz = az + vz * t;
        return Math.hypot(pos.x - qx, pos.z - qz) > 3.5;
    }

    private boolean sharpTurn(Vec3d pos, PathNode node) {
        if (idx + 1 >= nodes.size()) return false;
        PathNode nx = nodes.get(idx + 1);
        double h = Math.hypot(node.x() + 0.5 - pos.x, node.z() + 0.5 - pos.z);
        if (h > 2.5) return false;
        double a1 = Math.atan2(node.z() + 0.5 - pos.z, node.x() + 0.5 - pos.x);
        double a2 = Math.atan2(nx.z() - node.z(), nx.x() - node.x());
        double d = Math.abs(MathHelper.wrapDegrees((float) Math.toDegrees(a2 - a1)));
        return d > 60.0;
    }

    /** Sprawdza kilka najbliższych węzłów - czy teren nie zmienił się (ktoś postawił/zniszczył blok). */
    private boolean terrainChanged(MinecraftClient mc, ClientPlayerEntity p) {
        NavWorld w = McSource.navWorld(mc.world);
        int end = Math.min(nodes.size(), idx + 3);
        for (int i = idx; i < end; i++) {
            PathNode n = nodes.get(i);
            if (!w.standable(n.x(), n.y(), n.z())) return true;
        }
        return false;
    }

    public void release(MinecraftClient mc) {
        if (!keysDown) return;
        mc.options.forwardKey.setPressed(false);
        mc.options.sprintKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        mc.options.leftKey.setPressed(false);
        mc.options.rightKey.setPressed(false);
        keysDown = false;
    }
}
