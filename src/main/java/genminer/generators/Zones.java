package genminer.generators;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Skaner stref: co ~0,5 s sprawdza bloki w strefach w pobliżu gracza i zapamiętuje, które pasują
 * (typ zgodny z filtrem, nie powietrze/płyn, możliwy do wykopania).
 * Na liście zostaje {@link #KEEP} bloków NAJBLIŻSZYCH oczom gracza (posortowane rosnąco), więc bloki
 * nad graczem i trochę wyżej nie odpadają przy dużych strefach. Odczyt z pamięci podręcznej jest tani.
 */
public final class Zones {
    public static final long MAX_VOLUME = 60_000;
    private static final int SCAN_EVERY_TICKS = 10;
    private static final int KEEP = 1500;
    private static final double SCAN_RANGE = 128.0;

    private static final Map<GenData.Zone, List<BlockPos>> cache = new HashMap<>();
    private static final Map<GenData.Zone, Integer> totals = new HashMap<>();
    private static int counter;

    private record Cand(double d, BlockPos p) {}

    private Zones() {}

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            cache.clear();
            totals.clear();
            return;
        }
        if (++counter % SCAN_EVERY_TICKS != 0) return;
        String dim = GeneratorBot.dim(mc);
        List<GenData.Zone> zones = GenData.zonesFor(dim);
        cache.keySet().retainAll(zones);
        totals.keySet().retainAll(zones);
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        double ey = mc.player.getEyeY();
        for (GenData.Zone z : zones) {
            if (distanceToZone(z, px, py, pz) > SCAN_RANGE) {
                cache.put(z, List.of());
                totals.put(z, 0);
                continue;
            }
            scan(mc, z, px, ey, pz);
        }
    }

    /** Najbliższe bloki strefy gotowe do zniszczenia (z ostatniego skanu), od najbliższego. */
    public static List<BlockPos> ready(GenData.Zone z) {
        List<BlockPos> l = cache.get(z);
        return l == null ? List.of() : l;
    }

    /** Ile bloków w strefie pasuje (całość, nie tylko zapamiętana lista). */
    public static int readyCount(GenData.Zone z) {
        Integer n = totals.get(z);
        return n == null ? 0 : n;
    }

    public static int readyTotal(String dim) {
        int n = 0;
        for (GenData.Zone z : GenData.zonesFor(dim)) n += readyCount(z);
        return n;
    }

    private static void scan(Minecraft mc, GenData.Zone z, double ex, double ey, double ez) {
        Set<Block> allowed = z.blockSet();
        PriorityQueue<Cand> heap = new PriorityQueue<>(Comparator.comparingDouble(Cand::d).reversed());
        int total = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = z.x1; x <= z.x2; x++) {
            double dx = x + 0.5 - ex;
            for (int y = z.y1; y <= z.y2; y++) {
                double dy = y + 0.5 - ey;
                for (int zz = z.z1; zz <= z.z2; zz++) {
                    m.set(x, y, zz);
                    BlockState st = mc.level.getBlockState(m);
                    if (st.isAir() || !st.getFluidState().isEmpty()) continue;
                    if (allowed != null && !allowed.contains(st.getBlock())) continue;
                    if (st.getDestroySpeed(mc.level, m) < 0) continue; // nie do wykopania (np. bedrock)
                    total++;
                    double dz = zz + 0.5 - ez;
                    double d = dx * dx + dy * dy + dz * dz;
                    if (heap.size() < KEEP) {
                        heap.add(new Cand(d, m.immutable()));
                    } else if (d < heap.peek().d()) {
                        heap.poll();
                        heap.add(new Cand(d, m.immutable()));
                    }
                }
            }
        }
        Cand[] arr = heap.toArray(new Cand[0]);
        java.util.Arrays.sort(arr, Comparator.comparingDouble(Cand::d));
        List<BlockPos> out = new ArrayList<>(arr.length);
        for (Cand c : arr) out.add(c.p());
        cache.put(z, out);
        totals.put(z, total);
    }

    private static double distanceToZone(GenData.Zone z, double x, double y, double zz) {
        double dx = Math.max(Math.max(z.x1 - x, 0), x - (z.x2 + 1));
        double dy = Math.max(Math.max(z.y1 - y, 0), y - (z.y2 + 1));
        double dz = Math.max(Math.max(z.z1 - zz, 0), zz - (z.z2 + 1));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
