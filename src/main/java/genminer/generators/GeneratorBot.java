package genminer.generators;

import genminer.nav.GoalReach;
import genminer.nav.Navigator;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Maszyna stanów: chodzi do gotowych (zregenerowanych) generatorów, czeka aż gracz je zniszczy,
 * a gdy narzędzie jest zużyte - idzie do kowadła i klika slot naprawy w menu serwera.
 * Samo niszczenie generatorów robi gracz.
 */
public final class GeneratorBot {
    public enum State { OFF, IDLE, WALK_GEN, AT_GEN, WALK_ANVIL, OPEN_MENU, CLICK_REPAIR, CLOSE_MENU, VERIFY, EAT, DIG, WAIT_CMD, FLY }

    private static State state = State.OFF;
    private static final Navigator nav = new Navigator();
    private static long tickCount;
    private static final Map<Long, Long> cooldown = new HashMap<>();

    private static GenData.Entry targetEntry;
    private static int timer;
    private static int ticksAtGen;
    private static int openAttempts;
    private static int repairFailures;
    private static boolean repairSuspended;
    private static boolean forceRepair;
    private static long startedAtMs;
    private static int statCycles;
    private static int statRepairs;
    private static int lostReach;      // ile ticków z rzędu cel jest poza zasięgiem (histereza)
    private static int arriveMisses;   // ile razy nawigacja "doszła", a cel nie był w zasięgu

    // auto eat
    private static State stateBeforeEat = State.IDLE;
    private static int eatTicks;
    private static int eatRounds;
    private static int eatPrevSlot = -1;   // slot paska, który wybrał gracz przed jedzeniem
    private static int eatSwapSlot = -1;   // slot ekwipunku, z którego wymieniliśmy jabłko (-1 = brak)
    private static boolean eatStarted;

    // auto dig (partie po N bloków)
    private static final java.util.ArrayList<BlockPos> digQueue = new java.util.ArrayList<>();
    private static int digTicks;
    private static int digAimMisses;

    private GeneratorBot() {}

    public static boolean isRunning() {
        return state != State.OFF;
    }

    public static State state() {
        return state;
    }

    /** Wymusza jednorazową naprawę (bot musi działać i kowadło musi być ustawione). */
    public static boolean requestRepair(MinecraftClient mc) {
        if (!isRunning() || mc.world == null) return false;
        if (!hasRepairCommand() && !GenData.hasAnvil(dim(mc))) return false;
        repairSuspended = false;
        repairFailures = 0;
        forceRepair = true;
        return true;
    }

    /** Liczba gotowych bloków: zaznaczone pojedynczo + bloki w strefach. */
    public static int readyCount(MinecraftClient mc) {
        if (mc.world == null) return 0;
        String dim = dim(mc);
        int n = Zones.readyTotal(dim);
        for (GenData.Entry e : GenData.forDim(dim)) if (isReady(mc, e)) n++;
        return n;
    }

    /** Aktualny cel (generator), do którego bot idzie / przy którym czeka; null gdy brak. */
    public static BlockPos targetPos() {
        boolean has = state == State.WALK_GEN || state == State.AT_GEN;
        return has && targetEntry != null ? targetEntry.pos() : null;
    }

    public static int cycles() {
        return statCycles;
    }

    public static int repairs() {
        return statRepairs;
    }

    public static long runningMs() {
        return state == State.OFF || startedAtMs == 0 ? 0 : System.currentTimeMillis() - startedAtMs;
    }

    public static boolean repairSuspended() {
        return repairSuspended;
    }

    public static String statusText() {
        return switch (state) {
            case OFF -> AutoRejoin.active() ? AutoRejoin.statusText() : "OFF";
            case IDLE -> "SEARCHING";
            case WALK_GEN -> "WALKING";
            case AT_GEN -> "WAITING FOR YOU";
            case WALK_ANVIL -> "TO ANVIL";
            case EAT -> "EATING";
            case DIG -> "DIGGING";
            case FLY -> "FLYING";
            case WAIT_CMD -> "REPAIRING";
            default -> "REPAIRING";
        };
    }

    // ------------------------------------------------------------------ start / stop

