package genminer.keybinds;

import com.mojang.blaze3d.platform.InputConstants;
import genminer.generators.GenActions;
import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import genminer.generators.GeneratorModule;
import genminer.gui.MainScreen;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Skróty konfigurowalne w Opcje -> Sterowanie -> Generator Miner. */
public final class KeybindManager {
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("genminer", "category"));
    public static KeyMapping openGui;
    public static KeyMapping toggleBot;
    public static KeyMapping addBlock;
    public static KeyMapping removeBlock;
    public static KeyMapping setAnvil;
    public static KeyMapping toggleHud;
    public static KeyMapping zoneCorner1;
    public static KeyMapping zoneCorner2;
    public static KeyMapping zoneAuto;
    public static KeyMapping toggleEat;
    public static KeyMapping toggleDig;

    private KeybindManager() {}

    private static KeyMapping reg(String id, int key) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(id, InputConstants.Type.KEYSYM, key, CATEGORY));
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

    public static void tick(Minecraft c) {
        boolean inGame = c.player != null && c.level != null;
        boolean free = inGame && c.gui.screen() == null;
        while (openGui.consumeClick()) { if (free) c.gui.setScreen(new MainScreen()); }
        while (toggleBot.consumeClick()) { if (inGame) GeneratorBot.toggle(c); }
        while (addBlock.consumeClick()) { if (free) GenActions.add(); }
        while (removeBlock.consumeClick()) { if (free) GenActions.remove(); }
        while (setAnvil.consumeClick()) { if (free) GenActions.setAnvil(); }
        while (zoneCorner1.consumeClick()) { if (free) GenActions.setCorner(1); }
        while (zoneCorner2.consumeClick()) { if (free) GenActions.setCorner(2); }
        while (zoneAuto.consumeClick()) { if (free) GenActions.autoZone(8); }
        while (toggleEat.consumeClick()) {
            GenData.Store st = GenData.get();
            st.autoEat = !st.autoEat;
            GenData.markDirty();
            GeneratorModule.say("Auto eat " + (st.autoEat ? "ON" : "OFF"));
        }
        while (toggleDig.consumeClick()) {
            GenData.Store st = GenData.get();
            st.autoDig = !st.autoDig;
            GenData.markDirty();
            GeneratorModule.say("Auto dig " + (st.autoDig ? "ON" : "OFF"));
        }
        while (toggleHud.consumeClick()) {
            GenData.Store cfg = GenData.get();
            cfg.hudVisible = !cfg.hudVisible;
            GenData.markDirty();
        }
    }
}
