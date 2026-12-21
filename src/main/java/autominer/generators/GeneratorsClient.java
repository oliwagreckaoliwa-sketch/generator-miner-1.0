package autominer.generators;

import net.fabricmc.api.ClientModInitializer;

/** Punkt wejścia samodzielnego moda. */
public class GeneratorsClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        GeneratorModule.init();
    }
}
