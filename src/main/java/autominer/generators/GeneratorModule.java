package autominer.generators;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/** Punkt wejścia modułu. Wywołaj GeneratorModule.init() z onInitializeClient() w głównym modzie. */
public final class GeneratorModule {
    private GeneratorModule() {}

    public static void init() {
        GenData.load();
        ClientTickEvents.START_CLIENT_TICK.register(GeneratorBot::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> GeneratorBot.stop(client, null));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                GenCommands.register(dispatcher));
    }

    public static void say(String msg) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal("\u00a76[Gen] \u00a7f" + msg), false);
        }
    }
}