    public static void start(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return;
        String dim = dim(mc);
        if (GenData.forDim(dim).isEmpty() && GenData.zonesFor(dim).isEmpty()) {
            GeneratorModule.say("Brak zaznaczonych generatorów ani stref w tym wymiarze. Użyj /gen zone auto <promień>, /gen add lub /gen scan.");
            return;
        }
        cooldown.clear();
        startedAtMs = System.currentTimeMillis();
        statCycles = 0;
        statRepairs = 0;
        forceRepair = false;
        repairSuspended = false;
        repairFailures = 0;
        targetEntry = null;
        lostReach = 0;
        arriveMisses = 0;
        state = State.IDLE;
        GeneratorModule.say("Start. Generatory: " + GenData.forDim(dim).size() + ", strefy: " + GenData.zonesFor(dim).size()
                + ", kowadło: " + (GenData.hasAnvil(dim) ? "ustawione" : "NIE ustawione (/gen anvil)"));
    }

    public static void stop(MinecraftClient mc, String msg) {
        if (state == State.OFF) return;
        nav.stop(mc);
        if (state == State.EAT) finishEat(mc);
        if (state == State.DIG) stopDig(mc);
        if (state == State.FLY) ElytraFlight.stop(mc);
        state = State.OFF;
        if (msg != null) GeneratorModule.say(msg);
    }

