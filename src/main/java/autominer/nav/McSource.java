package autominer.nav;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.chunk.ChunkStatus;

/** Klasyfikuje bloki prawdziwego świata klienta do flag {@link NavWorld}. */
public final class McSource implements NavWorld.Source {
    private final ClientWorld world;
    private final BlockPos.Mutable pos = new BlockPos.Mutable();

    public McSource(ClientWorld world) {
        this.world = world;
    }

    public static NavWorld navWorld(ClientWorld world) {
        return new NavWorld(new McSource(world));
    }

    @Override
    public int classify(int x, int y, int z) {
        if (y < world.getBottomY() || y >= world.getBottomY() + world.getHeight()) return NavWorld.UNLOADED;
        if (world.getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false) == null) return NavWorld.UNLOADED;

        pos.set(x, y, z);
        BlockState s = world.getBlockState(pos);
        int flags = 0;

        if (s.getFluidState().isIn(FluidTags.LAVA)) return NavWorld.LAVA | NavWorld.NOCOLL;
        if (s.getFluidState().isIn(FluidTags.WATER)) flags |= NavWorld.WATER;
        if (dangerous(s)) flags |= NavWorld.DANGER;
        if (s.isOf(Blocks.SOUL_SAND) || s.isOf(Blocks.HONEY_BLOCK)) flags |= NavWorld.SLOW;
        if (s.isIn(BlockTags.CLIMBABLE)) flags |= NavWorld.CLIMB;

        VoxelShape shape = s.getCollisionShape(world, pos);
        if (shape.isEmpty()) {
            flags |= NavWorld.NOCOLL;
        } else {
            double top = shape.getMax(Direction.Axis.Y);
            if (top <= 0.5 + 1e-6) flags |= NavWorld.LOW;
            else if (top >= 0.8 && top <= 1.0 + 1e-6) flags |= NavWorld.FLOOR;
        }
        return flags;
    }

    private static boolean dangerous(BlockState s) {
        Block b = s.getBlock();
        return b == Blocks.FIRE || b == Blocks.SOUL_FIRE || b == Blocks.MAGMA_BLOCK || b == Blocks.CACTUS
                || b == Blocks.SWEET_BERRY_BUSH || b == Blocks.CAMPFIRE || b == Blocks.SOUL_CAMPFIRE
                || b == Blocks.WITHER_ROSE || b == Blocks.COBWEB || b == Blocks.POWDER_SNOW
                || b == Blocks.POINTED_DRIPSTONE || b == Blocks.NETHER_PORTAL || b == Blocks.END_PORTAL
                || b == Blocks.END_GATEWAY;
    }
}
