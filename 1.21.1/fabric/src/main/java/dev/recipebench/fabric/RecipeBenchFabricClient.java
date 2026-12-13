package dev.recipebench.fabric;

import dev.recipebench.ModContent;
import dev.recipebench.client.RecipeBenchScreen;
import dev.recipebench.network.BenchNet;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.MenuScreens;

public class RecipeBenchFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MenuScreens.register(ModContent.MENU, RecipeBenchScreen::new);
        ClientPlayNetworking.registerGlobalReceiver(BenchNet.ListPayload.TYPE,
                (payload, context) -> BenchNet.handleList(payload));
    }
}
