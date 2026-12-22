package genminer.gui;

import genminer.generators.GenActions;
import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

/** Zakładka "Generators": zaznaczanie generatorów i lista z podglądem gotowości. */
public final class GeneratorsPanel extends GuiPanel {
    private static final int ROW_H = 20;
    private int contentH = 300;
    private int scanRadius = 8;
    private long clearConfirmUntil;

    @Override
    public String title() {
        return "Generators";
    }

    @Override
    public void render(Ui ui, int x, int y, int w, int h, MinecraftClient c) {
        boolean inWorld = c.world != null && c.player != null;
        String dim = inWorld ? GeneratorBot.dim(c) : "";
        List<GenData.Entry> list = inWorld ? GenData.forDim(dim) : List.of();
        int off = ui.scrollBegin("gens", x, y, w, h, contentH);
        int cw = w - 8;
        int top = y - off;
        int cy = top + 2;

        section(ui, "Select generators (look at one first)", x + 2, cy);
        cy += 14;
        ui.card(x, cy, cw, 70);
        int ix = x + 10;
        int iw = cw - 20;
        int half = (iw - 8) / 2;
        ui.button("g-add", ix, cy + 8, half, 22, "ADD LOOKED BLOCK", Ui.Style.PRIMARY, inWorld, () -> {
            GenActions.add();
            c.setScreen(null);
        });
        ui.button("g-scan", ix + half + 8, cy + 8, half, 22, "SCAN SAME TYPE", Ui.Style.PRIMARY, inWorld, () -> {
            GenActions.scan(scanRadius);
            c.setScreen(null);
        });
        ui.stepper("g-rad", ix, cy + 40, iw, "Scan radius (blocks)", String.valueOf(scanRadius),
                () -> scanRadius = Math.max(1, scanRadius - 1), () -> scanRadius = Math.min(24, scanRadius + 1));
        cy += 78;

        int ready = 0;
        for (GenData.Entry e : list) if (inWorld && GeneratorBot.isReady(c, e)) ready++;
        section(ui, "Generators here (" + ready + " ready / " + list.size() + ")", x + 2, cy);
        boolean confirming = System.currentTimeMillis() < clearConfirmUntil;
        ui.button("g-clear", x + cw - 118, cy - 5, 118, 16, confirming ? "CONFIRM CLEAR ALL" : "CLEAR ALL",
                confirming ? Ui.Style.DANGER : Ui.Style.GHOST, !list.isEmpty(), () -> {
                    if (System.currentTimeMillis() < clearConfirmUntil) {
                        clearConfirmUntil = 0;
                        GenActions.clear();
                    } else {
                        clearConfirmUntil = System.currentTimeMillis() + 4000;
                    }
                });
        cy += 16;

        if (list.isEmpty()) {
            ui.card(x, cy, cw, 36);
            ui.text("No generators selected in this dimension.", x + 10, cy + 8, Draw.MUTED);
            ui.text("Look at a generator and press ADD LOOKED BLOCK, or use /gen scan <radius>.", x + 10, cy + 20, Draw.MUTED);
            cy += 44;
        } else {
            int listTop = cy;
            int shown = Math.min(list.size(), 1000);
            for (int i = 0; i < shown; i++) {
                int ry = listTop + i * ROW_H;
                if (ry + ROW_H < y || ry > y + h) continue; // tylko widoczne wiersze
                GenData.Entry e = list.get(i);
                boolean isReady = GeneratorBot.isReady(c, e);
                ui.rect(x, ry, cw - 6, ROW_H - 2, 4, Draw.CARD);
                ui.rect(x + 6, ry + 6, 6, 6, 3, isReady ? Draw.ON : Draw.OFF);
                String name = e.blockType().getName().getString();
                ui.text(ui.fit(name, 96), x + 18, ry + 5, Draw.TEXT);
                ui.text(e.x + " " + e.y + " " + e.z, x + 18 + 100, ry + 5, Draw.MUTED);
                ui.textR(isReady ? "READY" : "WAITING", x + cw - 34, ry + 5, isReady ? Draw.ON : Draw.MUTED);
                BlockPos pos = e.pos();
                ui.button("g-rm" + i, x + cw - 26, ry + 2, 16, 14, "x", Ui.Style.GHOST, true,
                        () -> GenActions.remove(pos));
            }
            cy += shown * ROW_H;
            if (list.size() > shown) {
                ui.text("+" + (list.size() - shown) + " more not shown", x + 2, cy + 2, Draw.MUTED);
                cy += 14;
            }
            cy += 4;
        }

        ui.text("Ready = the same block that you selected is back at its position.", x + 2, cy, Draw.MUTED);
        cy += 12;
        ui.text("You break the generators yourself; the bot only walks to them.", x + 2, cy, Draw.MUTED);
        cy += 14;

        contentH = cy - top + 6;
        ui.scrollEnd();
    }
}
