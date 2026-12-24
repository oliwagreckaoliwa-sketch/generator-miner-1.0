package genminer.generators;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

/**
 * Skaner stref: co ~0,5 s sprawdza bloki w strefach w pobliżu gracza i zapamiętuje, które pasują
 * (typ zgodny z filtrem, nie powietrze/płyn, możliwy do wykopania). Odczyt z pamięci podręcznej jest tani.
 */
public final class Zones {
    public static final long MAX_VOLUME = 60_000;
    private static final int SCAN_EVERY_TICKS = 10;
    private static final int MAX_PER_ZONE = 3000;
    private static final double SCAN_RANGE = 128.0;

    private static final Map<GenData.Zone, List<BlockPos>> cache = new HashMap<>();
    private static int counter;

    private Zones() {}

    public static void tick(MinecraftClient mc) {
        if (mc.world == null || mc.player == null) {
            cache.clear();
            return;
        }
        if (++counter % SCAN_EVERY_TICKS != 0) return;
        String dim = GeneratorBot.dim(mc);
        List<GenData.Zone> zones = GenData.zonesFor(dim);
        cache.keySet().retainAll(zones);
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        for (GenData.Zone z : zones) {
            if (distanceToZone(z, px, py, pz) > SCAN_RANGE) {
                cache.put(z, List.of());
                continue;
            }
            cache.put(z, scan(mc, z));
        }
    }

    /** Bloki strefy gotowe do zniszczenia (z ostatniego skanu). */
    public static List<BlockPos> ready(GenData.Zone z) {
        List<BlockPos> l = cache.get(z);
        return l == null ? List.of() : l;
    }

    public static int readyTotal(String dim) {
        int n = 0;
        for (GenData.Zone z : GenData.zonesFor(dim)) n += ready(z).size();
        return n;
    }

    private static List<BlockPos> scan(MinecraftClient mc, GenData.Zone z) {
        Set<Block> allowed = z.blockSet();
        List<BlockPos> out = new ArrayList<>();
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int x = z.x1; x <= z.x2; x++) {
            for (int y = z.y1; y <= z.y2; y++) {
                for (int zz = z.z1; zz <= z.z2; zz++) {
                    m.set(x, y, zz);
                    BlockState st = mc.world.getBlockState(m);
                    if (st.isAir() || !st.getFluidState().isEmpty()) continue;
                    if (allowed != null && !allowed.contains(st.getBlock())) continue;
                    if (st.getHardness(mc.world, m) < 0) continue; // nie do wykopania (np. bedrock)
                    out.add(m.toImmutable());
                    if (out.size() >= MAX_PER_ZONE) return out;
                }
            }
        }
        return out;
    }

    private static double distanceToZone(GenData.Zone z, double x, double y, double zz) {
        double dx = Math.max(Math.max(z.x1 - x, 0), x - (z.x2 + 1));
        double dy = Math.max(Math.max(z.y1 - y, 0), y - (z.y2 + 1));
        double dz = Math.max(Math.max(z.z1 - zz, 0), zz - (z.z2 + 1));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
