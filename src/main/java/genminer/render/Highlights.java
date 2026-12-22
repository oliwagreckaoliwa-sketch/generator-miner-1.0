package genminer.render;

import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;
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
            MinecraftClient c = MinecraftClient.getInstance();
            if (c.world == null || c.player == null || c.currentScreen != null) return;
            GenData.Store cfg = GenData.get();
            if (!cfg.showHighlights) return;
            VertexConsumerProvider consumers = ctx.consumers();
            MatrixStack ms = ctx.matrices();
            if (consumers == null || ms == null) return;

            Vec3d cam = c.gameRenderer.getCamera().getCameraPos();
            VertexConsumer vc = consumers.getBuffer(RenderLayers.lines());
            String dim = GeneratorBot.dim(c);
            double range = cfg.highlightRange;
            double r2 = range * range;
            Vec3d me = new Vec3d(c.player.getX(), c.player.getY(), c.player.getZ());
            boolean drew = false;
            int count = 0;

            for (GenData.Zone z : GenData.zonesFor(dim)) {
                drew |= zoneBox(ms, vc, cam, z, ZONE);
                for (BlockPos p : Zones.ready(z)) {
                    if (Vec3d.ofCenter(p).squaredDistanceTo(me) > r2) continue;
                    drew |= box(ms, vc, cam, p, READY);
                    if (++count >= 400) break;
                }
            }
            for (GenData.Entry e : GenData.forDim(dim)) {
                BlockPos p = e.pos();
                if (Vec3d.ofCenter(p).squaredDistanceTo(me) > r2) continue;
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
            if (drew && consumers instanceof VertexConsumerProvider.Immediate imm) {
                imm.draw(RenderLayers.lines());
            }
        });
    }

    private static boolean zoneBox(MatrixStack ms, VertexConsumer vc, Vec3d cam, GenData.Zone z, int color) {
        VertexRendering.drawOutline(ms, vc,
                VoxelShapes.cuboid(0, 0, 0, z.x2 - z.x1 + 1, z.y2 - z.y1 + 1, z.z2 - z.z1 + 1),
                z.x1 - cam.x, z.y1 - cam.y, z.z1 - cam.z, color, 1.0f);
        return true;
    }

    private static boolean box(MatrixStack ms, VertexConsumer vc, Vec3d cam, BlockPos pos, int color) {
        VertexRendering.drawOutline(ms, vc, VoxelShapes.fullCube(),
                pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z, color, 1.0f);
        return true;
    }
}
