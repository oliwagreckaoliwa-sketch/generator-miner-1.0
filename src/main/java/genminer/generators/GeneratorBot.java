package genminer.generators;

import genminer.nav.GoalReach;
import genminer.nav.Navigator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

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
    public static boolean requestRepair(Minecraft mc) {
        if (!isRunning() || mc.level == null) return false;
        if (!hasRepairCommand() && !GenData.hasAnvil(dim(mc))) return false;
        repairSuspended = false;
        repairFailures = 0;
        forceRepair = true;
        return true;
    }

    /** Liczba gotowych bloków: zaznaczone pojedynczo + bloki w strefach. */
    public static int readyCount(Minecraft mc) {
        if (mc.level == null) return 0;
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

    public static void start(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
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

    public static void stop(Minecraft mc, String msg) {
        if (state == State.OFF) return;
        nav.stop(mc);
        if (state == State.EAT) finishEat(mc);
        if (state == State.DIG) stopDig(mc);
        if (state == State.FLY) ElytraFlight.stop(mc);
        state = State.OFF;
        if (msg != null) GeneratorModule.say(msg);
    }

    public static void toggle(Minecraft mc) {
        if (isRunning()) stop(mc, "Stop.");
        else start(mc);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(Minecraft mc) {
        if (state == State.OFF) return;
        LocalPlayer p = mc.player;
        ClientLevel w = mc.level;
        if (p == null || w == null) {
            state = State.OFF;
            return;
        }

        boolean menuState = state == State.OPEN_MENU || state == State.CLICK_REPAIR
                || state == State.CLOSE_MENU || state == State.VERIFY || state == State.WAIT_CMD;
        if (mc.gui.screen() != null && !menuState) {
            nav.release(mc);
            mc.options.keyUse.setDown(false);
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

    private static void idle(Minecraft mc) {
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
        BlockPos key = pos.immutable();
        // cel nawigacji z zapasem 0,6 bloku, żeby "doszedłem" zawsze oznaczało realny zasięg (bez migotania)
        double reach = Math.max(1.0, GenData.get().reach - 0.6);
        nav.setGoal(key, () -> new GoalReach(key, reach));
    }

    private static void fly(Minecraft mc) {
        switch (ElytraFlight.tick(mc)) {
            case ACTIVE -> { }
            case DONE, ABORT -> state = State.IDLE; // dalej idziemy pieszo (jesteśmy blisko celu)
        }
    }

    private static void walkGen(Minecraft mc) {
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

    private static void atGen(Minecraft mc) {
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
        if (GenData.get().faceGenerator) lookAt(mc.player, Vec3.atCenterOf(t));
        if (++ticksAtGen > GenData.get().waitTimeoutSec * 20) {
            coolDown(t, 30_000);
            GeneratorModule.say("Generator " + fmt(t) + " nie został zniszczony w czasie - pomijam na 30 s.");
            state = State.IDLE;
        }
    }

    // ------------------------------------------------------------------ auto kopanie (partie po N bloków)

    /** Zbiera do N najbliższych gotowych bloków w zasięgu (widocznych) i zaczyna je kopać po kolei. */
    private static boolean beginDig(Minecraft mc) {
        int n = Math.max(1, GenData.get().digBatch);
        digQueue.clear();
        long now = System.currentTimeMillis();
        Vec3 eye = mc.player.getEyePosition();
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
                if (Vec3.atCenterOf(pos).distanceToSqr(eye) > r2) break; // lista rosnąca
                if (onCooldown(pos, now)) continue;
                cands.add(pos);
                if (++taken >= n * 4) break;
            }
        }
        cands.sort(java.util.Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(eye)));
        for (BlockPos pos : cands) {
            if (digQueue.size() >= n) break;
            if (Vec3.atCenterOf(pos).distanceToSqr(eye) > r2 || digQueue.contains(pos)) continue;
            if (mc.level.getBlockState(pos).isAir() || !canSee(mc.level, mc.player, eye, pos)) continue;
            digQueue.add(pos.immutable());
        }
        if (digQueue.isEmpty()) return false;
        digTicks = 0;
        digAimMisses = 0;
        state = State.DIG;
        return true;
    }

    private static void dig(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (digQueue.isEmpty()) {
            stopDig(mc);
            state = State.IDLE; // partia skończona - następna (z ewentualnym podejściem)
            return;
        }
        BlockPos t = digQueue.get(0);
        if (mc.level.getBlockState(t).isAir()) {
            statCycles++;
            digQueue.remove(0);
            digTicks = 0;
            digAimMisses = 0;
            return;
        }
        Vec3 eye = p.getEyePosition();
        Vec3 c = Vec3.atCenterOf(t);
        double reach = GenData.get().reach + 1.0;
        if (eye.distanceToSqr(c) > reach * reach || !canSee(mc.level, p, eye, t)) {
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
        Direction side = Direction.getApproximateNearest(eye.x - c.x, eye.y - c.y, eye.z - c.z);
        mc.gameMode.continueDestroyBlock(t, side);
        p.swing(InteractionHand.MAIN_HAND);
        if (++digTicks > 300) {
            coolDown(t, 30_000);
            GeneratorModule.say("Nie mogę wykopać bloku " + fmt(t) + " - pomijam na 30 s.");
            digQueue.remove(0);
            digTicks = 0;
        }
    }

    private static void stopDig(Minecraft mc) {
        digQueue.clear();
        if (mc.gameMode != null) mc.gameMode.stopDestroyBlock();
    }

    // ------------------------------------------------------------------ auto eat

    private static boolean wantsEat(Minecraft mc) {
        GenData.Store cfg = GenData.get();
        return cfg.autoEat && mc.player.getFoodData().getFoodLevel() <= cfg.eatBelow;
    }

    /** Slot ekwipunku (0-35) ze złotym jabłkiem albo -1. Zwykłe jabłko ma pierwszeństwo przed zaklętym. */
    private static int findApple(LocalPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) if (inv.getItem(i).is(Items.GOLDEN_APPLE)) return i;
        for (int i = 0; i < 36; i++) if (inv.getItem(i).is(Items.ENCHANTED_GOLDEN_APPLE)) return i;
        return -1;
    }

    private static void beginEat(Minecraft mc) {
        LocalPlayer p = mc.player;
        int slot = findApple(p);
        if (slot < 0) {
            GeneratorModule.say("Głód " + p.getFoodData().getFoodLevel() + "/20, a nie mam złotego jabłka - zatrzymuję bota.");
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
            mc.gameMode.handleContainerInput(p.inventoryMenu.containerId, slot, eatPrevSlot, ContainerInput.SWAP, p);
            eatSwapSlot = slot;
        }
        eatTicks = 0;
        eatStarted = false;
        state = State.EAT;
    }

    private static void eat(Minecraft mc) {
        LocalPlayer p = mc.player;
        eatTicks++;
        if (!p.getMainHandItem().is(Items.GOLDEN_APPLE) && !p.getMainHandItem().is(Items.ENCHANTED_GOLDEN_APPLE)) {
            // jabłko zniknęło z ręki (zjedzone ostatnie / ktoś zmienił slot)
            if (eatStarted || eatTicks > 10) {
                nextEatOrFinish(mc);
                return;
            }
            return; // poczekaj na synchronizację wymiany slotów
        }
        if (!eatStarted) {
            if (eatTicks < 3) return;
            mc.options.keyUse.setDown(true);
            mc.gameMode.useItem(p, InteractionHand.MAIN_HAND); // używa przedmiotu bez klikania w blok
            eatStarted = true;
            eatTicks = 0;
            return;
        }
        mc.options.keyUse.setDown(true);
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

    private static void nextEatOrFinish(Minecraft mc) {
        mc.options.keyUse.setDown(false);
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
    private static void finishEat(Minecraft mc) {
        mc.options.keyUse.setDown(false);
        LocalPlayer p = mc.player;
        if (p == null) return;
        if (eatSwapSlot >= 0 && mc.gameMode != null) {
            mc.gameMode.handleContainerInput(p.inventoryMenu.containerId, eatSwapSlot, eatPrevSlot, ContainerInput.SWAP, p);
        }
        if (eatPrevSlot >= 0) p.getInventory().setSelectedSlot(eatPrevSlot);
        eatSwapSlot = -1;
        eatPrevSlot = -1;
    }

    // ------------------------------------------------------------------ naprawa

    private static void startAnvil(Minecraft mc) {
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
    private static void sendRepairCommand(Minecraft mc) {
        String cmd = GenData.get().repairCommand.trim();
        if (cmd.startsWith("/")) cmd = cmd.substring(1);
        nav.stop(mc);
        mc.player.connection.sendCommand(cmd);
        state = State.WAIT_CMD;
        timer = 25;
    }

    private static void waitCmd(Minecraft mc) {
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> && mc.player.containerMenu != mc.player.inventoryMenu) {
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

    private static void walkAnvil(Minecraft mc) {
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

    private static void openMenu(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> && p.containerMenu != p.inventoryMenu) {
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
        Vec3 c = Vec3.atCenterOf(a);
        lookAt(p, c);
        BlockHitResult hit = new BlockHitResult(c, Direction.UP, a, false);
        mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit);
        p.swing(InteractionHand.MAIN_HAND);
        timer = 30;
    }

    private static void clickRepair(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?>)) {
            state = State.VERIFY; // menu zamknęło się samo
            timer = 15;
            return;
        }
        if (timer-- > 0) return;
        AbstractContainerMenu h = p.containerMenu;
        int slot = findRepairSlot(h);
        if (slot < 0) {
            dumpMenu(h);
            fail(mc, "Nie znaleziono slotu naprawy. Ustaw /gen set keyword <tekst> albo /gen set slot <numer> (numery są wyżej na czacie).");
            return;
        }
        mc.gameMode.handleContainerInput(h.containerId, slot, 0, ContainerInput.PICKUP, p);
        timer = 10;
        state = State.CLOSE_MENU;
    }

    private static void closeMenu(Minecraft mc) {
        if (timer-- > 0) return;
        if (mc.gui.screen() != null) mc.player.closeContainer();
        state = State.VERIFY;
        timer = 15;
    }

    private static void verify(Minecraft mc) {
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

    private static void fail(Minecraft mc, String msg) {
        GeneratorModule.say(msg);
        repairSuspended = true;
        if (mc.gui.screen() != null && mc.player != null) mc.player.closeContainer();
        state = State.IDLE;
    }

    private static boolean needsRepair(Minecraft mc) {
        GenData.Store cfg = GenData.get();
        if (!cfg.repairEnabled || repairSuspended) return false;
        if (!hasRepairCommand() && !GenData.hasAnvil(dim(mc))) return false;
        ItemStack s = mc.player.getMainHandItem();
        if (forceRepair) return true;
        if (!s.isDamageableItem()) return false;
        int max = s.getMaxDamage();
        int left = max - s.getDamageValue();
        return left <= cfg.minDurability || left <= max * cfg.repairThreshold;
    }

    private static int findRepairSlot(AbstractContainerMenu h) {
        GenData.Store cfg = GenData.get();
        String[] keys = cfg.repairKeyword == null ? new String[0] : cfg.repairKeyword.toLowerCase().split(",");
        for (int i = 0; i < h.slots.size(); i++) {
            Slot s = h.slots.get(i);
            if (s.container instanceof Inventory) continue;
            ItemStack st = s.getItem();
            if (st.isEmpty()) continue;
            StringBuilder text = new StringBuilder(st.getHoverName().getString().toLowerCase());
            ItemLore lore = st.get(DataComponents.LORE);
            if (lore != null) {
                for (Component line : lore.lines()) text.append(' ').append(line.getString().toLowerCase());
            }
            for (String k : keys) {
                String kk = k.trim();
                if (!kk.isEmpty() && text.indexOf(kk) >= 0) return i;
            }
        }
        if (cfg.repairSlot >= 0 && cfg.repairSlot < h.slots.size()) return cfg.repairSlot;
        return -1;
    }

    private static void dumpMenu(AbstractContainerMenu h) {
        StringBuilder sb = new StringBuilder("Sloty menu: ");
        int shown = 0;
        for (int i = 0; i < h.slots.size() && shown < 20; i++) {
            Slot s = h.slots.get(i);
            if (s.container instanceof Inventory) continue;
            ItemStack st = s.getItem();
            if (st.isEmpty()) continue;
            sb.append(i).append('=').append(st.getHoverName().getString()).append("; ");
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
    private static GenData.Entry pickGenerator(Minecraft mc) {
        long now = System.currentTimeMillis();
        Vec3 me = mc.player.getEyePosition();
        double best = Double.MAX_VALUE;
        GenData.Entry bestE = null;
        String dim = dim(mc);
        for (GenData.Entry e : GenData.forDim(dim)) {
            if (!isReady(mc, e) || onCooldown(e.pos(), now)) continue;
            double d = Vec3.atCenterOf(e.pos()).distanceToSqr(me);
            if (d < best) {
                best = d;
                bestE = e;
            }
        }
        // listy stref są posortowane rosnąco po odległości - bierzemy pierwszy dostępny
        for (GenData.Zone z : GenData.zonesFor(dim)) {
            for (BlockPos pos : Zones.ready(z)) {
                if (onCooldown(pos, now)) continue;
                double d = Vec3.atCenterOf(pos).distanceToSqr(me);
                if (d >= best) break;
                Block b = mc.level.getBlockState(pos).getBlock();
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
    private static GenData.Entry findInReach(Minecraft mc) {
        long now = System.currentTimeMillis();
        Vec3 eye = mc.player.getEyePosition();
        double reach = GenData.get().reach;
        double r2 = reach * reach;
        double best = Double.MAX_VALUE;
        GenData.Entry bestE = null;
        String dim = dim(mc);
        for (GenData.Entry e : GenData.forDim(dim)) {
            if (!isReady(mc, e) || onCooldown(e.pos(), now)) continue;
            double d = Vec3.atCenterOf(e.pos()).distanceToSqr(eye);
            if (d > r2 || d >= best || !canSee(mc.level, mc.player, eye, e.pos())) continue;
            best = d;
            bestE = e;
        }
        for (GenData.Zone z : GenData.zonesFor(dim)) {
            int checked = 0;
            for (BlockPos pos : Zones.ready(z)) {
                double d = Vec3.atCenterOf(pos).distanceToSqr(eye);
                if (d > r2 || d >= best) break;       // lista rosnąca - dalsze są jeszcze dalej
                if (onCooldown(pos, now)) continue;
                if (++checked > 24) break;
                Block b = mc.level.getBlockState(pos).getBlock();
                if (b == Blocks.AIR || !canSee(mc.level, mc.player, eye, pos)) continue;
                best = d;
                bestE = GenData.synthetic(dim, pos, b);
                break;
            }
        }
        return bestE;
    }

    public static boolean isReady(Minecraft mc, GenData.Entry e) {
        Block b = e.blockType();
        return b != Blocks.AIR && mc.level.getBlockState(e.pos()).is(b);
    }

    private static void coolDown(BlockPos p, long ms) {
        cooldown.put(p.asLong(), System.currentTimeMillis() + ms);
    }

    private static boolean inReach(Minecraft mc, BlockPos target, double extra) {
        double reach = GenData.get().reach + extra;
        Vec3 eye = mc.player.getEyePosition();
        return eye.distanceToSqr(Vec3.atCenterOf(target)) <= reach * reach
                && canSee(mc.level, mc.player, eye, target);
    }

    private static boolean canSee(ClientLevel w, Entity e, Vec3 eye, BlockPos target) {
        BlockHitResult r = w.clip(new ClipContext(eye, Vec3.atCenterOf(target),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, e));
        return r.getType() == HitResult.Type.MISS || r.getBlockPos().equals(target);
    }

    private static void lookAt(LocalPlayer p, Vec3 t) {
        Vec3 e = p.getEyePosition();
        double dx = t.x - e.x, dy = t.y - e.y, dz = t.z - e.z;
        double h = Math.sqrt(dx * dx + dz * dz);
        p.setYRot((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        p.setXRot((float) -Math.toDegrees(Math.atan2(dy, h)));
    }

    public static String dim(Minecraft mc) {
        return mc.level.dimension().identifier().toString();
    }

    public static String fmt(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }
}
