package genminer;

import genminer.generators.GeneratorModule;
import net.fabricmc.api.ClientModInitializer;

/** Punkt wejścia moda Generator Miner. */
public class GeneratorMiner implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        GeneratorModule.init();
    }
}
