package genminer.generators;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;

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
    public static boolean wanted(Minecraft mc, BlockPos tgt) {
        GenData.Store cfg = GenData.get();
        if (!cfg.autoFly || System.currentTimeMillis() < blockedUntil) return false;
        LocalPlayer p = mc.player;
        if (p == null || p.isPassenger() || p.isInWater() || p.isInLava() || p.isFallFlying()) return false;
        double dist = Math.sqrt(Vec3.atCenterOf(tgt).distanceToSqr(p.getX(), p.getY(), p.getZ()));
        boolean far = dist > cfg.flyMinDistance;
        boolean otherZone = cfg.flyBetweenZones && dist > 16 && !sameZone(p, tgt, GeneratorBot.dim(mc));
        if (!far && !otherZone) return false;
        return ready(mc);
    }

    private static boolean sameZone(LocalPlayer p, BlockPos tgt, String dim) {
        BlockPos me = p.blockPosition();
        for (GenData.Zone z : GenData.zonesFor(dim)) {
            if (z.contains(tgt)) {
                return z.contains(me) || z.contains(me.above(2)) || z.contains(me.below(2));
            }
        }
        return true; // cel nie jest w strefie (pojedynczy blok) - nie traktuj jako "inna strefa"
    }

    /** Elytra założona i sprawna + jakiś fajerwerk w ekwipunku. */
    private static boolean ready(Minecraft mc) {
        LocalPlayer p = mc.player;
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        if (!chest.is(Items.ELYTRA) || (chest.isDamageableItem() && chest.getMaxDamage() - chest.getDamageValue() <= 2)) {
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
    private static int findRocket(LocalPlayer p) {
        Inventory inv = p.getInventory();
        int any = -1;
        for (int i = 0; i < 36; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.is(Items.FIREWORK_ROCKET)) continue;
            var fw = st.get(DataComponents.FIREWORKS);
            if (fw == null || fw.explosions().isEmpty()) return i;
            if (any < 0) any = i;
        }
        return any;
    }

    // ------------------------------------------------------------------ start / tick / stop

    public static boolean start(Minecraft mc, BlockPos tgt) {
        LocalPlayer p = mc.player;
        if (!ready(mc)) {
            blockedUntil = System.currentTimeMillis() + 30_000;
            GeneratorModule.say("Lot wyłączony na 30 s: " + lastWhy + ".");
            return false;
        }
        if (!p.onGround()) return false; // startujemy tylko z ziemi
        // miejsce nad głową na rozbieg
        Vec3 eye = p.getEyePosition();
        HitResult up = mc.level.clip(new ClipContext(eye, eye.add(0, 5, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        if (up.getType() != HitResult.Type.MISS) {
            blockedUntil = System.currentTimeMillis() + 20_000;
            GeneratorModule.say("Za mało miejsca nad głową na start lotu - idę pieszo (20 s).");
            return false;
        }
        target = tgt.immutable();
        phase = Phase.TAKEOFF_JUMP;
        ticks = 0;
        sinceRocket = 100;
        prevSlot = -1;
        swapSlot = -1;
        selectRocket(mc);
        GeneratorModule.say("Lecę elytrą do " + GeneratorBot.fmt(tgt) + ".");
        return true;
    }

    public static Result tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || target == null) return Result.ABORT;
        ticks++;
        sinceRocket++;
        Vec3 tc = Vec3.atCenterOf(target);
        double dx = tc.x - p.getX(), dz = tc.z - p.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        double dist = Math.sqrt(h * h + (tc.y - p.getY()) * (tc.y - p.getY()));

        switch (phase) {
            case TAKEOFF_JUMP -> {
                if (p.isFallFlying()) {
                    phase = Phase.CRUISE;
                    break;
                }
                mc.options.keyJump.setDown(p.onGround() && ticks < 3);
                rotate(p, yawTo(dx, dz), -35f, 20f);
                if (!p.onGround()) { // jesteśmy w powietrzu - odczekaj chwilę i wciśnij skok drugi raz
                    mc.options.keyJump.setDown(false);
                    if (p.getDeltaMovement().y < 0.0 || ticks > 8) phase = Phase.TAKEOFF_GLIDE;
                }
                if (ticks > 40) return finish(mc, Result.ABORT, "start lotu się nie udał");
            }
            case TAKEOFF_GLIDE -> {
                if (p.isFallFlying()) {
                    mc.options.keyJump.setDown(false);
                    phase = Phase.CRUISE;
                    break;
                }
                mc.options.keyJump.setDown(!p.onGround() && ticks % 4 < 2); // krótkie wciśnięcia w powietrzu
                rotate(p, yawTo(dx, dz), -35f, 20f);
                if (p.onGround() && ticks > 20) return finish(mc, Result.ABORT, "nie udało się rozłożyć elytry");
                if (ticks > 80) return finish(mc, Result.ABORT, "nie udało się rozłożyć elytry");
            }
            case CRUISE, LAND -> {
                mc.options.keyJump.setDown(false);
                if (!p.isFallFlying()) {
                    // wylądowaliśmy / elytra się złożyła
                    if (p.onGround() || ticks > 30) return finish(mc, Result.DONE, null);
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

    public static void stop(Minecraft mc) {
        mc.options.keyJump.setDown(false);
        restoreSlot(mc);
        phase = null;
        target = null;
    }

    private static Result finish(Minecraft mc, Result r, String why) {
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
    private static float cruisePitch(LocalPlayer p, Vec3 tc, double h) {
        double dy = (tc.y + 20.0) - p.getY();
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(h, 1.0)));
        return Mth.clamp(pitch, -45f, 15f);
    }

    private static float landPitch(LocalPlayer p, Vec3 tc, double h) {
        double dy = (tc.y + 2.0) - p.getY();
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(h, 1.0)));
        return Mth.clamp(pitch, -20f, 40f);
    }

    /** Jeśli przed nami (~20 bloków wzdłuż kierunku patrzenia) jest teren - unieś nos. */
    private static float avoidTerrain(Minecraft mc, LocalPlayer p, float pitch) {
        Vec3 eye = p.getEyePosition();
        Vec3 dir = p.getLookAngle();
        HitResult r = mc.level.clip(new ClipContext(eye, eye.add(dir.scale(20.0)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        if (r.getType() == HitResult.Type.MISS) return pitch;
        double d = r.getLocation().distanceTo(eye);
        float lift = (float) Mth.clamp((20.0 - d) * 2.5, 10.0, 50.0);
        return Math.max(-70f, Math.min(pitch, -lift + 0f));
    }

    private static void rotate(LocalPlayer p, float yaw, float pitch, float maxStep) {
        float dy = Mth.clamp(Mth.wrapDegrees(yaw - p.getYRot()), -maxStep, maxStep);
        float dp = Mth.clamp(pitch - p.getXRot(), -maxStep, maxStep);
        p.setYRot(p.getYRot() + dy);
        p.setXRot(Mth.clamp(p.getXRot() + dp, -85f, 85f));
    }

    private static void maybeRocket(Minecraft mc, LocalPlayer p, double dist) {
        if (dist < ROCKET_STOP_DIST || sinceRocket < 10) return;
        if (p.getDeltaMovement().length() >= MIN_SPEED) return;
        if (!p.getMainHandItem().is(Items.FIREWORK_ROCKET)) {
            if (findRocket(p) < 0) return; // brak fajerwerków - szybujemy dalej
            selectRocket(mc);
            return;
        }
        mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        p.swing(InteractionHand.MAIN_HAND);
        sinceRocket = 0;
    }

    // ------------------------------------------------------------------ slot z fajerwerkiem

    /** Wybiera fajerwerk na pasku (albo wymienia go z głównego ekwipunku z aktualnym slotem paska). */
    private static void selectRocket(Minecraft mc) {
        LocalPlayer p = mc.player;
        int slot = findRocket(p);
        if (slot < 0) return;
        Inventory inv = p.getInventory();
        if (prevSlot < 0) prevSlot = inv.getSelectedSlot();
        if (slot < 9) {
            inv.setSelectedSlot(slot);
        } else {
            if (swapSlot >= 0) restoreSwap(mc); // poprzednia wymiana nie została cofnięta
            mc.gameMode.handleContainerInput(p.inventoryMenu.containerId, slot, inv.getSelectedSlot(), ContainerInput.SWAP, p);
            swapSlot = slot;
        }
    }

    private static void restoreSwap(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (swapSlot >= 0 && p != null) {
            mc.gameMode.handleContainerInput(p.inventoryMenu.containerId, swapSlot, p.getInventory().getSelectedSlot(),
                    ContainerInput.SWAP, p);
        }
        swapSlot = -1;
    }

    private static void restoreSlot(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        restoreSwap(mc);
        if (prevSlot >= 0) p.getInventory().setSelectedSlot(prevSlot);
        prevSlot = -1;
    }
}
