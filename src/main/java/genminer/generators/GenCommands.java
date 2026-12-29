package genminer.generators;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.MinecraftClient;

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
                .then(literal("zone")
                        .then(literal("pos1").executes(c -> GenActions.setCorner(1) ? 1 : 0))
                        .then(literal("pos2").executes(c -> GenActions.setCorner(2) ? 1 : 0))
                        .then(literal("type").executes(c -> GenActions.addPendingType() ? 1 : 0))
                        .then(literal("types").then(literal("clear").executes(c -> {
                            GenActions.clearPendingTypes();
                            return 1;
                        })))
                        .then(literal("auto").then(argument("radius", IntegerArgumentType.integer(1, 24))
                                .executes(c -> GenActions.autoZone(IntegerArgumentType.getInteger(c, "radius")) != null ? 1 : 0)))
                        .then(literal("list").executes(c -> zoneList()))
                        .then(literal("remove")
                                .executes(c -> GenActions.removeZoneAtLooked() ? 1 : 0)
                                .then(argument("index", IntegerArgumentType.integer(1))
                                        .executes(c -> zoneRemove(IntegerArgumentType.getInteger(c, "index")))))
                        .then(literal("clear").executes(c -> {
                            GenActions.clearZones();
                            return 1;
                        })))
                .then(literal("add").executes(c -> add()))
                .then(literal("remove").executes(c -> remove()))
                .then(literal("scan").then(argument("radius", IntegerArgumentType.integer(1, 24))
                        .executes(c -> scan(IntegerArgumentType.getInteger(c, "radius")))))
                .then(literal("clear").executes(c -> clear()))
                .then(literal("anvil").executes(c -> anvil()))
                .then(literal("list").executes(c -> list()))
                .then(literal("status").executes(c -> list()))
                .then(literal("eat")
                        .executes(c -> toggleFlag("Auto eat", () -> GenData.get().autoEat = !GenData.get().autoEat, () -> GenData.get().autoEat))
                        .then(argument("v", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> {
                            GenData.get().autoEat = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "v");
                            return done("auto eat = " + GenData.get().autoEat);
                        })))
                .then(literal("rejoin")
                        .executes(c -> toggleFlag("Auto rejoin", () -> GenData.get().autoRejoin = !GenData.get().autoRejoin, () -> GenData.get().autoRejoin))
                        .then(literal("now").executes(c -> {
                            AutoRejoin.begin(net.minecraft.client.MinecraftClient.getInstance(), true);
                            return 1;
                        }))
                        .then(argument("v", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> {
                            GenData.get().autoRejoin = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "v");
                            return done("auto rejoin = " + GenData.get().autoRejoin);
                        })))
                .then(literal("fly")
                        .executes(c -> toggleFlag("Elytra flight", () -> GenData.get().autoFly = !GenData.get().autoFly, () -> GenData.get().autoFly))
                        .then(argument("v", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> {
                            GenData.get().autoFly = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "v");
                            return done("elytra flight = " + GenData.get().autoFly);
                        })))
                .then(literal("dig")
                        .executes(c -> toggleFlag("Auto dig", () -> GenData.get().autoDig = !GenData.get().autoDig, () -> GenData.get().autoDig))
                        .then(argument("v", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> {
                            GenData.get().autoDig = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "v");
                            return done("auto dig = " + GenData.get().autoDig);
                        })))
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
                        .then(num("digbatch", 1, 9, v -> GenData.get().digBatch = v))
                        .then(num("flydist", 10, 400, v -> GenData.get().flyMinDistance = v))
                        .then(num("rejoinwait", 1, 60, v -> GenData.get().rejoinWaitSec = v))
                        .then(literal("rejoinmenu").then(argument("v", StringArgumentType.greedyString()).executes(c -> {
                            GenData.get().rejoinMenu = StringArgumentType.getString(c, "v").trim();
                            return done("rejoinmenu = " + GenData.get().rejoinMenu);
                        })))
                        .then(literal("rejoincmd").then(argument("v", StringArgumentType.greedyString()).executes(c -> {
                            GenData.get().rejoinCommand = StringArgumentType.getString(c, "v").trim();
                            return done("rejoincmd = " + GenData.get().rejoinCommand);
                        })))
                        .then(bool("flyzones", v -> GenData.get().flyBetweenZones = v))
                        .then(literal("repaircmd")
                                .then(literal("clear").executes(c -> {
                                    GenData.get().repairCommand = "";
                                    return done("repaircmd (wyczyszczona - naprawa przy kowadle)");
                                }))
                                .then(argument("v", StringArgumentType.greedyString()).executes(c -> {
                                    GenData.get().repairCommand = StringArgumentType.getString(c, "v").trim();
                                    return done("repaircmd = " + GenData.get().repairCommand);
                                })))
                        .then(literal("keyword").then(argument("v", StringArgumentType.greedyString())
                                .executes(c -> {
                                    GenData.get().repairKeyword = StringArgumentType.getString(c, "v");
                                    return done("keyword");
                                })))));
    }

    // ------------------------------------------------------------------ pomocnicze

    private static int toggleFlag(String label, Runnable flip, java.util.function.BooleanSupplier now) {
        flip.run();
        return done(label + (now.getAsBoolean() ? " ON" : " OFF"));
    }

    private static int done(String name) {
        GenData.get().sanitize();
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

    private static int add() {
        return GenActions.add() ? 1 : 0;
    }

    private static int remove() {
        return GenActions.remove() ? 1 : 0;
    }

    private static int scan(int r) {
        return GenActions.scan(r) > 0 ? 1 : 0;
    }

    private static int clear() {
        GenActions.clear();
        return 1;
    }

    private static int anvil() {
        return GenActions.setAnvil() ? 1 : 0;
    }

    private static int zoneList() {
        MinecraftClient mc = mc();
        java.util.List<GenData.Zone> zs = GenData.zonesFor(GeneratorBot.dim(mc));
        if (zs.isEmpty()) {
            GeneratorModule.say("Brak stref. Użyj /gen zone pos1, pos2 (drugi róg tworzy strefę) albo /gen zone auto <promień>.");
            return 1;
        }
        int i = 1;
        for (GenData.Zone z : zs) {
            GeneratorModule.say(i++ + ". " + z.name + " | " + z.dimsText() + " | " + z.typeLabel()
                    + " | gotowe: " + Zones.readyCount(z));
        }
        return 1;
    }

    private static int zoneRemove(int index) {
        java.util.List<GenData.Zone> zs = GenData.zonesFor(GeneratorBot.dim(mc()));
        if (index < 1 || index > zs.size()) {
            GeneratorModule.say("Nie ma strefy o numerze " + index + " (/gen zone list).");
            return 0;
        }
        return GenActions.removeZone(zs.get(index - 1)) ? 1 : 0;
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
}
