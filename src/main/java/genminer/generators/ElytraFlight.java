package genminer.generators;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.Hand;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Lot elytrą do odległych generatorów z użyciem fajerwerków z ekwipunku.
 * Wszystko zwykłymi akcjami gracza: skok (klawisz), prawy klik fajerwerkiem, obrót kamery krok po kroku.
 * Fajerwerk jest wybierany na pasku tylko na czas lotu, potem przywracany jest poprzedni slot.
 */
public final class ElytraFlight {
    public enum Result { ACTIVE, DONE, ABORT }

    private enum Phase { TAKEOFF_JUMP, TAKEOFF_GLIDE, CRUISE, LAND }

    private static final double ROCKET_STOP_DIST = 32.0;   // bliżej już tylko szybujemy
    private static final double LAND_DIST = 14.0;          // od tej odległości celujemy w cel i lądujemy
    private static final double MIN_SPEED = 1.3;           // bloki/tick - poniżej tego odpalamy fajerwerk

    private static Phase phase;
    private static BlockPos target;
    private static int ticks;
    private static int sinceRocket;
    private static int prevSlot = -1;
    private static int swapSlot = -1;
    private static long blockedUntil;
    private static String lastWhy = "";

    private ElytraFlight() {}

    public static String lastReason() {
        return lastWhy;
    }

    // ------------------------------------------------------------------ warunki

    /** Czy warto lecieć do celu: dalej niż próg ALBO inna strefa (jeśli włączone) i dość daleko. */
    public static boolean wanted(MinecraftClient mc, BlockPos tgt) {
        GenData.Store cfg = GenData.get();
        if (!cfg.autoFly || System.currentTimeMillis() < blockedUntil) return false;
        ClientPlayerEntity p = mc.player;
        if (p == null || p.hasVehicle() || p.isTouchingWater() || p.isInLava() || p.isGliding()) return false;
        double dist = Math.sqrt(Vec3d.ofCenter(tgt).squaredDistanceTo(p.getX(), p.getY(), p.getZ()));
        boolean far = dist > cfg.flyMinDistance;
        boolean otherZone = cfg.flyBetweenZones && dist > 16 && !sameZone(p, tgt, GeneratorBot.dim(mc));
        if (!far && !otherZone) return false;
        return ready(mc);
    }

    private static boolean sameZone(ClientPlayerEntity p, BlockPos tgt, String dim) {
        BlockPos me = p.getBlockPos();
        for (GenData.Zone z : GenData.zonesFor(dim)) {
            if (z.contains(tgt)) {
                return z.contains(me) || z.contains(me.up(2)) || z.contains(me.down(2));
            }
        }
        return true; // cel nie jest w strefie (pojedynczy blok) - nie traktuj jako "inna strefa"
    }

    /** Elytra założona i sprawna + jakiś fajerwerk w ekwipunku. */
    private static boolean ready(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        ItemStack chest = p.getEquippedStack(EquipmentSlot.CHEST);
        if (!chest.isOf(Items.ELYTRA) || (chest.isDamageable() && chest.getMaxDamage() - chest.getDamage() <= 2)) {
            lastWhy = "brak sprawnej elytry w slocie na klatkę piersiową";
            return false;
        }
        if (findRocket(p) < 0) {
            lastWhy = "brak fajerwerków w ekwipunku";
            return false;
        }
        return true;
    }

    /** Slot ekwipunku (0-35) z fajerwerkiem; fajerwerki bez wybuchów (bezpieczne) mają pierwszeństwo. */
    private static int findRocket(ClientPlayerEntity p) {
        PlayerInventory inv = p.getInventory();
        int any = -1;
        for (int i = 0; i < 36; i++) {
            ItemStack st = inv.getStack(i);
            if (!st.isOf(Items.FIREWORK_ROCKET)) continue;
            var fw = st.get(DataComponentTypes.FIREWORKS);
            if (fw == null || fw.explosions().isEmpty()) return i;
            if (any < 0) any = i;
        }
        return any;
    }

