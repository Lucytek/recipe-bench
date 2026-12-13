package dev.recipebench.forge;

import dev.recipebench.ModContent;
import dev.recipebench.RecipeBench;
import dev.recipebench.client.RecipeBenchScreen;
import dev.recipebench.menu.RecipeBenchMenu;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.RegisterEvent;

@Mod(RecipeBench.MOD_ID)
public class RecipeBenchForge {
    public RecipeBenchForge() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        bus.addListener(RecipeBenchForge::register);
        bus.addListener(RecipeBenchForge::creativeTabs);
        ForgeNet.register();
        if (FMLEnvironment.dist == Dist.CLIENT) {
            Client.init(bus);
        }
    }

    private static void register(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> ModContent.registerBlocks(helper::register));
        event.register(Registries.ITEM, helper -> ModContent.registerItems(helper::register));
        event.register(Registries.RECIPE_TYPE, helper -> ModContent.registerRecipeTypes(helper::register));
        event.register(Registries.RECIPE_SERIALIZER, helper -> ModContent.registerRecipeSerializers(helper::register));
        event.register(Registries.MENU, helper -> ModContent.registerMenu(helper::register,
                new MenuType<>(RecipeBenchMenu::new, FeatureFlags.VANILLA_SET)));
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.getEntries().putAfter(new ItemStack(Items.CRAFTING_TABLE), new ItemStack(ModContent.RECIPE_BENCH_ITEM),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    private static final class Client {
        static void init(IEventBus bus) {
            bus.addListener((FMLClientSetupEvent event) ->
                    event.enqueueWork(() -> MenuScreens.register(ModContent.MENU, RecipeBenchScreen::new)));
        }
    }
}
