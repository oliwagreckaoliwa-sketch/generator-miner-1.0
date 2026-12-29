package genminer.gui;

import genminer.generators.GenData;
import genminer.generators.GeneratorModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;

/** Zakładka "Settings": ruch, wygląd, HUD i podświetlenia. */
public final class SettingsPanel extends GuiPanel {
    private static final int ROW = 20;
    private int contentH = 420;

    @Override
    public String title() {
        return "Settings";
    }

    @Override
    public void render(Ui ui, int x, int y, int w, int h, Minecraft c) {
        GenData.Store cfg = GenData.get();
        int off = ui.scrollBegin("settings", x, y, w, h, contentH);
        int cw = w - 8;
        int top = y - off;
        int cy = top + 2;
        int ix = x + 10;
        int iw = cw - 20;

        section(ui, "Movement", x + 2, cy);
        cy += 14;
        int rows = 13;
        ui.card(x, cy, cw, rows * ROW + 12);
        int ry = cy + 8;
        stepD(ui, "reach", ix, ry, iw, "Stand within (blocks)", cfg.reach, 0.5, 1.5, 4.5, "%.1f", v -> cfg.reach = v);
        ry += ROW;
        tog(ui, "sprint", ix, ry, iw, "Sprint while walking", cfg.sprint, b -> cfg.sprint = b);
        ry += ROW;
        tog(ui, "face", ix, ry, iw, "Turn camera towards generator", cfg.faceGenerator, b -> cfg.faceGenerator = b);
        ry += ROW;
        stepI(ui, "timeout", ix, ry, iw, "Skip generator after (s)", cfg.waitTimeoutSec, 10, 5, 3600, " s",
                v -> cfg.waitTimeoutSec = v);
        ry += ROW;
        tog(ui, "rej", ix, ry, iw, "Auto rejoin after kick to lobby", cfg.autoRejoin, b -> cfg.autoRejoin = b);
        ry += ROW;
        stepI(ui, "rejw", ix, ry, iw, "Rejoin: wait after warp (s)", cfg.rejoinWaitSec, 1, 1, 60, "", v -> cfg.rejoinWaitSec = v);
        ry += ROW;
        tog(ui, "fly", ix, ry, iw, "Elytra flight (fireworks from inventory)", cfg.autoFly, b -> cfg.autoFly = b);
        ry += ROW;
        stepI(ui, "flyd", ix, ry, iw, "Fly when farther than (blocks)", cfg.flyMinDistance, 8, 10, 400, "",
                v -> cfg.flyMinDistance = v);
        ry += ROW;
        tog(ui, "flyz", ix, ry, iw, "Also fly between zones", cfg.flyBetweenZones, b -> cfg.flyBetweenZones = b);
        ry += ROW;
        tog(ui, "dig", ix, ry, iw, "Auto dig ready blocks", cfg.autoDig, b -> cfg.autoDig = b);
        ry += ROW;
        stepI(ui, "digb", ix, ry, iw, "Dig batch size (blocks)", cfg.digBatch, 1, 1, 9, "", v -> cfg.digBatch = v);
        ry += ROW;
        tog(ui, "eat", ix, ry, iw, "Auto eat golden apple", cfg.autoEat, b -> cfg.autoEat = b);
        ry += ROW;
        stepI(ui, "eatb", ix, ry, iw, "Eat when food at or below", cfg.eatBelow, 1, 1, 19, "",
                v -> cfg.eatBelow = v);
        cy += rows * ROW + 20;

        section(ui, "Display", x + 2, cy);
        cy += 14;
        rows = 10;
        ui.card(x, cy, cw, rows * ROW + 12);
        ry = cy + 8;
        tog(ui, "hl", ix, ry, iw, "Highlight generators in the world", cfg.showHighlights, b -> cfg.showHighlights = b);
        ry += ROW;
        stepI(ui, "hlr", ix, ry, iw, "Highlight range (blocks)", cfg.highlightRange, 8, 8, 128, "",
                v -> cfg.highlightRange = v);
        ry += ROW;
        tog(ui, "hud", ix, ry, iw, "Show HUD", cfg.hudVisible, b -> cfg.hudVisible = b);
        ry += ROW;
        stepD(ui, "hudscale", ix, ry, iw, "HUD scale", cfg.hudScale, 0.1, 0.5, 2.0, "%.1f", v -> cfg.hudScale = v);
        ry += ROW;
        stepD(ui, "hudop", ix, ry, iw, "HUD opacity", cfg.hudOpacity, 0.05, 0.1, 1.0, "%.2f", v -> cfg.hudOpacity = v);
        ry += ROW;
        stepI(ui, "hudx", ix, ry, iw, "HUD position X", cfg.hudX, 10, 0, 4000, "", v -> cfg.hudX = v);
        ry += ROW;
        stepI(ui, "hudy", ix, ry, iw, "HUD position Y", cfg.hudY, 10, 0, 4000, "", v -> cfg.hudY = v);
        ry += ROW;
        tog(ui, "notif", ix, ry, iw, "Notifications", cfg.showNotifications, b -> cfg.showNotifications = b);
        ry += ROW;
        tog(ui, "anim", ix, ry, iw, "UI animations", cfg.animations, b -> cfg.animations = b);
        ry += ROW;
        ui.text("Accent color", ix, ry + 4, Draw.TEXT);
        int bw = 56;
        ui.button("acc0", ix + iw - bw * 2 - 6, ry, bw, 16, "Violet",
                cfg.accentIndex == 0 ? Ui.Style.PRIMARY : Ui.Style.GHOST, true, () -> {
                    cfg.accentIndex = 0;
                    dirty();
                });
        ui.button("acc1", ix + iw - bw, ry, bw, 16, "Blue",
                cfg.accentIndex == 1 ? Ui.Style.PRIMARY : Ui.Style.GHOST, true, () -> {
                    cfg.accentIndex = 1;
                    dirty();
                });
        cy += rows * ROW + 20;

        int half = (cw - 8) / 2;
        ui.button("keys", x, cy, half, 18, "SHORTCUTS (CONTROLS)", Ui.Style.GHOST, true,
                () -> c.gui.setScreen(new KeyBindsScreen(new MainScreen(), c.options)));
        ui.button("savenow", x + half + 8, cy, half, 18, "SAVE NOW", Ui.Style.PRIMARY, true, () -> {
            cfg.sanitize();
            boolean ok = GenData.save();
            if (ok) GeneratorModule.notifications.success("SETTINGS SAVED");
            else GeneratorModule.notifications.error("SAVE FAILED (see log)");
        });
        cy += 28;

        ui.text("All shortcuts: Options > Controls > Generator Miner.", x + 2, cy, Draw.MUTED);
        cy += 12;
        ui.text("Config: config/generator-miner.json", x + 2, cy, Draw.MUTED);
        cy += 14;

        contentH = cy - top + 6;
        ui.scrollEnd();
    }
}