    public static void toggle(MinecraftClient mc) {
        if (isRunning()) stop(mc, "Stop.");
        else start(mc);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(MinecraftClient mc) {
        if (state == State.OFF) return;
        ClientPlayerEntity p = mc.player;
        ClientWorld w = mc.world;
        if (p == null || w == null) {
            state = State.OFF;
            return;
        }

        boolean menuState = state == State.OPEN_MENU || state == State.CLICK_REPAIR
                || state == State.CLOSE_MENU || state == State.VERIFY || state == State.WAIT_CMD;
        if (mc.currentScreen != null && !menuState) {
            nav.release(mc);
            mc.options.useKey.setPressed(false);
            return;
        }

        tickCount++;
        nav.sprint = GenData.get().sprint;

        if (state == State.EAT) {
            eat(mc);
            return;
        }
        boolean fieldState = state == State.IDLE || state == State.WALK_GEN
                || state == State.AT_GEN || state == State.WALK_ANVIL || state == State.DIG;
        if (fieldState && wantsEat(mc)) {
            beginEat(mc);
            return;
        }

        switch (state) {
            case IDLE -> idle(mc);
            case WALK_GEN -> walkGen(mc);
            case AT_GEN -> atGen(mc);
            case WALK_ANVIL -> walkAnvil(mc);
            case OPEN_MENU -> openMenu(mc);
            case CLICK_REPAIR -> clickRepair(mc);
            case CLOSE_MENU -> closeMenu(mc);
            case VERIFY -> verify(mc);
            case DIG -> dig(mc);
            case FLY -> fly(mc);
            case WAIT_CMD -> waitCmd(mc);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ stany generatorów

    private static void idle(MinecraftClient mc) {
        if (needsRepair(mc)) {
            startAnvil(mc);
            return;
        }
        GenData.Entry next = findInReach(mc);   // blok już w zasięgu (także nad głową) - nie trzeba iść
        if (next == null) next = pickGenerator(mc);
        if (next == null) {
            nav.release(mc); // czekamy na regenerację
            return;
        }
        targetEntry = next;
        if (inReach(mc, next.pos(), 0)) {
            enterAtGen();
            return;
        }
        arriveMisses = 0;
        setReachGoal(next.pos());
        state = State.WALK_GEN;
    }

    private static void setReachGoal(BlockPos pos) {
        BlockPos key = pos.toImmutable();
        // cel nawigacji z zapasem 0,6 bloku, żeby "doszedłem" zawsze oznaczało realny zasięg (bez migotania)
        double reach = Math.max(1.0, GenData.get().reach - 0.6);
        nav.setGoal(key, () -> new GoalReach(key, reach));
    }

    private static void fly(MinecraftClient mc) {
        switch (ElytraFlight.tick(mc)) {
            case ACTIVE -> { }
            case DONE, ABORT -> state = State.IDLE; // dalej idziemy pieszo (jesteśmy blisko celu)
        }
    }

    private static void walkGen(MinecraftClient mc) {
        if (targetEntry == null || !isReady(mc, targetEntry)) {
            nav.stop(mc);
            state = State.IDLE;
            return;
        }
        BlockPos t = targetEntry.pos();
        if (inReach(mc, t, 0)) {
            nav.stop(mc);
            enterAtGen();
            return;
        }
        if (ElytraFlight.wanted(mc, t) && ElytraFlight.start(mc, t)) {
            nav.stop(mc);
            state = State.FLY;
            return;
        }
        setReachGoal(t);
        switch (nav.tick(mc, tickCount)) {
            case ARRIVED -> {
                nav.stop(mc);
                if (inReach(mc, t, 0.5)) {
                    enterAtGen();
                    return;
                }
                GenData.Entry alt = findInReach(mc);
                if (alt != null) {
                    targetEntry = alt;
                    enterAtGen();
                    return;
                }
                if (++arriveMisses >= 3) { // nawigacja twierdzi, że doszła, ale blok nie jest w zasięgu/widoczny
                    coolDown(t, 20_000);
                    GeneratorModule.say("Nie mogę stanąć w zasięgu bloku " + fmt(t) + " - pomijam na 20 s.");
                    arriveMisses = 0;
                    state = State.IDLE;
                }
            }
            case FAILED -> {
                nav.stop(mc);
                coolDown(t, 15_000);
                GeneratorModule.say("Brak ścieżki do generatora " + fmt(t) + " - pomijam na 15 s.");
                state = State.IDLE;
            }
            default -> { }
        }
    }

    private static void enterAtGen() {
        state = State.AT_GEN;
        ticksAtGen = 0;
        lostReach = 0;
        arriveMisses = 0;
    }

    private static void atGen(MinecraftClient mc) {
        if (targetEntry == null || !isReady(mc, targetEntry)) {
            if (targetEntry != null) statCycles++;
            state = State.IDLE; // gracz zniszczył generator (albo zniknął)
            return;
        }
        BlockPos t = targetEntry.pos();
        // histereza: zostajemy, dopóki cel jest w zasięgu +1 blok; wyjście dopiero po ~0,6 s bez zasięgu
        if (!inReach(mc, t, 1.0)) {
            GenData.Entry alt = findInReach(mc);
            if (alt != null) {
                targetEntry = alt; // inny blok jest w zasięgu - czekamy przy nim zamiast iść
                lostReach = 0;
                return;
            }
            if (++lostReach > 12) {
                setReachGoal(t);
                arriveMisses = 0;
                state = State.WALK_GEN;
            }
            return;
        }
        lostReach = 0;
        if (GenData.get().autoDig && beginDig(mc)) return;
        if (GenData.get().faceGenerator) lookAt(mc.player, Vec3d.ofCenter(t));
        if (++ticksAtGen > GenData.get().waitTimeoutSec * 20) {
            coolDown(t, 30_000);
            GeneratorModule.say("Generator " + fmt(t) + " nie został zniszczony w czasie - pomijam na 30 s.");
            state = State.IDLE;
        }
    }

    // ------------------------------------------------------------------ auto kopanie (partie po N bloków)

    /** Zbiera do N najbliższych gotowych bloków w zasięgu (widocznych) i zaczyna je kopać po kolei. */
    private static boolean beginDig(MinecraftClient mc) {
        int n = Math.max(1, GenData.get().digBatch);
        digQueue.clear();
        long now = System.currentTimeMillis();
        Vec3d eye = mc.player.getEyePos();
        double reach = GenData.get().reach;
        double r2 = reach * reach;
        java.util.List<BlockPos> cands = new java.util.ArrayList<>();
        String dim = dim(mc);
        for (GenData.Entry e : GenData.forDim(dim)) {
            if (isReady(mc, e) && !onCooldown(e.pos(), now)) cands.add(e.pos());
        }
        for (GenData.Zone z : GenData.zonesFor(dim)) {
            int taken = 0;
            for (BlockPos pos : Zones.ready(z)) {
                if (Vec3d.ofCenter(pos).squaredDistanceTo(eye) > r2) break; // lista rosnąca
                if (onCooldown(pos, now)) continue;
                cands.add(pos);
                if (++taken >= n * 4) break;
            }
        }
        cands.sort(java.util.Comparator.comparingDouble(p -> Vec3d.ofCenter(p).squaredDistanceTo(eye)));
        for (BlockPos pos : cands) {
            if (digQueue.size() >= n) break;
            if (Vec3d.ofCenter(pos).squaredDistanceTo(eye) > r2 || digQueue.contains(pos)) continue;
            if (mc.world.getBlockState(pos).isAir() || !canSee(mc.world, mc.player, eye, pos)) continue;
            digQueue.add(pos.toImmutable());
        }
        if (digQueue.isEmpty()) return false;
        digTicks = 0;
        digAimMisses = 0;
        state = State.DIG;
        return true;
    }

    private static void dig(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (digQueue.isEmpty()) {
            stopDig(mc);
            state = State.IDLE; // partia skończona - następna (z ewentualnym podejściem)
            return;
        }
        BlockPos t = digQueue.get(0);
        if (mc.world.getBlockState(t).isAir()) {
            statCycles++;
            digQueue.remove(0);
            digTicks = 0;
            digAimMisses = 0;
            return;
        }
        Vec3d eye = p.getEyePos();
        Vec3d c = Vec3d.ofCenter(t);
        double reach = GenData.get().reach + 1.0;
        if (eye.squaredDistanceTo(c) > reach * reach || !canSee(mc.world, p, eye, t)) {
            if (++digAimMisses > 10) { // wypadł z zasięgu / zasłonięty - pomiń ten blok
                coolDown(t, 10_000);
                digQueue.remove(0);
                digAimMisses = 0;
                digTicks = 0;
            }
            return;
        }
        digAimMisses = 0;
        lookAt(p, c);
        Direction side = Direction.getFacing(eye.x - c.x, eye.y - c.y, eye.z - c.z);
        mc.interactionManager.updateBlockBreakingProgress(t, side);
        p.swingHand(Hand.MAIN_HAND);
        if (++digTicks > 300) {
            coolDown(t, 30_000);
            GeneratorModule.say("Nie mogę wykopać bloku " + fmt(t) + " - pomijam na 30 s.");
            digQueue.remove(0);
            digTicks = 0;
        }
    }

    private static void stopDig(MinecraftClient mc) {
        digQueue.clear();
        if (mc.interactionManager != null) mc.interactionManager.cancelBlockBreaking();
    }

    // ------------------------------------------------------------------ auto eat

    private static boolean wantsEat(MinecraftClient mc) {
        GenData.Store cfg = GenData.get();
        return cfg.autoEat && mc.player.getHungerManager().getFoodLevel() <= cfg.eatBelow;
    }

    /** Slot ekwipunku (0-35) ze złotym jabłkiem albo -1. Zwykłe jabłko ma pierwszeństwo przed zaklętym. */
    private static int findApple(ClientPlayerEntity p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) if (inv.getStack(i).isOf(Items.GOLDEN_APPLE)) return i;
        for (int i = 0; i < 36; i++) if (inv.getStack(i).isOf(Items.ENCHANTED_GOLDEN_APPLE)) return i;
        return -1;
    }

    private static void beginEat(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        int slot = findApple(p);
        if (slot < 0) {
            GeneratorModule.say("Głód " + p.getHungerManager().getFoodLevel() + "/20, a nie mam złotego jabłka - zatrzymuję bota.");
            stop(mc, null);
            return;
        }
        if (state == State.DIG) stopDig(mc);
        nav.stop(mc); // zatrzymaj chodzenie (puszcza klawisze)
        stateBeforeEat = state;
        eatPrevSlot = p.getInventory().getSelectedSlot();
        eatSwapSlot = -1;
        eatRounds = 0;
        if (slot < 9) {
            p.getInventory().setSelectedSlot(slot);
        } else {
            // jabłko w głównym ekwipunku: wymień je z aktualnie wybranym slotem paska (po jedzeniu wymieniamy z powrotem)
            mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, slot, eatPrevSlot, SlotActionType.SWAP, p);
            eatSwapSlot = slot;
        }
        eatTicks = 0;
        eatStarted = false;
        state = State.EAT;
    }

    private static void eat(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        eatTicks++;
        if (!p.getMainHandStack().isOf(Items.GOLDEN_APPLE) && !p.getMainHandStack().isOf(Items.ENCHANTED_GOLDEN_APPLE)) {
            // jabłko zniknęło z ręki (zjedzone ostatnie / ktoś zmienił slot)
            if (eatStarted || eatTicks > 10) {
                nextEatOrFinish(mc);
                return;
            }
            return; // poczekaj na synchronizację wymiany slotów
        }
        if (!eatStarted) {
            if (eatTicks < 3) return;
            mc.options.useKey.setPressed(true);
            mc.interactionManager.interactItem(p, Hand.MAIN_HAND); // używa przedmiotu bez klikania w blok
            eatStarted = true;
            eatTicks = 0;
            return;
        }
        mc.options.useKey.setPressed(true);
        if (!p.isUsingItem() && eatTicks > 6) {
            nextEatOrFinish(mc); // zjedzone (albo przerwane)
            return;
        }
        if (eatTicks > 100) {
            GeneratorModule.say("Jedzenie trwa za długo - wracam do pracy.");
            finishEat(mc);
            state = State.IDLE;
        }
    }

    private static void nextEatOrFinish(MinecraftClient mc) {
        mc.options.useKey.setPressed(false);
        eatRounds++;
        if (wantsEat(mc) && eatRounds < 4 && findApple(mc.player) >= 0) {
            eatStarted = false; // jeszcze jedno jabłko
            eatTicks = 0;
            int slot = findApple(mc.player);
            if (slot < 9) mc.player.getInventory().setSelectedSlot(slot);
            return;
        }
        finishEat(mc);
        if (wantsEat(mc) && findApple(mc.player) < 0) {
            GeneratorModule.say("Skończyły się złote jabłka, a głód nadal niski - zatrzymuję bota.");
            stop(mc, null);
            return;
        }
        state = State.IDLE; // wznów chodzenie do bloków
    }

    /** Puszcza klawisz użycia i przywraca wybrany slot / wymienione przedmioty. */
    private static void finishEat(MinecraftClient mc) {
        mc.options.useKey.setPressed(false);
        ClientPlayerEntity p = mc.player;
        if (p == null) return;
        if (eatSwapSlot >= 0 && mc.interactionManager != null) {
            mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, eatSwapSlot, eatPrevSlot, SlotActionType.SWAP, p);
        }
        if (eatPrevSlot >= 0) p.getInventory().setSelectedSlot(eatPrevSlot);
        eatSwapSlot = -1;
        eatPrevSlot = -1;
    }

