package dev.recipebench.fabric;

import dev.recipebench.ModContent;
import dev.recipebench.menu.RecipeBenchMenu;
import dev.recipebench.network.BenchNet;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;

public class RecipeBenchFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        ModContent.registerBlocks((id, block) -> Registry.register(BuiltInRegistries.BLOCK, id, block));
        ModContent.registerItems((id, item) -> Registry.register(BuiltInRegistries.ITEM, id, item));
        ModContent.registerRecipeTypes((id, type) -> Registry.register(BuiltInRegistries.RECIPE_TYPE, id, type));
        ModContent.registerRecipeSerializers((id, serializer) -> Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, id, serializer));
        ModContent.registerMenu((id, menu) -> Registry.register(BuiltInRegistries.MENU, id, menu),
                new MenuType<>(RecipeBenchMenu::new, FeatureFlags.VANILLA_SET));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
                .register(entries -> entries.addAfter(Items.CRAFTING_TABLE, ModContent.RECIPE_BENCH_ITEM));

        PayloadTypeRegistry.playC2S().register(BenchNet.ActionPayload.TYPE, BenchNet.ActionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(BenchNet.PickPayload.TYPE, BenchNet.PickPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BenchNet.ListPayload.TYPE, BenchNet.ListPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BenchNet.PickPayload.TYPE,
                (payload, context) -> BenchNet.handlePick(payload, context.player()));
        ServerPlayNetworking.registerGlobalReceiver(BenchNet.ActionPayload.TYPE,
                (payload, context) -> BenchNet.handleAction(payload, context.player()));
    }
}
