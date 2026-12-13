package dev.recipebench.neoforge;

import dev.recipebench.ModContent;
import dev.recipebench.RecipeBench;
import dev.recipebench.client.RecipeBenchScreen;
import dev.recipebench.menu.RecipeBenchMenu;
import dev.recipebench.network.BenchNet;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(RecipeBench.MOD_ID)
public class RecipeBenchNeoForge {
    public RecipeBenchNeoForge(IEventBus bus, Dist dist) {
        bus.addListener(RecipeBenchNeoForge::register);
        bus.addListener(RecipeBenchNeoForge::creativeTabs);
        bus.addListener(RecipeBenchNeoForge::payloads);
        if (dist.isClient()) {
            Client.init(bus);
        }
    }

    private static void register(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> ModContent.registerBlocks(helper::register));
        event.register(Registries.ITEM, helper -> ModContent.registerItems(helper::register));
        event.register(Registries.RECIPE_TYPE, helper -> ModContent.registerRecipeTypes(helper::register));
        event.register(Registries.RECIPE_SERIALIZER, helper -> ModContent.registerRecipeSerializers(helper::register));
        event.register(Registries.MENU, helper -> ModContent.registerMenu(helper::register,
                IMenuTypeExtension.create((id, inventory, buf) -> new RecipeBenchMenu(id, inventory))));
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(BenchNet.ActionPayload.TYPE, BenchNet.ActionPayload.CODEC,
                (payload, context) -> BenchNet.handleAction(payload, context.player()));
        registrar.playToServer(BenchNet.PickPayload.TYPE, BenchNet.PickPayload.CODEC,
                (payload, context) -> BenchNet.handlePick(payload, context.player()));
        registrar.playToClient(BenchNet.ListPayload.TYPE, BenchNet.ListPayload.CODEC,
                (payload, context) -> BenchNet.handleList(payload));
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.insertAfter(new ItemStack(Items.CRAFTING_TABLE), new ItemStack(ModContent.RECIPE_BENCH_ITEM),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    private static final class Client {
        static void init(IEventBus bus) {
            bus.addListener((RegisterMenuScreensEvent event) -> event.register(ModContent.MENU, RecipeBenchScreen::new));
        }
    }
}
