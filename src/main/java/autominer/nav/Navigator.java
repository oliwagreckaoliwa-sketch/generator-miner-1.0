package autominer.nav;

import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;

/**
 * Wysokopoziomowa nawigacja: ustaw cel, wołaj {@link #tick} co tick klienta.
 * Sama planuje trasę (A*), podąża za nią, przelicza przy zmianie terenu / utknięciu
 * i raportuje {@link Status}. Używana przez Auto Miner i moduł generatorów.
 */
public final class Navigator {
    public enum Status { IDLE, MOVING, ARRIVED, FAILED }

    private static final int REPLAN_TICKS = 80;
    private static final int MIN_REPLAN_TICKS = 5;

    private final PathFollower follower = new PathFollower();
    private Goal goal;
    private Object key;
    private long lastPlan = -1000;
    private int failures;
    private int partials;

    public boolean sprint = true;
    public double yawSpeed = 30.0;

    /** Ustawia cel; jeśli {@code key} jest taki sam jak poprzednio, nic się nie zmienia (tanie wołanie co tick). */
    public void setGoal(Object key, Supplier<Goal> factory) {
        if (goal != null && Objects.equals(this.key, key)) return;
        this.key = key;
        this.goal = factory.get();
        this.failures = 0;
        this.partials = 0;
        this.lastPlan = -1000;
        follower.clear();
    }

    public boolean hasGoal() {
        return goal != null;
    }

    public void stop(MinecraftClient mc) {
        goal = null;
        key = null;
        follower.clear();
        if (mc != null) follower.release(mc);
    }

    public void release(MinecraftClient mc) {
        follower.release(mc);
    }

    public Status tick(MinecraftClient mc, long tick) {
        ClientPlayerEntity p = mc.player;
        if (goal == null || p == null || mc.world == null) {
            if (mc != null) follower.release(mc);
            return Status.IDLE;
        }

        NavWorld w = McSource.navWorld(mc.world);
        BlockPos start = startCell(w, p);

        boolean settled = p.isOnGround() || p.isTouchingWater() || p.isClimbing();
        if (settled && goal.isGoal(w, start.getX(), start.getY(), start.getZ())) {
            follower.release(mc);
            return Status.ARRIVED;
        }

        boolean due = follower.done() || follower.needsReplan() || tick - lastPlan >= REPLAN_TICKS;
        if (due && tick - lastPlan >= MIN_REPLAN_TICKS) {
            lastPlan = tick;
            AStar.Result r = AStar.search(w, start.getX(), start.getY(), start.getZ(), goal);
            if (r.nodes().isEmpty()) {
                follower.clear();
                follower.release(mc);
                if (!r.complete() && ++failures >= 3) return Status.FAILED;
            } else {
                failures = 0;
                partials = r.complete() ? 0 : partials + 1;
                if (partials > 15) {
                    follower.release(mc);
                    return Status.FAILED;
                }
                follower.set(r.nodes(), new net.minecraft.util.math.Vec3d(p.getX(), p.getY(), p.getZ()));
            }
        }

        follower.tick(mc, sprint, yawSpeed);
        return Status.MOVING;
    }

    /** Komórka stóp gracza; stojąc na niskim, pełnym bloku (farmland, soul sand) liczymy komórkę wyżej. */
    private static BlockPos startCell(NavWorld w, ClientPlayerEntity p) {
        BlockPos b = new BlockPos(net.minecraft.util.math.MathHelper.floor(p.getX()), net.minecraft.util.math.MathHelper.floor(p.getY() + 0.001), net.minecraft.util.math.MathHelper.floor(p.getZ()));
        int f = w.at(b.getX(), b.getY(), b.getZ());
        if ((f & NavWorld.FLOOR) != 0 && (f & NavWorld.NOCOLL) == 0) return b.up();
        return b;
    }
}
