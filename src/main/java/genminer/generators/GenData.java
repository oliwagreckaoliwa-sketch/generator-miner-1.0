package genminer.generators;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Dane modułu: zaznaczone generatory, kowadło i ustawienia. Zapis do config/generator-miner.json. */
public final class GenData {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("generator-miner.json");
    }

    public static final class Entry {
        public int x, y, z;
        public String block;
        public String dim;
        private transient Block cached;

        public BlockPos pos() {
            return new BlockPos(x, y, z);
        }

        public Block blockType() {
            if (cached == null) {
                Identifier id = block == null ? null : Identifier.tryParse(block);
                cached = id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.getValue(id);
            }
            return cached;
        }
    }

    /** Strefa (miejsce generatorów): prostopadłościan + opcjonalny filtr typów bloków (pusty = każdy blok). */
    public static final class Zone {
        public String name;
        public String dim;
        public int x1, y1, z1, x2, y2, z2;      // x1<=x2, y1<=y2, z1<=z2
        public List<String> types = new ArrayList<>();
        private transient Set<Block> blocks;
        private transient boolean built;

        public long volume() {
            return (long) (x2 - x1 + 1) * (y2 - y1 + 1) * (z2 - z1 + 1);
        }

        public String dimsText() {
            return (x2 - x1 + 1) + "x" + (y2 - y1 + 1) + "x" + (z2 - z1 + 1);
        }

        public boolean contains(BlockPos p) {
            return p.getX() >= x1 && p.getX() <= x2 && p.getY() >= y1 && p.getY() <= y2
                    && p.getZ() >= z1 && p.getZ() <= z2;
        }

        public void normalize() {
            int t;
            if (x1 > x2) { t = x1; x1 = x2; x2 = t; }
            if (y1 > y2) { t = y1; y1 = y2; y2 = t; }
            if (z1 > z2) { t = z1; z1 = z2; z2 = t; }
            if (types == null) types = new ArrayList<>();
            built = false;
        }

        /** Zbiór dozwolonych bloków albo null, gdy strefa przyjmuje każdy blok. */
        public Set<Block> blockSet() {
            if (!built) {
                built = true;
                if (types == null || types.isEmpty()) {
                    blocks = null;
                } else {
                    Set<Block> set = new HashSet<>();
                    for (String t : types) {
                        Identifier id = Identifier.tryParse(t);
                        if (id != null) {
                            Block b = BuiltInRegistries.BLOCK.getValue(id);
                            if (b != Blocks.AIR) set.add(b);
                        }
                    }
                    blocks = set.isEmpty() ? null : set;
                }
            }
            return blocks;
        }

        public String typeLabel() {
            if (types == null || types.isEmpty()) return "ANY BLOCK";
            Identifier id = Identifier.tryParse(types.get(0));
            String first = id == null ? types.get(0) : BuiltInRegistries.BLOCK.getValue(id).getName().getString();
            return types.size() == 1 ? first : first + " +" + (types.size() - 1);
        }
    }

    public static final class Store {
        public List<Entry> generators = new ArrayList<>();
        public List<Zone> zones = new ArrayList<>();
        public Integer anvilX, anvilY, anvilZ;
        public String anvilDim;

        // ustawienia
        public double reach = 3.5;            // jak blisko generatora stajemy (w blokach)
        public double repairThreshold = 0.10; // naprawa gdy zostało <= 10% wytrzymałości
        public int minDurability = 15;        // albo gdy zostało <= tyle użyć
        public String repairKeyword = "napraw,repair"; // słowa szukane w nazwie/opisie przedmiotu-przycisku
        public int repairSlot = -1;           // slot awaryjny gdy słowo nie pasuje (-1 = brak)
        public int menuDelayTicks = 12;       // czekanie po otwarciu menu na synchronizację
        public int waitTimeoutSec = 90;       // ile czekać przy generatorze, zanim go pominiemy
        public boolean sprint = true;
        public boolean faceGenerator = false; // czy obracać kamerę w stronę generatora
        public boolean repairEnabled = true;
        public String repairCommand = "";     // komenda serwera naprawiająca (np. /repair); pusta = kowadło
        public boolean autoRejoin = false;     // po wyrzuceniu do lobby: kompas -> menu -> warp -> wznów
        public String rejoinMenu = "boxpvp-practice"; // tekst slotu w menu kompasu
        public String rejoinCommand = "warp bezpieczna"; // komenda po wejściu (bez /)
        public int rejoinWaitSec = 5;          // ile sekund czekać po komendzie przed wznowieniem
        public boolean autoFly = false;       // lot elytrą z fajerwerkami do odległych generatorów
        public int flyMinDistance = 48;       // lataj gdy cel dalej niż tyle bloków
        public boolean flyBetweenZones = true; // lataj też między strefami (cel w innej strefie niż stoisz)
        public boolean autoDig = false;       // bot sam kopie gotowe bloki
        public int digBatch = 3;              // ile bloków kopie w jednej partii
        public boolean autoEat = true;         // zjedz złote jabłko gdy głód spadnie do progu
        public int eatBelow = 2;               // próg głodu (punkty jedzenia, 20 = pełny)

        // wygląd i HUD
        public int accentIndex = 0;           // 0 = fiolet, 1 = niebieski
        public boolean animations = true;
        public boolean showNotifications = true;
        public double notificationSeconds = 3.0;
        public boolean showHighlights = true;
        public int highlightRange = 48;
        public boolean hudVisible = true;
        public int hudX = 6;
        public int hudY = 6;
        public double hudScale = 1.0;
        public double hudOpacity = 0.75;

        public void sanitize() {
            if (generators == null) generators = new ArrayList<>();
            if (zones == null) zones = new ArrayList<>();
            for (Zone z : zones) z.normalize();
            reach = clamp(reach, 1.5, 4.5);
            repairThreshold = clamp(repairThreshold, 0.01, 0.9);
            minDurability = (int) clamp(minDurability, 0, 5000);
            menuDelayTicks = (int) clamp(menuDelayTicks, 0, 100);
            waitTimeoutSec = (int) clamp(waitTimeoutSec, 5, 3600);
            eatBelow = (int) clamp(eatBelow, 1, 19);
            digBatch = (int) clamp(digBatch, 1, 9);
            flyMinDistance = (int) clamp(flyMinDistance, 10, 400);
            rejoinWaitSec = (int) clamp(rejoinWaitSec, 1, 60);
            if (rejoinMenu == null) rejoinMenu = "boxpvp-practice";
            if (rejoinCommand == null) rejoinCommand = "warp bezpieczna";
            if (repairCommand == null) repairCommand = "";
            accentIndex = (int) clamp(accentIndex, 0, 1);
            notificationSeconds = clamp(notificationSeconds, 1.0, 8.0);
            highlightRange = (int) clamp(highlightRange, 8, 128);
            hudX = (int) clamp(hudX, 0, 4000);
            hudY = (int) clamp(hudY, 0, 4000);
            hudScale = clamp(hudScale, 0.5, 2.0);
            hudOpacity = clamp(hudOpacity, 0.1, 1.0);
        }

        private static double clamp(double v, double lo, double hi) {
            return Math.max(lo, Math.min(hi, v));
        }
    }

    private static Store store = new Store();

    public static Store get() {
        return store;
    }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) return;
        try {
            String json = Files.readString(f, StandardCharsets.UTF_8);
            Store s = GSON.fromJson(json, Store.class);
            if (s != null) {
                s.sanitize();
                store = s;
            }
        } catch (Exception e) {
            System.err.println("[AutoMiner/Gen] Nie udało się wczytać " + f + ": " + e);
        }
    }

    private static boolean dirty;
    private static long lastSaveMs;

    public static void markDirty() {
        dirty = true;
    }

    /** Wołane co tick: zapisuje zmiany najwyżej raz na 2 sekundy. */
    public static void tick() {
        if (dirty && System.currentTimeMillis() - lastSaveMs > 2000) save();
    }

    /** @return true tylko gdy zapis się powiódł. */
    public static boolean save() {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(store), StandardCharsets.UTF_8);
            dirty = false;
            lastSaveMs = System.currentTimeMillis();
            return true;
        } catch (IOException e) {
            System.err.println("[AutoMiner/Gen] Błąd zapisu: " + e);
            return false;
        }
    }

    public static List<Entry> forDim(String dim) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : store.generators) {
            if (dim.equals(e.dim)) out.add(e);
        }
        return out;
    }

    public static Entry find(String dim, BlockPos pos) {
        for (Entry e : store.generators) {
            if (dim.equals(e.dim) && e.x == pos.getX() && e.y == pos.getY() && e.z == pos.getZ()) return e;
        }
        return null;
    }

    /** @return false jeśli już był zaznaczony. */
    public static boolean add(String dim, BlockPos pos, Block block) {
        if (find(dim, pos) != null) return false;
        Entry e = new Entry();
        e.x = pos.getX();
        e.y = pos.getY();
        e.z = pos.getZ();
        e.dim = dim;
        e.block = BuiltInRegistries.BLOCK.getKey(block).toString();
        store.generators.add(e);
        return true;
    }

    public static boolean remove(String dim, BlockPos pos) {
        Entry e = find(dim, pos);
        return e != null && store.generators.remove(e);
    }

    /** Tymczasowy wpis (nie zapisywany) dla bloku ze strefy. */
    public static Entry synthetic(String dim, BlockPos pos, Block block) {
        Entry e = new Entry();
        e.x = pos.getX();
        e.y = pos.getY();
        e.z = pos.getZ();
        e.dim = dim;
        e.block = BuiltInRegistries.BLOCK.getKey(block).toString();
        return e;
    }

    public static List<Zone> zonesFor(String dim) {
        List<Zone> out = new ArrayList<>();
        for (Zone z : store.zones) {
            if (dim.equals(z.dim)) out.add(z);
        }
        return out;
    }

    public static void addZone(Zone z) {
        z.normalize();
        store.zones.add(z);
    }

    public static boolean removeZone(Zone z) {
        return store.zones.remove(z);
    }

    public static boolean hasAnvil(String dim) {
        return store.anvilX != null && store.anvilY != null && store.anvilZ != null && dim.equals(store.anvilDim);
    }

    public static BlockPos anvilPos() {
        return new BlockPos(store.anvilX, store.anvilY, store.anvilZ);
    }

    public static void setAnvil(String dim, BlockPos pos) {
        store.anvilX = pos.getX();
        store.anvilY = pos.getY();
        store.anvilZ = pos.getZ();
        store.anvilDim = dim;
    }
}
