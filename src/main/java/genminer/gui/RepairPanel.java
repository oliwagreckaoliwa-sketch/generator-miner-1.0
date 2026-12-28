package genminer.gui;

import genminer.generators.GenActions;
import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import genminer.generators.GeneratorModule;
import net.minecraft.client.MinecraftClient;

/** Zakładka "Auto Repair": kowadło, progi naprawy i dopasowanie przycisku w menu serwera. */
public final class RepairPanel extends GuiPanel {
    private static final int ROW = 20;
    private int contentH = 320;

    @Override
    public String title() {
        return "Auto Repair";
    }

    @Override
    public void render(Ui ui, int x, int y, int w, int h, MinecraftClient c) {
        GenData.Store cfg = GenData.get();
        boolean inWorld = c.world != null && c.player != null;
        String dim = inWorld ? GeneratorBot.dim(c) : "";
        boolean anvil = GenData.hasAnvil(dim);
        int off = ui.scrollBegin("repair", x, y, w, h, contentH);
        int cw = w - 8;
        int top = y - off;
        int cy = top + 2;
        int ix = x + 10;
        int iw = cw - 20;

        // --- kowadło ---
        section(ui, "Anvil", x + 2, cy);
        cy += 14;
        ui.card(x, cy, cw, 56);
        ui.text("Position", ix, cy + 9, Draw.MUTED);
        ui.text(anvil ? GeneratorBot.fmt(GenData.anvilPos()) : "NOT SET", ix + 50, cy + 9, anvil ? Draw.ON : Draw.OFF);
        int pct = GenActions.toolPercent(c);
        ui.text("Held tool", ix, cy + 22, Draw.MUTED);
        ui.text(pct >= 0 ? pct + "% durability" : "no damageable item", ix + 50, cy + 22,
                pct < 0 ? Draw.OFF : pct < 15 ? Draw.WARN : Draw.TEXT);
        int half = (iw - 8) / 2;
        ui.button("r-anvil", ix, cy + 34, half, 16, "SET ANVIL (LOOKED)", Ui.Style.PRIMARY, inWorld, () -> {
            GenActions.setAnvil();
            c.setScreen(null);
        });
        ui.button("r-test", ix + half + 8, cy + 34, half, 16, "REPAIR NOW", Ui.Style.GHOST,
                GeneratorBot.isRunning() && (anvil || !cfg.repairCommand.isBlank()), () -> {
                    if (GeneratorBot.requestRepair(c)) c.setScreen(null);
                });
        cy += 64;

        // --- komenda naprawy ---
        section(ui, "Repair command (instead of anvil)", x + 2, cy);
        cy += 14;
        ui.card(x, cy, cw, 62);
        int cry = cy + 8;
        ui.text("Current: " + (cfg.repairCommand.isBlank() ? "none (anvil is used)" : ui.fit(cfg.repairCommand, iw - 50)),
                ix, cry, cfg.repairCommand.isBlank() ? Draw.MUTED : Draw.ON);
        cry += 14;
        int cbtnW = 44;
        ui.textField("rcmd", ix, cry, iw - cbtnW * 2 - 12, "/repair");
        Runnable applyCmd = () -> {
            String t = ui.fieldText("rcmd").trim();
            if (!t.isEmpty()) {
                cfg.repairCommand = t;
                ui.clearField("rcmd");
                dirty();
                GeneratorModule.notifications.success("Repair command set: " + t);
            }
        };
        ui.button("rcmd-set", ix + iw - cbtnW * 2 - 6, cry, cbtnW, 16, "SET", Ui.Style.PRIMARY, true, applyCmd);
        ui.button("rcmd-clr", ix + iw - cbtnW, cry, cbtnW, 16, "CLEAR", Ui.Style.GHOST, !cfg.repairCommand.isBlank(), () -> {
            cfg.repairCommand = "";
            dirty();
        });
        if (ui.enterPressed("rcmd")) applyCmd.run();
        cry += 22;
        ui.text("Sent as a chat command; if it opens a menu, the keyword/slot below is clicked.", ix, cry, Draw.MUTED);
        cy += 70;

        // --- progi ---
        section(ui, "When to repair", x + 2, cy);
        cy += 14;
        int rows = 4;
        ui.card(x, cy, cw, rows * ROW + 12);
        int ry = cy + 8;
        tog(ui, "r-on", ix, ry, iw, "Auto repair enabled", cfg.repairEnabled, b -> cfg.repairEnabled = b);
        ry += ROW;
        int pctThreshold = (int) Math.round(cfg.repairThreshold * 100);
        stepI(ui, "r-pct", ix, ry, iw, "Repair below durability", pctThreshold, 1, 1, 90, " %",
                v -> cfg.repairThreshold = v / 100.0);
        ry += ROW;
        stepI(ui, "r-min", ix, ry, iw, "...or when uses left <=", cfg.minDurability, 5, 0, 500, "",
                v -> cfg.minDurability = v);
        ry += ROW;
        stepI(ui, "r-delay", ix, ry, iw, "Wait after opening menu (ticks)", cfg.menuDelayTicks, 2, 0, 100, "",
                v -> cfg.menuDelayTicks = v);
        cy += rows * ROW + 20;

        // --- przycisk w menu serwera ---
        section(ui, "Server repair menu", x + 2, cy);
        cy += 14;
        ui.card(x, cy, cw, 96);
        ry = cy + 8;
        ui.text("Button keyword(s), comma separated:", ix, ry, Draw.MUTED);
        ry += 12;
        int btnW = 44;
        ui.textField("kw", ix, ry, iw - btnW - 6, cfg.repairKeyword);
        Runnable applyKeyword = () -> {
            String t = ui.fieldText("kw").trim();
            if (!t.isEmpty()) {
                cfg.repairKeyword = t;
                ui.clearField("kw");
                dirty();
                GeneratorModule.notifications.success("Keyword set: " + t);
            }
        };
        ui.button("kw-set", ix + iw - btnW, ry, btnW, 16, "SET", Ui.Style.PRIMARY, true, applyKeyword);
        if (ui.enterPressed("kw")) applyKeyword.run();
        ry += 22;
        stepI(ui, "r-slot", ix, ry, iw, "Fallback slot number (-1 = none)", cfg.repairSlot, 1, -1, 200, "",
                v -> cfg.repairSlot = v);
        ry += ROW;
        ui.text("Keyword is matched in the item name and lore of the menu.", ix, ry, Draw.MUTED);
        cy += 104;

        ui.text("If the button is not found, the bot lists menu slots in chat -", x + 2, cy, Draw.MUTED);
        cy += 12;
        ui.text("then set the fallback slot above (the number before '=').", x + 2, cy, Draw.MUTED);
        cy += 14;

        contentH = cy - top + 6;
        ui.scrollEnd();
    }
}
