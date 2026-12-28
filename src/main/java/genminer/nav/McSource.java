package genminer.nav;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Klasyfikuje bloki prawdziwego świata klienta do flag {@link NavWorld}. */
public final class McSource implements NavWorld.Source {
    private final ClientLevel world;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    public McSource(ClientLevel world) {
        this.world = world;
    }

    public static NavWorld navWorld(ClientLevel world) {
        return new NavWorld(new McSource(world));
    }

    @Override
    public int classify(int x, int y, int z) {
        if (y < world.getMinY() || y >= world.getMinY() + world.getHeight()) return NavWorld.UNLOADED;
        if (world.getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false) == null) return NavWorld.UNLOADED;

        pos.set(x, y, z);
        BlockState s = world.getBlockState(pos);
        int flags = 0;

        if (s.getFluidState().is(FluidTags.LAVA)) return NavWorld.LAVA | NavWorld.NOCOLL;
        if (s.getFluidState().is(FluidTags.WATER)) flags |= NavWorld.WATER;
        if (dangerous(s)) flags |= NavWorld.DANGER;
        if (s.is(Blocks.SOUL_SAND) || s.is(Blocks.HONEY_BLOCK)) flags |= NavWorld.SLOW;
        if (s.is(BlockTags.CLIMBABLE)) flags |= NavWorld.CLIMB;

        VoxelShape shape = s.getCollisionShape(world, pos);
        if (shape.isEmpty()) {
            flags |= NavWorld.NOCOLL;
        } else {
            double top = shape.max(Direction.Axis.Y);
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
