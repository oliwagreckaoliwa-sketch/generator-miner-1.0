package genminer.generators;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

/** Akcje wspólne dla komend /gen, skrótów klawiszowych i menu. */
public final class GenActions {
    private GenActions() {}

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    /** Blok pod celownikiem albo null (z komunikatem). */
    public static BlockPos looked() {
        HitResult h = mc().crosshairTarget;
        if (h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK) return b.getBlockPos();
        GeneratorModule.say("Patrz na blok (celownik na bloku w zasięgu).");
        return null;
    }

    public static boolean add() {
        BlockPos p = looked();
        if (p == null || mc().world == null) return false;
        Block b = mc().world.getBlockState(p).getBlock();
        String dim = GeneratorBot.dim(mc());
        if (!GenData.add(dim, p, b)) {
            GeneratorModule.say("Ten blok już jest zaznaczony.");
            return false;
        }
        saveMsg("Dodano generator " + GeneratorBot.fmt(p) + " (" + Registries.BLOCK.getId(b) + "). Razem: "
                + GenData.forDim(dim).size());
        return true;
    }

    public static boolean remove() {
        BlockPos p = looked();
        if (p == null) return false;
        return remove(p);
    }

    public static boolean remove(BlockPos p) {
        String dim = GeneratorBot.dim(mc());
        if (GenData.remove(dim, p)) {
            saveMsg("Usunięto generator " + GeneratorBot.fmt(p));
            return true;
        }
        GeneratorModule.say("Ten blok nie był zaznaczony.");
        return false;
    }

    /** Zaznacza wszystkie bloki tego samego typu co blok pod celownikiem w promieniu wokół gracza. */
    public static int scan(int r) {
        BlockPos looked = looked();
        if (looked == null) return 0;
        MinecraftClient mc = mc();
        BlockState ref = mc.world.getBlockState(looked);
        Block block = ref.getBlock();
        String dim = GeneratorBot.dim(mc);
        BlockPos c = mc.player.getBlockPos();
        BlockPos.Mutable m = new BlockPos.Mutable();
        int added = 0;
        outer:
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    m.set(c.getX() + x, c.getY() + y, c.getZ() + z);
                    if (!mc.world.getBlockState(m).isOf(block)) continue;
                    if (GenData.add(dim, m.toImmutable(), block)) added++;
                    if (added >= 1000) break outer;
                }
            }
        }
        saveMsg("Zaznaczono " + added + " bloków typu " + Registries.BLOCK.getId(block)
                + (added >= 1000 ? " (limit 1000)" : "") + ". Uwaga: jeśli to zwykły kamień, usuń nadmiar przez /gen clear.");
        return added;
    }

    public static void clear() {
        String dim = GeneratorBot.dim(mc());
        GenData.get().generators.removeIf(e -> dim.equals(e.dim));
        saveMsg("Wyczyszczono generatory w tym wymiarze.");
    }

    public static boolean setAnvil() {
        BlockPos p = looked();
        if (p == null) return false;
        GenData.setAnvil(GeneratorBot.dim(mc()), p);
        saveMsg("Kowadło ustawione: " + GeneratorBot.fmt(p));
        return true;
    }

    public static void saveMsg(String msg) {
        boolean ok = GenData.save();
        GeneratorModule.say(ok ? msg : msg + " (UWAGA: zapis do pliku nie powiódł się)");
    }

    /** Wytrzymałość przedmiotu w ręce w procentach albo -1, gdy brak narzędzia z wytrzymałością. */
    public static int toolPercent(MinecraftClient mc) {
        if (mc.player == null) return -1;
        var s = mc.player.getMainHandStack();
        if (s.isEmpty() || !s.isDamageable()) return -1;
        int max = s.getMaxDamage();
        return max <= 0 ? -1 : Math.max(0, (max - s.getDamage()) * 100 / max);
    }
}
