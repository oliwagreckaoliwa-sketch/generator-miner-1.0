package genminer.generators;

import java.util.Locale;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.slot.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.component.type.LoreComponent;

/**
 * Automatyczny powrót po wyrzuceniu z trybu (np. przez pakiety / antycheat): gdy bot działa, a w ręce jest
 * kompas (lobby), klika kompas prawym, wybiera w menu tryb (domyślnie boxpvp-practice), po wejściu wpisuje
 * komendę (domyślnie /warp bezpieczna), czeka kilka sekund i wznawia pracę bota.
 * Wszystko zwykłymi akcjami gracza: prawy klik, kliknięcie slotu menu, komenda czatu.
 */
public final class AutoRejoin {
    private enum Phase { IDLE, WAIT_OPEN, PICK, WAIT_JOIN, SEND_CMD, WAIT_RESUME }

    private static final int TRIGGER_TICKS = 40;   // tyle ticków z rzędu kompas w ręce przy działającym bocie
    private static final int MAX_ATTEMPTS = 3;

    private static Phase phase = Phase.IDLE;
    private static int ticks;
    private static int compassTicks;
    private static int attempts;
    private static boolean resume;

    private AutoRejoin() {}

    public static boolean active() {
        return phase != Phase.IDLE;
    }

    public static String statusText() {
        return switch (phase) {
            case IDLE -> "";
            case WAIT_OPEN -> "REJOIN: opening compass";
            case PICK -> "REJOIN: choosing mode";
            case WAIT_JOIN -> "REJOIN: joining";
            case SEND_CMD -> "REJOIN: warp";
            case WAIT_RESUME -> "REJOIN: resuming";
        };
    }

    /** Ręczny test: /gen rejoin now (np. gdy stoisz w lobby z kompasem w ręce). */
    public static void begin(MinecraftClient mc, boolean manual) {
        resume = GeneratorBot.isRunning() || !manual;
        if (GeneratorBot.isRunning()) GeneratorBot.stop(mc, "Wyrzucono z trybu - wracam przez kompas.");
        else if (manual) GeneratorModule.say("Auto rejoin (test): kompas -> menu -> warp.");
        attempts = 0;
        enter(Phase.WAIT_OPEN);
    }

    public static void cancel(MinecraftClient mc) {
        phase = Phase.IDLE;
        compassTicks = 0;
        if (mc != null && mc.options != null) mc.options.useKey.setPressed(false);
    }

    private static void enter(Phase p) {
        phase = p;
        ticks = 0;
    }