    // ------------------------------------------------------------------ naprawa

    private static void startAnvil(MinecraftClient mc) {
        forceRepair = false;
        if (hasRepairCommand()) {
            sendRepairCommand(mc);
            return;
        }
        BlockPos a = GenData.anvilPos();
        if (inReach(mc, a, 0)) {
            beginMenu();
            return;
        }
        setReachGoal(a);
        state = State.WALK_ANVIL;
    }

    private static boolean hasRepairCommand() {
        String c = GenData.get().repairCommand;
        return c != null && !c.isBlank();
    }

    /** Naprawa komendą serwera (np. /repair). Jeśli komenda otworzy menu - klikamy slot naprawy jak przy kowadle. */
    private static void sendRepairCommand(MinecraftClient mc) {
        String cmd = GenData.get().repairCommand.trim();
        if (cmd.startsWith("/")) cmd = cmd.substring(1);
        nav.stop(mc);
        mc.player.networkHandler.sendChatCommand(cmd);
        state = State.WAIT_CMD;
        timer = 25;
    }

    private static void waitCmd(MinecraftClient mc) {
        if (mc.currentScreen instanceof HandledScreen<?> && mc.player.currentScreenHandler != mc.player.playerScreenHandler) {
            state = State.CLICK_REPAIR;
            timer = GenData.get().menuDelayTicks;
            return;
        }
        if (timer-- > 0) return;
        state = State.VERIFY;
        timer = 15;
    }