    // ------------------------------------------------------------------ start / tick / stop

    public static boolean start(MinecraftClient mc, BlockPos tgt) {
        ClientPlayerEntity p = mc.player;
        if (!ready(mc)) {
            blockedUntil = System.currentTimeMillis() + 30_000;
            GeneratorModule.say("Lot wyłączony na 30 s: " + lastWhy + ".");
            return false;
        }
        if (!p.isOnGround()) return false; // startujemy tylko z ziemi
        // miejsce nad głową na rozbieg
        Vec3d eye = p.getEyePos();
        HitResult up = mc.world.raycast(new RaycastContext(eye, eye.add(0, 5, 0), RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, p));
        if (up.getType() != HitResult.Type.MISS) {
            blockedUntil = System.currentTimeMillis() + 20_000;
            GeneratorModule.say("Za mało miejsca nad głową na start lotu - idę pieszo (20 s).");
            return false;
        }
        target = tgt.toImmutable();
        phase = Phase.TAKEOFF_JUMP;
        ticks = 0;
        sinceRocket = 100;
        prevSlot = -1;
        swapSlot = -1;
        selectRocket(mc);
        GeneratorModule.say("Lecę elytrą do " + GeneratorBot.fmt(tgt) + ".");
        return true;
    }

    public static Result tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null || target == null) return Result.ABORT;
        ticks++;
        sinceRocket++;
        Vec3d tc = Vec3d.ofCenter(target);
        double dx = tc.x - p.getX(), dz = tc.z - p.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        double dist = Math.sqrt(h * h + (tc.y - p.getY()) * (tc.y - p.getY()));

        switch (phase) {
            case TAKEOFF_JUMP -> {
                if (p.isGliding()) {
                    phase = Phase.CRUISE;
                    break;
                }
                mc.options.jumpKey.setPressed(p.isOnGround() && ticks < 3);
                rotate(p, yawTo(dx, dz), -35f, 20f);
                if (!p.isOnGround()) { // jesteśmy w powietrzu - odczekaj chwilę i wciśnij skok drugi raz
                    mc.options.jumpKey.setPressed(false);
                    if (p.getVelocity().y < 0.0 || ticks > 8) phase = Phase.TAKEOFF_GLIDE;
                }
                if (ticks > 40) return finish(mc, Result.ABORT, "start lotu się nie udał");
            }
            case TAKEOFF_GLIDE -> {
                if (p.isGliding()) {
                    mc.options.jumpKey.setPressed(false);
                    phase = Phase.CRUISE;
                    break;
                }
                mc.options.jumpKey.setPressed(!p.isOnGround() && ticks % 4 < 2); // krótkie wciśnięcia w powietrzu
                rotate(p, yawTo(dx, dz), -35f, 20f);
                if (p.isOnGround() && ticks > 20) return finish(mc, Result.ABORT, "nie udało się rozłożyć elytry");
                if (ticks > 80) return finish(mc, Result.ABORT, "nie udało się rozłożyć elytry");
            }
            case CRUISE, LAND -> {
                mc.options.jumpKey.setPressed(false);
                if (!p.isGliding()) {
                    // wylądowaliśmy / elytra się złożyła
                    if (p.isOnGround() || ticks > 30) return finish(mc, Result.DONE, null);
                    break;
                }
                if (dist < LAND_DIST || h < LAND_DIST) phase = Phase.LAND;
                float pitch = phase == Phase.LAND ? landPitch(p, tc, h) : cruisePitch(p, tc, h);
                pitch = avoidTerrain(mc, p, pitch);
                rotate(p, yawTo(dx, dz), pitch, 12f);
                maybeRocket(mc, p, dist);
                if (ticks > 20 * 90) return finish(mc, Result.ABORT, "lot trwa za długo");
            }
        }
        return Result.ACTIVE;
    }

    public static void stop(MinecraftClient mc) {
        mc.options.jumpKey.setPressed(false);
        restoreSlot(mc);
        phase = null;
        target = null;
    }

    private static Result finish(MinecraftClient mc, Result r, String why) {
        stop(mc);
        if (r == Result.ABORT) {
            blockedUntil = System.currentTimeMillis() + 20_000;
            GeneratorModule.say("Lot przerwany: " + why + ". Idę pieszo (20 s).");
        }
        return r;
    }

    // ------------------------------------------------------------------ sterowanie

    private static float yawTo(double dx, double dz) {
        return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
    }

    /** Wznoszenie do ~20 bloków nad celem, potem lekki zjazd. Ujemny pitch = w górę. */
    private static float cruisePitch(ClientPlayerEntity p, Vec3d tc, double h) {
        double dy = (tc.y + 20.0) - p.getY();
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(h, 1.0)));
        return MathHelper.clamp(pitch, -45f, 15f);
    }

    private static float landPitch(ClientPlayerEntity p, Vec3d tc, double h) {
        double dy = (tc.y + 2.0) - p.getY();
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(h, 1.0)));
        return MathHelper.clamp(pitch, -20f, 40f);
    }

    /** Jeśli przed nami (~20 bloków wzdłuż kierunku patrzenia) jest teren - unieś nos. */
    private static float avoidTerrain(MinecraftClient mc, ClientPlayerEntity p, float pitch) {
        Vec3d eye = p.getEyePos();
        Vec3d dir = p.getRotationVector();
        HitResult r = mc.world.raycast(new RaycastContext(eye, eye.add(dir.multiply(20.0)), RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, p));
        if (r.getType() == HitResult.Type.MISS) return pitch;
        double d = r.getLocation().distanceTo(eye);
        float lift = (float) MathHelper.clamp((20.0 - d) * 2.5, 10.0, 50.0);
        return Math.max(-70f, Math.min(pitch, -lift + 0f));
    }

    private static void rotate(ClientPlayerEntity p, float yaw, float pitch, float maxStep) {
        float dy = MathHelper.clamp(MathHelper.wrapDegrees(yaw - p.getYaw()), -maxStep, maxStep);
        float dp = MathHelper.clamp(pitch - p.getPitch(), -maxStep, maxStep);
        p.setYaw(p.getYaw() + dy);
        p.setPitch(MathHelper.clamp(p.getPitch() + dp, -85f, 85f));
    }

    private static void maybeRocket(MinecraftClient mc, ClientPlayerEntity p, double dist) {
        if (dist < ROCKET_STOP_DIST || sinceRocket < 10) return;
        if (p.getVelocity().length() >= MIN_SPEED) return;
        if (!p.getMainHandStack().isOf(Items.FIREWORK_ROCKET)) {
            if (findRocket(p) < 0) return; // brak fajerwerków - szybujemy dalej
            selectRocket(mc);
            return;
        }
        mc.interactionManager.interactItem(p, Hand.MAIN_HAND);
        p.swingHand(Hand.MAIN_HAND);
        sinceRocket = 0;
    }

    // ------------------------------------------------------------------ slot z fajerwerkiem

    /** Wybiera fajerwerk na pasku (albo wymienia go z głównego ekwipunku z aktualnym slotem paska). */
    private static void selectRocket(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        int slot = findRocket(p);
        if (slot < 0) return;
        PlayerInventory inv = p.getInventory();
        if (prevSlot < 0) prevSlot = inv.getSelectedSlot();
        if (slot < 9) {
            inv.setSelectedSlot(slot);
        } else {
            if (swapSlot >= 0) restoreSwap(mc); // poprzednia wymiana nie została cofnięta
            mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, slot, inv.getSelectedSlot(), SlotActionType.SWAP, p);
            swapSlot = slot;
        }
    }

    private static void restoreSwap(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (swapSlot >= 0 && p != null) {
            mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, swapSlot, p.getInventory().getSelectedSlot(),
                    SlotActionType.SWAP, p);
        }
        swapSlot = -1;
    }

    private static void restoreSlot(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null) return;
        restoreSwap(mc);
        if (prevSlot >= 0) p.getInventory().setSelectedSlot(prevSlot);
        prevSlot = -1;
    }
}
