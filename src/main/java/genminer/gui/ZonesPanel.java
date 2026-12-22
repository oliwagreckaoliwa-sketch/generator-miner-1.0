package genminer.gui;

import genminer.generators.GenActions;
import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import genminer.generators.Zones;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

/** Zakładka "Zones": zaznaczanie miejsc z generatorami (strefy) zamiast pojedynczych bloków. */
public final class ZonesPanel extends GuiPanel {
    private static final int ROW_H = 22;
    private int contentH = 380;
    private int autoRadius = 8;

    @Override
    public String title() {
        return "Zones";
    }

    @Override
    public void render(Ui ui, int x, int y, int w, int h, MinecraftClient c) {
        boolean inWorld = c.world != null && c.player != null;
        String dim = inWorld ? GeneratorBot.dim(c) : "";
        List<GenData.Zone> zones = inWorld ? GenData.zonesFor(dim) : List.of();
        int off = ui.scrollBegin("zones", x, y, w, h, contentH);
        int cw = w - 8;
        int top = y - off;
        int cy = top + 2;
        int ix = x + 10;
        int iw = cw - 20;
        int half = (iw - 8) / 2;

        // --- auto strefa ---
        section(ui, "Auto zone (look at one generator block)", x + 2, cy);
        cy += 14;
        ui.card(x, cy, cw, 66);
        ui.button("z-auto", ix, cy + 8, iw, 22, "AUTO ZONE (SAME BLOCKS AROUND)", Ui.Style.PRIMARY, inWorld, () -> {
            GenActions.autoZone(autoRadius);
            c.setScreen(null);
        });
        ui.stepper("z-rad", ix, cy + 40, iw, "Search radius (blocks)", String.valueOf(autoRadius),
                () -> autoRadius = Math.max(1, autoRadius - 1), () -> autoRadius = Math.min(24, autoRadius + 1));
        cy += 74;

        // --- ręczna strefa ---
        section(ui, "Manual zone (two corners)", x + 2, cy);
        cy += 14;
        ui.card(x, cy, cw, 118);
        BlockPos c1 = GenActions.corner(1);
        BlockPos c2 = GenActions.corner(2);
        ui.button("z-c1", ix, cy + 8, half, 18, "CORNER 1", Ui.Style.GHOST, inWorld, () -> GenActions.setCorner(1));
        ui.button("z-c2", ix + half + 8, cy + 8, half, 18, "CORNER 2", Ui.Style.GHOST, inWorld, () -> GenActions.setCorner(2));
        ui.text(c1 == null ? "not set" : GeneratorBot.fmt(c1), ix, cy + 30, c1 == null ? Draw.MUTED : Draw.ON);
        ui.text(c2 == null ? "not set" : GeneratorBot.fmt(c2), ix + half + 8, cy + 30, c2 == null ? Draw.MUTED : Draw.ON);

        List<String> types = GenActions.pendingTypes();
        String filter = types.isEmpty() ? "ANY BLOCK" : types.size() + " type(s): " + String.join(", ", types);
        ui.text("Filter: " + ui.fit(filter, iw - 44), ix, cy + 44, types.isEmpty() ? Draw.MUTED : Draw.TEXT);
        ui.button("z-type", ix, cy + 58, half, 18, "ADD TYPE (LOOKED)", Ui.Style.GHOST, inWorld, () -> GenActions.addPendingType());
        ui.button("z-clr", ix + half + 8, cy + 58, half, 18, "CLEAR TYPES", Ui.Style.GHOST, !types.isEmpty(), GenActions::clearPendingTypes);
        ui.button("z-create", ix, cy + 86, iw, 22, "CREATE ZONE", Ui.Style.SUCCESS, c1 != null && c2 != null, () -> {
            GenActions.createZone(null);
        });
        cy += 126;

        // --- lista stref ---
        int readyAll = inWorld ? Zones.readyTotal(dim) : 0;
        section(ui, "Zones here (" + zones.size() + ", " + readyAll + " blocks ready)", x + 2, cy);
        cy += 16;
        if (zones.isEmpty()) {
            ui.card(x, cy, cw, 36);
            ui.text("No zones in this dimension.", x + 10, cy + 8, Draw.MUTED);
            ui.text("Use AUTO ZONE, or set two corners and CREATE ZONE.", x + 10, cy + 20, Draw.MUTED);
            cy += 44;
        } else {
            for (int i = 0; i < zones.size(); i++) {
                GenData.Zone z = zones.get(i);
                int ry = cy + i * ROW_H;
                if (ry + ROW_H < y || ry > y + h) continue;
                int ready = Zones.ready(z).size();
                ui.rect(x, ry, cw - 6, ROW_H - 2, 4, Draw.CARD);
                ui.rect(x + 6, ry + 7, 6, 6, 3, ready > 0 ? Draw.ON : Draw.OFF);
                ui.text(ui.fit(z.name, 92), x + 18, ry + 6, Draw.TEXT);
                ui.text(z.dimsText(), x + 18 + 96, ry + 6, Draw.MUTED);
                ui.text(ui.fit(z.typeLabel(), 70), x + 18 + 150, ry + 6, Draw.MUTED);
                ui.textR(ready + " ready", x + cw - 34, ry + 6, ready > 0 ? Draw.ON : Draw.MUTED);
                ui.button("z-rm" + i, x + cw - 26, ry + 3, 16, 14, "x", Ui.Style.GHOST, true,
                        () -> GenActions.removeZone(z));
            }
            cy += zones.size() * ROW_H + 4;
        }

        ui.text("A block is ready when it matches the zone filter and is solid, breakable.", x + 2, cy, Draw.MUTED);
        cy += 12;
        ui.text("You break blocks yourself; the bot walks within reach of the nearest ready one.", x + 2, cy, Draw.MUTED);
        cy += 12;
        ui.text("Commands: /gen zone pos1 | pos2 | type | create | auto <r> | list | remove", x + 2, cy, Draw.MUTED);
        cy += 14;

        contentH = cy - top + 6;
        ui.scrollEnd();
    }
}
