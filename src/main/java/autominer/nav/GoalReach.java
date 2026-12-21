package autominer.nav;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Cel: stanąć tak, by oczy były w zasięgu {@code reach} od bloku i widziały go (np. kowadło, generator). */
public final class GoalReach implements Goal {
    private final BlockPos target;
    private final Vec3d center;
    private final double reach;

    public GoalReach(BlockPos target, double reach) {
        this.target = target.toImmutable();
        this.center = Vec3d.ofCenter(target);
        this.reach = reach;
    }

    @Override
    public boolean isGoal(NavWorld w, int x, int y, int z) {
        Vec3d eye = new Vec3d(x + 0.5, y + 1.62, z + 0.5);
        if (eye.squaredDistanceTo(center) > reach * reach) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return false;
        BlockHitResult r = mc.world.raycast(new RaycastContext(eye, center,
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
        return r.getType() == HitResult.Type.MISS
                || (r.getType() == HitResult.Type.BLOCK && r.getBlockPos().equals(target));
    }

    @Override
    public double heuristic(int x, int y, int z) {
        double dx = x + 0.5 - center.x, dy = y + 1.62 - center.y, dz = z + 0.5 - center.z;
        return Math.max(0.0, Math.sqrt(dx * dx + dy * dy + dz * dz) - reach);
    }
}
