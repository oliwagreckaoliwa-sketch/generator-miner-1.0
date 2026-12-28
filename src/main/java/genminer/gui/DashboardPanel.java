package genminer.gui;

import genminer.generators.GenActions;
import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import genminer.generators.GeneratorModule;
import net.minecraft.client.Minecraft;

/** Dashboard: statusy, liczniki sesji i duży przycisk START / STOP. */
public final class DashboardPanel extends GuiPanel {
    private int contentH = 260;

    @Override
    public String title() {
        return "Dashboard";
    }

    @Override
    public void render(Ui ui, int x, int y, int w, int h, Minecraft c) {
        GenData.Store cfg = GenData.get();
        String dim = c.level == null ? "" : GeneratorBot.dim(c);
        int off = ui.scrollBegin("dash", x, y, w, h, contentH);
        int cw = w - 8;
        int top = y - off;
        int cy = top + 2;

        boolean active = GeneratorBot.isRunning();
        boolean anvil = GenData.hasAnvil(dim);
        int bigW = cw * 62 / 100;
        ui.button("startstop", x, cy, bigW, 30, active ? "STOP" : "START",
                active ? Ui.Style.DANGER : Ui.Style.SUCCESS, true, () -> {
                    if (GeneratorBot.isRunning()) {
                        GeneratorBot.stop(c, "Stop.");
                    } else {
                        GeneratorBot.start(c);
                        if (GeneratorBot.isRunning()) c.gui.setScreen(null);
                    }
                });
        ui.button("repairnow", x + bigW + 8, cy, cw - bigW - 8, 30, "REPAIR NOW", Ui.Style.GHOST,
                active && (anvil || !cfg.repairCommand.isBlank()), () -> {
                    if (GeneratorBot.requestRepair(c)) {
                        GeneratorModule.notifications.info("Repair requested");
                        c.gui.setScreen(null);
                    }
                });
        cy += 40;
        int tw = (cw - 16) / 3;
        ui.button("dash-eat", x, cy, tw, 18, "EAT: " + (cfg.autoEat ? "ON" : "OFF"),
                cfg.autoEat ? Ui.Style.SUCCESS : Ui.Style.GHOST, true, () -> {
                    cfg.autoEat = !cfg.autoEat;
                    GenData.markDirty();
                });
        ui.button("dash-dig", x + tw + 8, cy, tw, 18, "DIG: " + (cfg.autoDig ? "ON" : "OFF"),
                cfg.autoDig ? Ui.Style.SUCCESS : Ui.Style.GHOST, true, () -> {
                    cfg.autoDig = !cfg.autoDig;
                    GenData.markDirty();
                });
        ui.button("dash-fly", x + (tw + 8) * 2, cy, tw, 18, "FLY: " + (cfg.autoFly ? "ON" : "OFF"),
                cfg.autoFly ? Ui.Style.SUCCESS : Ui.Style.GHOST, true, () -> {
                    cfg.autoFly = !cfg.autoFly;
                    GenData.markDirty();
                });
        cy += 26;

        int ready = GeneratorBot.readyCount(c);
        int zoneCount = c.level == null ? 0 : GenData.zonesFor(dim).size();
        int singles = c.level == null ? 0 : GenData.forDim(dim).size();
        int pct = GenActions.toolPercent(c);

        int cols = cw >= 360 ? 3 : 2;
        int gap = 8;
        int cardW = (cw - gap * (cols - 1)) / cols;
        int cardH = 44;

        String[] labels = {"STATUS", "READY BLOCKS", "ANVIL", "CYCLES", "REPAIRS", "TOOL", "SESSION TIME"};
        String[] values = {
                GeneratorBot.statusText(),
                String.valueOf(ready),
                anvil ? "SET" : "NOT SET",
                String.valueOf(ui.num("cycles", GeneratorBot.cycles())),
                String.valueOf(ui.num("repairs", GeneratorBot.repairs())),
                pct >= 0 ? pct + "%" : "NONE",
                time(GeneratorBot.runningMs())};
        String[] subs = {
                GeneratorBot.repairSuspended() ? "Repair suspended - see chat" : "Walks to ready generators",
                zoneCount + " zones, " + singles + " single blocks",
                anvil ? GeneratorBot.fmt(GenData.anvilPos()) : "Look at it, then /gen anvil",
                "generators you broke",
                cfg.repairEnabled ? "Auto repair ON" : "Auto repair OFF",
                pct >= 0 ? "Held item durability" : "No damageable item in hand",
                "since START"};
        int[] colors = {MainScreen.statusColor(), ready > 0 ? Draw.ON : Draw.MUTED, anvil ? Draw.ON : Draw.OFF,
                Draw.TEXT, Draw.TEXT, pct < 0 ? Draw.OFF : pct < 15 ? Draw.WARN : Draw.TEXT, Draw.TEXT};

        for (int i = 0; i < labels.length; i++) {
            int cx = x + (i % cols) * (cardW + gap);
            int ry = cy + (i / cols) * (cardH + gap);
            ui.card(cx, ry, cardW, cardH);
            ui.text(labels[i], cx + 8, ry + 6, Draw.MUTED);
            ui.textScaled(ui.fit(values[i], cardW - 50), cx + 8, ry + 17, colors[i], 1.4f);
            ui.text(ui.fit(subs[i], cardW - 14), cx + 8, ry + 33, Draw.MUTED);
            if (i == 4) {
                ui.toggle("dash-repair", cx + cardW - 36, ry + 6, cfg.repairEnabled, b -> {
                    cfg.repairEnabled = b;
                    dirty();
                });
            }
        }
        int rows = (labels.length + cols - 1) / cols;
        cy += rows * (cardH + gap);

        section(ui, "Quick setup (look at a block first)", x + 2, cy);
        cy += 14;
        int third = (cw - 16) / 3;
        ui.button("q-add", x, cy, third, 22, "AUTO ZONE", Ui.Style.PRIMARY, c.level != null, () -> {
            GenActions.autoZone(8);
            c.gui.setScreen(null);
        });
        ui.button("q-anvil", x + third + 8, cy, third, 22, "SET ANVIL", Ui.Style.PRIMARY, c.level != null, () -> {
            GenActions.setAnvil();
            c.gui.setScreen(null);
        });
        ui.button("q-gens", x + (third + 8) * 2, cy, third, 22, "ZONES >", Ui.Style.GHOST, true,
                () -> c.gui.setScreen(new MainScreen(1)));
        cy += 30;

        ui.text("Shortcuts: G menu | H start / stop | all keys: Options > Controls", x + 2, cy, Draw.MUTED);
        cy += 12;
        ui.text("Chat commands: /gen start | stop | zone auto <r> | anvil | status", x + 2, cy, Draw.MUTED);
        cy += 14;

        contentH = cy - top + 6;
        ui.scrollEnd();
    }
}
