package autominer.generators;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/** Komendy klienckie /gen ... (wygodne na telefonie - nie wymagają klawiszy). */
public final class GenCommands {
    private GenCommands() {}

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> d) {
        d.register(literal("gen")
                .then(literal("start").executes(c -> { GeneratorBot.start(mc()); return 1; }))
                .then(literal("stop").executes(c -> { GeneratorBot.stop(mc(), "Stop."); return 1; }))
                .then(literal("toggle").executes(c -> { GeneratorBot.toggle(mc()); return 1; }))
                .then(literal("add").executes(c -> add()))
                .then(literal("remove").executes(c -> remove()))
                .then(literal("scan").then(argument("radius", IntegerArgumentType.integer(1, 24))
                        .executes(c -> scan(IntegerArgumentType.getInteger(c, "radius")))))
                .then(literal("clear").executes(c -> clear()))
                .then(literal("anvil").executes(c -> anvil()))
                .then(literal("list").executes(c -> list()))
                .then(literal("status").executes(c -> list()))
                .then(literal("set")
                        .then(dbl("reach", 1.5, 4.5, v -> GenData.get().reach = v))
                        .then(dbl("threshold", 0.01, 0.9, v -> GenData.get().repairThreshold = v))
                        .then(num("mindurability", 0, 5000, v -> GenData.get().minDurability = v))
                        .then(num("slot", -1, 200, v -> GenData.get().repairSlot = v))
                        .then(num("delay", 0, 100, v -> GenData.get().menuDelayTicks = v))
                        .then(num("timeout", 5, 3600, v -> GenData.get().waitTimeoutSec = v))
                        .then(bool("sprint", v -> GenData.get().sprint = v))
                        .then(bool("face", v -> GenData.get().faceGenerator = v))
                        .then(bool("repair", v -> GenData.get().repairEnabled = v))
                        .then(literal("keyword").then(argument("v", StringArgumentType.greedyString())
                                .executes(c -> {
                                    GenData.get().repairKeyword = StringArgumentType.getString(c, "v");
                                    return done("keyword");
                                })))));
    }

    // ------------------------------------------------------------------ pomocnicze

    private static int done(String name) {
        boolean ok = GenData.save();
        GeneratorModule.say(ok ? "Ustawiono: " + name : "Ustawiono " + name + ", ale ZAPIS DO PLIKU NIE POWIÓDŁ SIĘ.");
        return 1;
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> dbl(String name, double min, double max, DoubleConsumer set) {
        return literal(name).then(argument("v", DoubleArgumentType.doubleArg(min, max)).executes(c -> {
            set.accept(DoubleArgumentType.getDouble(c, "v"));
            return done(name);
        }));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> num(String name, int min, int max, IntConsumer set) {
        return literal(name).then(argument("v", IntegerArgumentType.integer(min, max)).executes(c -> {
            set.accept(IntegerArgumentType.getInteger(c, "v"));
            return done(name);
        }));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> bool(String name, Consumer<Boolean> set) {
        return literal(name).then(argument("v", BoolArgumentType.bool()).executes(c -> {
            set.accept(BoolArgumentType.getBool(c, "v"));
            return done(name);
        }));
    }

    private static BlockPos looked() {
        HitResult h = mc().crosshairTarget;
        if (h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK) return b.getBlockPos();
        GeneratorModule.say("Patrz na blok (celownik na bloku w zasięgu).");
        return null;
    }

    private static int add() {
        BlockPos p = looked();
        if (p == null) return 0;
        MinecraftClient mc = mc();
        Block b = mc.world.getBlockState(p).getBlock();
        String dim = GeneratorBot.dim(mc);
        if (!GenData.add(dim, p, b)) {
            GeneratorModule.say("Ten blok już jest zaznaczony.");
            return 0;
        }
        saveMsg("Dodano generator " + GeneratorBot.fmt(p) + " (" + Registries.BLOCK.getId(b) + "). Razem: "
                + GenData.forDim(dim).size());
        return 1;
    }

    private static int remove() {
        BlockPos p = looked();
        if (p == null) return 0;
        String dim = GeneratorBot.dim(mc());
        if (GenData.remove(dim, p)) saveMsg("Usunięto generator " + GeneratorBot.fmt(p));
        else GeneratorModule.say("Ten blok nie był zaznaczony.");
        return 1;
    }

    /** Zaznacza wszystkie bloki tego samego typu co blok pod celownikiem w promieniu wokół gracza. */
    private static int scan(int r) {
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
        return 1;
    }

    private static int clear() {
        String dim = GeneratorBot.dim(mc());
        GenData.get().generators.removeIf(e -> dim.equals(e.dim));
        saveMsg("Wyczyszczono generatory w tym wymiarze.");
        return 1;
    }

    private static int anvil() {
        BlockPos p = looked();
        if (p == null) return 0;
        GenData.setAnvil(GeneratorBot.dim(mc()), p);
        saveMsg("Kowadło ustawione: " + GeneratorBot.fmt(p));
        return 1;
    }

    private static int list() {
        MinecraftClient mc = mc();
        String dim = GeneratorBot.dim(mc);
        int total = 0, ready = 0;
        for (GenData.Entry e : GenData.forDim(dim)) {
            total++;
            if (GeneratorBot.isReady(mc, e)) ready++;
        }
        GenData.Store s = GenData.get();
        GeneratorModule.say("Stan: " + GeneratorBot.state() + " | generatory " + ready + "/" + total + " gotowe | kowadło: "
                + (GenData.hasAnvil(dim) ? GeneratorBot.fmt(GenData.anvilPos()) : "brak"));
        GeneratorModule.say("reach=" + s.reach + " threshold=" + s.repairThreshold + " minDur=" + s.minDurability
                + " keyword=\"" + s.repairKeyword + "\" slot=" + s.repairSlot + " delay=" + s.menuDelayTicks
                + " timeout=" + s.waitTimeoutSec + " sprint=" + s.sprint + " face=" + s.faceGenerator
                + " repair=" + s.repairEnabled);
        return 1;
    }

    private static void saveMsg(String msg) {
        boolean ok = GenData.save();
        GeneratorModule.say(ok ? msg : msg + " (UWAGA: zapis do pliku nie powiódł się)");
    }
}
