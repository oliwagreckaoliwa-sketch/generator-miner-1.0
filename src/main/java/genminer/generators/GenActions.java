package genminer.generators;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Akcje wspólne dla komend /gen, skrótów klawiszowych i menu. */
public final class GenActions {
    private GenActions() {}

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    /** Blok pod celownikiem albo null (z komunikatem). */
    public static BlockPos looked() {
        HitResult h = mc().hitResult;
        if (h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK) return b.getBlockPos();
        GeneratorModule.say("Patrz na blok (celownik na bloku w zasięgu).");
        return null;
    }

    public static boolean add() {
        BlockPos p = looked();
        if (p == null || mc().level == null) return false;
        Block b = mc().level.getBlockState(p).getBlock();
        String dim = GeneratorBot.dim(mc());
        if (!GenData.add(dim, p, b)) {
            GeneratorModule.say("Ten blok już jest zaznaczony.");
            return false;
        }
        saveMsg("Dodano generator " + GeneratorBot.fmt(p) + " (" + BuiltInRegistries.BLOCK.getKey(b) + "). Razem: "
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
        Minecraft mc = mc();
        BlockState ref = mc.level.getBlockState(looked);
        Block block = ref.getBlock();
        String dim = GeneratorBot.dim(mc);
        BlockPos c = mc.player.blockPosition();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int added = 0;
        outer:
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    m.set(c.getX() + x, c.getY() + y, c.getZ() + z);
                    if (!mc.level.getBlockState(m).is(block)) continue;
                    if (GenData.add(dim, m.immutable(), block)) added++;
                    if (added >= 1000) break outer;
                }
            }
        }
        saveMsg("Zaznaczono " + added + " bloków typu " + BuiltInRegistries.BLOCK.getKey(block)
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

    // ------------------------------------------------------------------ strefy

    private static BlockPos corner1, corner2;
    private static String cornerDim1, cornerDim2;
    private static final List<String> pendingTypes = new ArrayList<>();

    public static BlockPos corner(int n) {
        return n == 1 ? corner1 : corner2;
    }

    public static List<String> pendingTypes() {
        return pendingTypes;
    }

    /**
     * Róg strefy na bloku pod celownikiem.
     * Róg 1: ustawia pierwszy róg; gdy jest już ustawiony - ANULUJE zaznaczanie.
     * Róg 2: od razu tworzy strefę (potrzebny róg 1); ten sam blok co róg 1 też anuluje.
     */
    public static boolean setCorner(int n) {
        if (mc().level == null) return false;
        if (n == 1 && corner1 != null) {
            cancelCorners();
            return true;
        }
        BlockPos p = looked();
        if (p == null) return false;
        String dim = GeneratorBot.dim(mc());
        if (n == 1) {
            corner1 = p;
            cornerDim1 = dim;
            corner2 = null;
            GeneratorModule.say("Róg 1: " + GeneratorBot.fmt(p) + ". Teraz wskaż róg 2 (strefa powstanie od razu). Róg 1 jeszcze raz = anuluj.");
            return true;
        }
        if (corner1 == null) {
            GeneratorModule.say("Najpierw ustaw róg 1.");
            return false;
        }
        if (p.equals(corner1)) {
            cancelCorners();
            return true;
        }
        if (!dim.equals(cornerDim1)) {
            GeneratorModule.say("Róg 1 jest w innym wymiarze - anuluję zaznaczanie.");
            cancelCorners();
            return false;
        }
        return createZone(p, null) != null;
    }

    public static void cancelCorners() {
        boolean had = corner1 != null;
        corner1 = null;
        corner2 = null;
        if (had) GeneratorModule.say("Zaznaczanie rogów anulowane.");
    }

    public static boolean addPendingType() {
        BlockPos p = looked();
        if (p == null || mc().level == null) return false;
        String id = BuiltInRegistries.BLOCK.getKey(mc().level.getBlockState(p).getBlock()).toString();
        if (pendingTypes.contains(id)) {
            GeneratorModule.say("Ten typ już jest na liście: " + id);
            return false;
        }
        pendingTypes.add(id);
        GeneratorModule.say("Typ dodany do filtra: " + id + " (razem " + pendingTypes.size() + ")");
        return true;
    }

    public static void clearPendingTypes() {
        pendingTypes.clear();
        GeneratorModule.say("Filtr typów wyczyszczony (strefa przyjmie każdy blok).");
    }

    /** Tworzy strefę z rogu 1 i podanego rogu 2 oraz filtra typów. */
    private static GenData.Zone createZone(BlockPos second, String name) {
        GenData.Zone z = new GenData.Zone();
        z.dim = cornerDim1;
        z.x1 = corner1.getX(); z.y1 = corner1.getY(); z.z1 = corner1.getZ();
        z.x2 = second.getX(); z.y2 = second.getY(); z.z2 = second.getZ();
        z.types = new ArrayList<>(pendingTypes);
        z.normalize();
        if (z.volume() > Zones.MAX_VOLUME) {
            GeneratorModule.say("Strefa za duża (" + z.volume() + " bloków, limit " + Zones.MAX_VOLUME + "). Wskaż bliższy róg 2 albo anuluj (róg 1).");
            return null;
        }
        z.name = name == null || name.isBlank() ? "Zone " + (GenData.get().zones.size() + 1) : name.trim();
        GenData.addZone(z);
        corner1 = null;
        corner2 = null;
        pendingTypes.clear();
        saveMsg("Strefa \"" + z.name + "\" utworzona: " + z.dimsText() + ", filtr: " + z.typeLabel());
        return z;
    }

    /**
     * Auto-strefa: bierze typ bloku pod celownikiem i obejmuje jedną strefą wszystkie takie bloki
     * w promieniu r wokół tego bloku.
     */
    public static GenData.Zone autoZone(int r) {
        BlockPos center = looked();
        if (center == null || mc().level == null) return null;
        Minecraft mc = mc();
        Block block = mc.level.getBlockState(center).getBlock();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        int found = 0;
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    m.set(center.getX() + x, center.getY() + y, center.getZ() + z);
                    if (!mc.level.getBlockState(m).is(block)) continue;
                    found++;
                    minX = Math.min(minX, m.getX()); maxX = Math.max(maxX, m.getX());
                    minY = Math.min(minY, m.getY()); maxY = Math.max(maxY, m.getY());
                    minZ = Math.min(minZ, m.getZ()); maxZ = Math.max(maxZ, m.getZ());
                }
            }
        }
        if (found == 0) return null;
        GenData.Zone z = new GenData.Zone();
        z.dim = GeneratorBot.dim(mc);
        z.x1 = minX; z.y1 = minY; z.z1 = minZ;
        z.x2 = maxX; z.y2 = maxY; z.z2 = maxZ;
        z.types = new ArrayList<>(List.of(BuiltInRegistries.BLOCK.getKey(block).toString()));
        z.normalize();
        if (z.volume() > Zones.MAX_VOLUME) {
            GeneratorModule.say("Wyszła za duża strefa (" + z.volume() + " bloków). Zmniejsz promień.");
            return null;
        }
        z.name = block.getName().getString() + " zone " + (GenData.get().zones.size() + 1);
        GenData.addZone(z);
        saveMsg("Auto-strefa \"" + z.name + "\": " + z.dimsText() + ", znaleziono " + found + " bloków.");
        return z;
    }

    public static boolean removeZone(GenData.Zone z) {
        if (GenData.removeZone(z)) {
            saveMsg("Usunięto strefę \"" + z.name + "\".");
            return true;
        }
        return false;
    }

    /** Usuwa strefę, w której leży blok pod celownikiem. */
    public static boolean removeZoneAtLooked() {
        BlockPos p = looked();
        if (p == null || mc().level == null) return false;
        String dim = GeneratorBot.dim(mc());
        for (GenData.Zone z : GenData.zonesFor(dim)) {
            if (z.contains(p)) return removeZone(z);
        }
        GeneratorModule.say("Ten blok nie leży w żadnej strefie.");
        return false;
    }

    public static void clearZones() {
        String dim = GeneratorBot.dim(mc());
        GenData.get().zones.removeIf(z -> dim.equals(z.dim));
        saveMsg("Wyczyszczono strefy w tym wymiarze.");
    }

    public static void saveMsg(String msg) {
        boolean ok = GenData.save();
        GeneratorModule.say(ok ? msg : msg + " (UWAGA: zapis do pliku nie powiódł się)");
    }

    /** Wytrzymałość przedmiotu w ręce w procentach albo -1, gdy brak narzędzia z wytrzymałością. */
    public static int toolPercent(Minecraft mc) {
        if (mc.player == null) return -1;
        var s = mc.player.getMainHandItem();
        if (s.isEmpty() || !s.isDamageableItem()) return -1;
        int max = s.getMaxDamage();
        return max <= 0 ? -1 : Math.max(0, (max - s.getDamageValue()) * 100 / max);
    }
}
