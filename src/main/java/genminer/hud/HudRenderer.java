package genminer.hud;

import genminer.generators.GenData;
import genminer.generators.GeneratorModule;
import genminer.gui.Draw;
import genminer.gui.MainScreen;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Rysuje HUD i powiadomienia podczas normalnej gry. */
public final class HudRenderer {
    private static final int PAD = 5;
    private static final int LINE_H = 10;

    private HudRenderer() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("genminer", "hud"), (ctx, tickCounter) -> {
            Minecraft c = Minecraft.getInstance();
            if (c.player == null || c.level == null || c.options.hideGui) return;
            if (c.gui.screen() instanceof MainScreen) return; // menu rysuje własne powiadomienia
            GenData.Store cfg = GenData.get();
            Font tr = c.font;
            if (cfg.hudVisible) {
                draw(ctx, tr, GenHud.lines(c), cfg.hudX, cfg.hudY, (float) cfg.hudScale, (float) cfg.hudOpacity);
            }
            GeneratorModule.notifications.render(ctx, tr, ctx.guiWidth());
        });
    }

    public static int[] measure(Font tr, List<GenHud.Line> lines, float scale) {
        int w = 0;
        int h = PAD * 2;
        for (GenHud.Line l : lines) {
            if (l.gap()) {
                h += 5;
            } else {
                w = Math.max(w, tr.width(l.text()));
                h += LINE_H;
            }
        }
        return new int[] {(int) ((w + PAD * 2) * scale), (int) (h * scale)};
    }

    public static void draw(GuiGraphicsExtractor ctx, Font tr, List<GenHud.Line> lines,
                            int x, int y, float scale, float opacity) {
        int[] size = measure(tr, lines, 1f);
        ctx.pose().pushMatrix();
        ctx.pose().translate((float) x, (float) y);
        ctx.pose().scale(scale, scale);
        Draw.card(ctx, 0, 0, size[0], size[1], 5, 0xFF111317, opacity);
        int yy = PAD;
        for (GenHud.Line l : lines) {
            if (l.gap()) {
                yy += 5;
                continue;
            }
            ctx.text(tr, l.text(), PAD, yy, Draw.alpha(l.color(), Math.min(1f, opacity + 0.25f)), false);
            yy += LINE_H;
        }
        ctx.pose().popMatrix();
    }
}
