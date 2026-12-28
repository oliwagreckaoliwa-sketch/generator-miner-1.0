package genminer.keybinds;

import genminer.generators.GenActions;
import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import genminer.generators.GeneratorModule;
import genminer.gui.MainScreen;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** Skróty konfigurowalne w Opcje -> Sterowanie -> Generator Miner. */
public final class KeybindManager {
    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("genminer", "category"));
    public static KeyBinding openGui;
    public static KeyBinding toggleBot;
    public static KeyBinding addBlock;
    public static KeyBinding removeBlock;
    public static KeyBinding setAnvil;
    public static KeyBinding toggleHud;
    public static KeyBinding zoneCorner1;
    public static KeyBinding zoneCorner2;
    public static KeyBinding zoneAuto;
    public static KeyBinding toggleEat;
    public static KeyBinding toggleDig;

    private KeybindManager() {}

    private static KeyBinding reg(String id, int key) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(id, InputUtil.Type.KEYSYM, key, CATEGORY));
    }

    public static void register() {
        openGui = reg("key.genminer.open_gui", GLFW.GLFW_KEY_G);
        toggleBot = reg("key.genminer.toggle_bot", GLFW.GLFW_KEY_H);
        addBlock = reg("key.genminer.add_block", GLFW.GLFW_KEY_UNKNOWN);
        removeBlock = reg("key.genminer.remove_block", GLFW.GLFW_KEY_UNKNOWN);
        setAnvil = reg("key.genminer.set_anvil", GLFW.GLFW_KEY_UNKNOWN);
        toggleHud = reg("key.genminer.toggle_hud", GLFW.GLFW_KEY_UNKNOWN);
        zoneCorner1 = reg("key.genminer.zone_corner1", GLFW.GLFW_KEY_UNKNOWN);
        zoneCorner2 = reg("key.genminer.zone_corner2", GLFW.GLFW_KEY_UNKNOWN);
        zoneAuto = reg("key.genminer.zone_auto", GLFW.GLFW_KEY_UNKNOWN);
        toggleEat = reg("key.genminer.toggle_eat", GLFW.GLFW_KEY_UNKNOWN);
        toggleDig = reg("key.genminer.toggle_dig", GLFW.GLFW_KEY_UNKNOWN);
    }

    public static void tick(MinecraftClient c) {
        boolean inGame = c.player != null && c.world != null;
        boolean free = inGame && c.currentScreen == null;
        while (openGui.wasPressed()) { if (free) c.setScreen(new MainScreen()); }
        while (toggleBot.wasPressed()) { if (inGame) GeneratorBot.toggle(c); }
        while (addBlock.wasPressed()) { if (free) GenActions.add(); }
        while (removeBlock.wasPressed()) { if (free) GenActions.remove(); }
        while (setAnvil.wasPressed()) { if (free) GenActions.setAnvil(); }
        while (zoneCorner1.wasPressed()) { if (free) GenActions.setCorner(1); }
        while (zoneCorner2.wasPressed()) { if (free) GenActions.setCorner(2); }
        while (zoneAuto.wasPressed()) { if (free) GenActions.autoZone(8); }
        while (toggleEat.wasPressed()) {
            GenData.Store st = GenData.get();
            st.autoEat = !st.autoEat;
            GenData.markDirty();
            GeneratorModule.say("Auto eat " + (st.autoEat ? "ON" : "OFF"));
        }
        while (toggleDig.wasPressed()) {
            GenData.Store st = GenData.get();
            st.autoDig = !st.autoDig;
            GenData.markDirty();
            GeneratorModule.say("Auto dig " + (st.autoDig ? "ON" : "OFF"));
        }
        while (toggleHud.wasPressed()) {
            GenData.Store cfg = GenData.get();
            cfg.hudVisible = !cfg.hudVisible;
            GenData.markDirty();
        }
    }
}
