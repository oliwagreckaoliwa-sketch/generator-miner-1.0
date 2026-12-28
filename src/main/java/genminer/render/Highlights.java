package genminer.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import genminer.generators.Zones;

/**
 * Obrysy w świecie: zielony = generator gotowy, czerwony = czeka na regenerację,
 * żółty = aktualny cel bota, fioletowy = kowadło.
 */
public final class Highlights {
    private static final int READY = 0xFF22C55E;
    private static final int WAITING = 0xFFEF4444;
    private static final int TARGET = 0xFFF59E0B;
    private static final int ANVIL = 0xFF8B5CF6;
    private static final int ZONE = 0xFF3B82F6;

    private Highlights() {}

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
            Minecraft c = Minecraft.getInstance();
            if (c.level == null || c.player == null || c.gui.screen() != null) return;
            GenData.Store cfg = GenData.get();
            if (!cfg.showHighlights) return;
            MultiBufferSource consumers = ctx.consumers();
            PoseStack ms = ctx.matrices();
            if (consumers == null || ms == null) return;

            Vec3 cam = c.gameRenderer.getMainCamera().position();
            VertexConsumer vc = consumers.getBuffer(RenderTypes.lines());
            String dim = GeneratorBot.dim(c);
            double range = cfg.highlightRange;
            double r2 = range * range;
            Vec3 me = new Vec3(c.player.getX(), c.player.getY(), c.player.getZ());
            boolean drew = false;
            int count = 0;

            for (GenData.Zone z : GenData.zonesFor(dim)) {
                drew |= zoneBox(ms, vc, cam, z, ZONE);
                for (BlockPos p : Zones.ready(z)) {
                    if (Vec3.atCenterOf(p).distanceToSqr(me) > r2) continue;
                    drew |= box(ms, vc, cam, p, READY);
                    if (++count >= 400) break;
                }
            }
            for (GenData.Entry e : GenData.forDim(dim)) {
                BlockPos p = e.pos();
                if (Vec3.atCenterOf(p).distanceToSqr(me) > r2) continue;
                boolean ready = GeneratorBot.isReady(c, e);
                drew |= box(ms, vc, cam, p, ready ? READY : WAITING);
                if (++count >= 400) break; // limit rysowanych obrysów na klatkę
            }
            if (GenData.hasAnvil(dim)) {
                drew |= box(ms, vc, cam, GenData.anvilPos(), ANVIL);
            }
            BlockPos target = GeneratorBot.targetPos();
            if (target != null) {
                drew |= box(ms, vc, cam, target, TARGET);
            }
            if (drew && consumers instanceof MultiBufferSource.BufferSource imm) {
                imm.endBatch(RenderTypes.lines());
            }
        });
    }

    private static boolean zoneBox(PoseStack ms, VertexConsumer vc, Vec3 cam, GenData.Zone z, int color) {
        ShapeRenderer.renderShape(ms, vc,
                Shapes.box(0, 0, 0, z.x2 - z.x1 + 1, z.y2 - z.y1 + 1, z.z2 - z.z1 + 1),
                z.x1 - cam.x, z.y1 - cam.y, z.z1 - cam.z, color, 1.0f);
        return true;
    }

    private static boolean box(PoseStack ms, VertexConsumer vc, Vec3 cam, BlockPos pos, int color) {
        ShapeRenderer.renderShape(ms, vc, Shapes.block(),
                pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z, color, 1.0f);
        return true;
    }
}
