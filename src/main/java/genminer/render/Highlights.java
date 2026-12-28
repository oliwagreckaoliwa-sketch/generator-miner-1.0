package genminer.render;

import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import genminer.generators.Zones;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Obrysy w świecie (gizmos 26.x): zielony = generator gotowy, czerwony = czeka na regenerację,
 * żółty = aktualny cel bota, fioletowy = kowadło, niebieski = strefa.
 */
public final class Highlights {
    private static final int READY = 0xFF22C55E;
    private static final int WAITING = 0xFFEF4444;
    private static final int TARGET = 0xFFF59E0B;
    private static final int ANVIL = 0xFF8B5CF6;
    private static final int ZONE = 0xFF3B82F6;

    private static boolean failed;

    private Highlights() {}

    public static void register() {
        LevelRenderEvents.BEFORE_GIZMOS.register(ctx -> {
            if (failed) return;
            try {
                draw();
            } catch (RuntimeException e) {
                failed = true; // nie wywalaj gry przy problemie z rysowaniem - po prostu wyłącz obrysy
                genminer.generators.GeneratorModule.say("Obrysy w świecie wyłączone (błąd rysowania): " + e);
            }
        });
    }

    private static void draw() {
        Minecraft c = Minecraft.getInstance();
        if (c.level == null || c.player == null || c.gui.screen() != null) return;
        GenData.Store cfg = GenData.get();
        if (!cfg.showHighlights) return;

        String dim = GeneratorBot.dim(c);
        double range = cfg.highlightRange;
        double r2 = range * range;
        Vec3 me = new Vec3(c.player.getX(), c.player.getY(), c.player.getZ());
        int count = 0;

        for (GenData.Zone z : GenData.zonesFor(dim)) {
            Gizmos.cuboid(new AABB(z.x1, z.y1, z.z1, z.x2 + 1, z.y2 + 1, z.z2 + 1), GizmoStyle.stroke(ZONE));
            for (BlockPos p : Zones.ready(z)) {
                if (Vec3.atCenterOf(p).distanceToSqr(me) > r2) continue;
                Gizmos.cuboid(p, GizmoStyle.stroke(READY));
                if (++count >= 400) break;
            }
        }
        for (GenData.Entry e : GenData.forDim(dim)) {
            BlockPos p = e.pos();
            if (Vec3.atCenterOf(p).distanceToSqr(me) > r2) continue;
            boolean ready = GeneratorBot.isReady(c, e);
            Gizmos.cuboid(p, GizmoStyle.stroke(ready ? READY : WAITING));
            if (++count >= 400) break; // limit obrysów na klatkę
        }
        if (GenData.hasAnvil(dim)) {
            Gizmos.cuboid(GenData.anvilPos(), GizmoStyle.stroke(ANVIL));
        }
        BlockPos target = GeneratorBot.targetPos();
        if (target != null) {
            Gizmos.cuboid(target, GizmoStyle.stroke(TARGET)).setAlwaysOnTop();
        }
    }
}