    public static void tick(MinecraftClient mc) {
        GenData.Store cfg = GenData.get();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) return; // zmiana serwera / ładowanie - czekamy
        ticks++;
        switch (phase) {
            case IDLE -> {
                boolean holding = p.getMainHandStack().isOf(Items.COMPASS);
                if (cfg.autoRejoin && GeneratorBot.isRunning() && holding && mc.currentScreen == null) {
                    if (++compassTicks >= TRIGGER_TICKS) {
                        compassTicks = 0;
                        begin(mc, false);
                    }
                } else {
                    compassTicks = 0;
                }
            }
            case WAIT_OPEN -> {
                if (mc.currentScreen instanceof HandledScreen<?>) {
                    enter(Phase.PICK);
                    return;
                }
                if (mc.currentScreen != null) return;
                if (!p.getMainHandStack().isOf(Items.COMPASS)) selectCompass(p);
                if (ticks == 2 || ticks % 40 == 0) {
                    if (p.getMainHandStack().isOf(Items.COMPASS)) {
                        mc.interactionManager.interactItem(p, Hand.MAIN_HAND); // prawy klik kompasem
                        p.swingHand(Hand.MAIN_HAND);
                    }
                }
                if (ticks > 160) fail(mc, "menu kompasu się nie otworzyło");
            }
            case PICK -> {
                if (!(mc.currentScreen instanceof HandledScreen<?>)) {
                    enter(Phase.WAIT_OPEN); // menu zniknęło - spróbuj jeszcze raz
                    return;
                }
                if (ticks < 8) return; // daj serwerowi wypełnić menu
                ScreenHandler h = p.currentScreenHandler;
                int slot = findSlot(h, cfg.rejoinMenu);
                if (slot >= 0) {
                    mc.interactionManager.clickSlot(h.syncId, slot, 0, SlotActionType.PICKUP, p);
                    GeneratorModule.say("Auto rejoin: wybrano \"" + cfg.rejoinMenu + "\" (slot " + slot + ").");
                    enter(Phase.WAIT_JOIN);
                } else if (ticks > 60) {
                    dump(h);
                    p.closeHandledScreen();
                    fail(mc, "nie znaleziono \"" + cfg.rejoinMenu + "\" w menu (ustaw /gen set rejoinmenu <tekst>)");
                }
            }
            case WAIT_JOIN -> {
                if (ticks > 100 && mc.currentScreen instanceof HandledScreen<?>) p.closeHandledScreen();
                boolean left = !p.getMainHandStack().isOf(Items.COMPASS);
                if ((ticks >= 60 && left) || ticks >= 400) enter(Phase.SEND_CMD);
            }
            case SEND_CMD -> {
                if (ticks < 20 || mc.currentScreen != null) return;
                String cmd = cfg.rejoinCommand == null ? "" : cfg.rejoinCommand.trim();
                if (cmd.startsWith("/")) cmd = cmd.substring(1);
                if (!cmd.isEmpty()) p.networkHandler.sendChatCommand(cmd);
                enter(Phase.WAIT_RESUME);
            }
            case WAIT_RESUME -> {
                if (ticks < cfg.rejoinWaitSec * 20) return;
                attempts = 0;
                phase = Phase.IDLE;
                if (resume) {
                    GeneratorModule.say("Auto rejoin: wznawiam pracę.");
                    GeneratorBot.start(mc);
                }
            }
        }
    }

    private static void fail(MinecraftClient mc, String why) {
        attempts++;
        if (attempts >= MAX_ATTEMPTS) {
            GeneratorModule.say("Auto rejoin: poddaję się po " + MAX_ATTEMPTS + " próbach (" + why + ").");
            phase = Phase.IDLE;
            attempts = 0;
            return;
        }
        GeneratorModule.say("Auto rejoin: " + why + " - próba " + (attempts + 1) + "/" + MAX_ATTEMPTS + " za 5 s.");
        enter(Phase.WAIT_OPEN);
        ticks = -100; // pauza ~5 s przed kolejną próbą
    }

    private static void selectCompass(ClientPlayerEntity p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            if (inv.getStack(i).isOf(Items.COMPASS)) {
                inv.setSelectedSlot(i);
                return;
            }
        }
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static int findSlot(ScreenHandler h, String keyword) {
        if (keyword == null || keyword.isBlank()) return -1;
        String key = norm(keyword);
        for (int i = 0; i < h.slots.size(); i++) {
            Slot s = h.slots.get(i);
            if (s.inventory instanceof PlayerInventory) continue;
            ItemStack st = s.getStack();
            if (st.isEmpty()) continue;
            StringBuilder text = new StringBuilder(st.getName().getString());
            LoreComponent lore = st.get(DataComponentTypes.LORE);
            if (lore != null) {
                for (Text line : lore.lines()) text.append(' ').append(line.getString());
            }
            if (norm(text.toString()).contains(key)) return i;
        }
        return -1;
    }

    private static void dump(ScreenHandler h) {
        StringBuilder sb = new StringBuilder("Sloty menu kompasu: ");
        int shown = 0;
        for (int i = 0; i < h.slots.size() && shown < 24; i++) {
            Slot s = h.slots.get(i);
            if (s.inventory instanceof PlayerInventory) continue;
            ItemStack st = s.getStack();
            if (st.isEmpty()) continue;
            sb.append(i).append('=').append(st.getName().getString()).append("; ");
            shown++;
        }
        GeneratorModule.say(sb.toString());
    }
}
