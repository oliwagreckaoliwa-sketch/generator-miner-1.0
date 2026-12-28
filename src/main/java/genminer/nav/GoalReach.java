package genminer.nav;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Cel: stanąć tak, by oczy były w zasięgu {@code reach} od bloku i widziały go (np. kowadło, generator). */
public final class GoalReach implements Goal {
    private final BlockPos target;
    private final Vec3 center;
    private final double reach;

    public GoalReach(BlockPos target, double reach) {
        this.target = target.immutable();
        this.center = Vec3.atCenterOf(target);
        this.reach = reach;
    }

    @Override
    public boolean isGoal(NavWorld w, int x, int y, int z) {
        Vec3 eye = new Vec3(x + 0.5, y + 1.62, z + 0.5);
        if (eye.distanceToSqr(center) > reach * reach) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return false;
        BlockHitResult r = mc.level.clip(new ClipContext(eye, center,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        return r.getType() == HitResult.Type.MISS
                || (r.getType() == HitResult.Type.BLOCK && r.getBlockPos().equals(target));
    }

    @Override
    public double heuristic(int x, int y, int z) {
        double dx = x + 0.5 - center.x, dy = y + 1.62 - center.y, dz = z + 0.5 - center.z;
        return Math.max(0.0, Math.sqrt(dx * dx + dy * dy + dz * dz) - reach);
    }
}