    private static void beginMenu() {
        state = State.OPEN_MENU;
        openAttempts = 0;
        timer = 0;
    }

    private static void walkAnvil(MinecraftClient mc) {
        BlockPos a = GenData.anvilPos();
        if (inReach(mc, a, 0)) {
            nav.stop(mc);
            beginMenu();
            return;
        }
        setReachGoal(a);
        switch (nav.tick(mc, tickCount)) {
            case ARRIVED -> {
                nav.stop(mc);
                beginMenu();
            }
            case FAILED -> {
                nav.stop(mc);
                repairSuspended = true;
                GeneratorModule.say("Nie mogę dojść do kowadła - naprawa wyłączona do ponownego startu.");
                state = State.IDLE;
            }
            default -> { }
        }
    }

    private static void openMenu(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (mc.currentScreen instanceof HandledScreen<?> && p.currentScreenHandler != p.playerScreenHandler) {
            state = State.CLICK_REPAIR;
            timer = GenData.get().menuDelayTicks;
            return;
        }
        if (timer-- > 0) return;
        if (++openAttempts > 4) {
            fail(mc, "Nie udało się otworzyć menu przy kowadle.");
            return;
        }
        BlockPos a = GenData.anvilPos();
        Vec3d c = Vec3d.ofCenter(a);
        lookAt(p, c);
        BlockHitResult hit = new BlockHitResult(c, Direction.UP, a, false);
        mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, hit);
        p.swingHand(Hand.MAIN_HAND);
        timer = 30;
    }

    private static void clickRepair(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (!(mc.currentScreen instanceof HandledScreen<?>)) {
            state = State.VERIFY; // menu zamknęło się samo
            timer = 15;
            return;
        }
        if (timer-- > 0) return;
        ScreenHandler h = p.currentScreenHandler;
        int slot = findRepairSlot(h);
        if (slot < 0) {
            dumpMenu(h);
            fail(mc, "Nie znaleziono slotu naprawy. Ustaw /gen set keyword <tekst> albo /gen set slot <numer> (numery są wyżej na czacie).");
            return;
        }
        mc.interactionManager.clickSlot(h.syncId, slot, 0, SlotActionType.PICKUP, p);
        timer = 10;
        state = State.CLOSE_MENU;
    }

    private static void closeMenu(MinecraftClient mc) {
        if (timer-- > 0) return;
        if (mc.currentScreen != null) mc.player.closeHandledScreen();
        state = State.VERIFY;
        timer = 15;
    }

    private static void verify(MinecraftClient mc) {
        if (timer-- > 0) return;
        if (needsRepair(mc)) {
            if (++repairFailures >= 2) {
                repairSuspended = true;
                GeneratorModule.say("Naprawa nie pomogła 2 razy - wyłączam naprawę do ponownego startu.");
            }
        } else {
            repairFailures = 0;
            statRepairs++;
        }
        state = State.IDLE;
    }

    private static void fail(MinecraftClient mc, String msg) {
        GeneratorModule.say(msg);
        repairSuspended = true;
        if (mc.currentScreen != null && mc.player != null) mc.player.closeHandledScreen();
        state = State.IDLE;
    }

    private static boolean needsRepair(MinecraftClient mc) {
        GenData.Store cfg = GenData.get();
        if (!cfg.repairEnabled || repairSuspended) return false;
        if (!hasRepairCommand() && !GenData.hasAnvil(dim(mc))) return false;
        ItemStack s = mc.player.getMainHandStack();
        if (forceRepair) return true;
        if (!s.isDamageable()) return false;
        int max = s.getMaxDamage();
        int left = max - s.getDamage();
        return left <= cfg.minDurability || left <= max * cfg.repairThreshold;
    }

    private static int findRepairSlot(ScreenHandler h) {
        GenData.Store cfg = GenData.get();
        String[] keys = cfg.repairKeyword == null ? new String[0] : cfg.repairKeyword.toLowerCase().split(",");
        for (int i = 0; i < h.slots.size(); i++) {
            Slot s = h.slots.get(i);
            if (s.inventory instanceof PlayerInventory) continue;
            ItemStack st = s.getStack();
            if (st.isEmpty()) continue;
            StringBuilder text = new StringBuilder(st.getName().getString().toLowerCase());
            LoreComponent lore = st.get(DataComponentTypes.LORE);
            if (lore != null) {
                for (Text line : lore.lines()) text.append(' ').append(line.getString().toLowerCase());
            }
            for (String k : keys) {
                String kk = k.trim();
                if (!kk.isEmpty() && text.indexOf(kk) >= 0) return i;
            }
        }
        if (cfg.repairSlot >= 0 && cfg.repairSlot < h.slots.size()) return cfg.repairSlot;
        return -1;
    }

    private static void dumpMenu(ScreenHandler h) {
        StringBuilder sb = new StringBuilder("Sloty menu: ");
        int shown = 0;
        for (int i = 0; i < h.slots.size() && shown < 20; i++) {
            Slot s = h.slots.get(i);
            if (s.inventory instanceof PlayerInventory) continue;
            ItemStack st = s.getStack();
            if (st.isEmpty()) continue;
            sb.append(i).append('=').append(st.getName().getString()).append("; ");
            shown++;
        }
        GeneratorModule.say(sb.toString());
    }

    // ------------------------------------------------------------------ pomocnicze

    private static boolean onCooldown(BlockPos p, long now) {
        Long cd = cooldown.get(p.asLong());
        return cd != null && cd > now;
    }

    /** Najbliższy (od oczu) gotowy blok - zaznaczony pojedynczo albo ze strefy. */
    private static GenData.Entry pickGenerator(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        Vec3d me = mc.player.getEyePos();
        double best = Double.MAX_VALUE;
        GenData.Entry bestE = null;
        String dim = dim(mc);
        for (GenData.Entry e : GenData.forDim(dim)) {
            if (!isReady(mc, e) || onCooldown(e.pos(), now)) continue;
            double d = Vec3d.ofCenter(e.pos()).squaredDistanceTo(me);
            if (d < best) {
                best = d;
                bestE = e;
            }
        }
        // listy stref są posortowane rosnąco po odległości - bierzemy pierwszy dostępny
        for (GenData.Zone z : GenData.zonesFor(dim)) {
            for (BlockPos pos : Zones.ready(z)) {
                if (onCooldown(pos, now)) continue;
                double d = Vec3d.ofCenter(pos).squaredDistanceTo(me);
                if (d >= best) break;
                Block b = mc.world.getBlockState(pos).getBlock();
                if (b == Blocks.AIR) continue;
                best = d;
                bestE = GenData.synthetic(dim, pos, b);
                break;
            }
        }
        return bestE;
    }

    /**
     * Najbliższy gotowy blok, który JUŻ jest w zasięgu i widoczny (także nad głową / wyżej).
     * Dzięki temu bot nie chodzi, gdy gracz ma blok w zasięgu ręki.
     */
    private static GenData.Entry findInReach(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        Vec3d eye = mc.player.getEyePos();
        double reach = GenData.get().reach;
        double r2 = reach * reach;
        double best = Double.MAX_VALUE;
        GenData.Entry bestE = null;
        String dim = dim(mc);
        for (GenData.Entry e : GenData.forDim(dim)) {
            if (!isReady(mc, e) || onCooldown(e.pos(), now)) continue;
            double d = Vec3d.ofCenter(e.pos()).squaredDistanceTo(eye);
            if (d > r2 || d >= best || !canSee(mc.world, mc.player, eye, e.pos())) continue;
            best = d;
            bestE = e;
        }
        for (GenData.Zone z : GenData.zonesFor(dim)) {
            int checked = 0;
            for (BlockPos pos : Zones.ready(z)) {
                double d = Vec3d.ofCenter(pos).squaredDistanceTo(eye);
                if (d > r2 || d >= best) break;       // lista rosnąca - dalsze są jeszcze dalej
                if (onCooldown(pos, now)) continue;
                if (++checked > 24) break;
                Block b = mc.world.getBlockState(pos).getBlock();
                if (b == Blocks.AIR || !canSee(mc.world, mc.player, eye, pos)) continue;
                best = d;
                bestE = GenData.synthetic(dim, pos, b);
                break;
            }
        }
        return bestE;
    }

    public static boolean isReady(MinecraftClient mc, GenData.Entry e) {
        Block b = e.blockType();
        return b != Blocks.AIR && mc.world.getBlockState(e.pos()).isOf(b);
    }

    private static void coolDown(BlockPos p, long ms) {
        cooldown.put(p.asLong(), System.currentTimeMillis() + ms);
    }

    private static boolean inReach(MinecraftClient mc, BlockPos target, double extra) {
        double reach = GenData.get().reach + extra;
        Vec3d eye = mc.player.getEyePos();
        return eye.squaredDistanceTo(Vec3d.ofCenter(target)) <= reach * reach
                && canSee(mc.world, mc.player, eye, target);
    }

    private static boolean canSee(ClientWorld w, Entity e, Vec3d eye, BlockPos target) {
        BlockHitResult r = w.raycast(new RaycastContext(eye, Vec3d.ofCenter(target),
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, e));
        return r.getType() == HitResult.Type.MISS || r.getBlockPos().equals(target);
    }

    private static void lookAt(ClientPlayerEntity p, Vec3d t) {
        Vec3d e = p.getEyePos();
        double dx = t.x - e.x, dy = t.y - e.y, dz = t.z - e.z;
        double h = Math.sqrt(dx * dx + dz * dz);
        p.setYaw((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        p.setPitch((float) -Math.toDegrees(Math.atan2(dy, h)));
    }

    public static String dim(MinecraftClient mc) {
        return mc.world.getRegistryKey().getValue().toString();
    }

    public static String fmt(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }
}
