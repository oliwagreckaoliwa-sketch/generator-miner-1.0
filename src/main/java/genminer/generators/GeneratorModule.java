package genminer.generators;

import genminer.hud.HudRenderer;
import genminer.keybinds.KeybindManager;
import genminer.notifications.NotificationManager;
import genminer.render.Highlights;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/** Rejestruje wszystkie elementy moda: dane, bot, komendy, skróty, HUD, podświetlenia. */
public final class GeneratorModule {
    public static final NotificationManager notifications = new NotificationManager();

    private GeneratorModule() {}

    public static void init() {
        GenData.load();
        KeybindManager.register();
        HudRenderer.register();
        Highlights.register();

        ClientTickEvents.START_CLIENT_TICK.register(GeneratorBot::tick);
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            KeybindManager.tick(c);
            AutoRejoin.tick(c);
            Zones.tick(c);
            GenData.tick();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            GeneratorBot.stop(client, null);
            GenData.save();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            GeneratorBot.stop(client, null);
            GenData.save();
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                GenCommands.register(dispatcher));
    }

    /** Komunikat na czacie i toast. */
    public static void say(String msg) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal("\u00a76[Gen] \u00a7f" + msg), false);
        }
        notifications.info(msg);
    }
}
