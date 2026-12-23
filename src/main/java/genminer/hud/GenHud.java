package genminer.hud;

import genminer.generators.GenActions;
import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import genminer.gui.Draw;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;

/** Model HUD: linie tekstu ze stanem bota. */
public final class GenHud {
    public record Line(String text, int color) {
        public static final Line GAP = new Line("", 0);

        public boolean gap() {
            return text.isEmpty();
        }
    }

    private GenHud() {}

    public static List<Line> lines(MinecraftClient c) {
        GenData.Store cfg = GenData.get();
        List<Line> out = new ArrayList<>();
        out.add(new Line("GENERATOR MINER", Draw.accent(cfg.accentIndex)));

        int col = switch (GeneratorBot.state()) {
            case OFF -> Draw.OFF;
            case AT_GEN -> Draw.WARN;
            default -> Draw.ON;
        };
        out.add(new Line("STATUS: " + GeneratorBot.statusText(), col));

        int ready = GeneratorBot.readyCount(c);
        int zones = c.world == null ? 0 : GenData.zonesFor(GeneratorBot.dim(c)).size();
        out.add(Line.GAP);
        out.add(new Line("Ready blocks: " + ready, ready > 0 ? Draw.ON : Draw.TEXT));
        out.add(new Line("Zones: " + zones, Draw.TEXT));
        out.add(new Line("Cycles: " + GeneratorBot.cycles(), Draw.TEXT));
        out.add(new Line("Repairs: " + GeneratorBot.repairs(), Draw.TEXT));
        int pct = GenActions.toolPercent(c);
        out.add(new Line("Tool: " + (pct >= 0 ? pct + "%" : "NONE"),
                pct < 0 ? Draw.MUTED : pct < 15 ? Draw.WARN : Draw.TEXT));
        if (cfg.autoEat && c.player != null) {
            int food = c.player.getHungerManager().getFoodLevel();
            out.add(new Line("Food: " + food + "/20", food <= cfg.eatBelow ? Draw.WARN : Draw.TEXT));
        }
        if (GeneratorBot.repairSuspended()) out.add(new Line("REPAIR SUSPENDED", Draw.WARN));
        return out;
    }
}
