package dev.recipebench;

import dev.recipebench.menu.RecipeBenchMenu;
import dev.recipebench.recipe.AnvilRecipe;
import dev.recipebench.recipe.AnvilRepairRecipe;
import dev.recipebench.recipe.SimpleSerializer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;

import java.util.function.BiConsumer;

/**
 * Tutti gli oggetti registrati dalla mod. Ogni loader chiama i metodi register* con il proprio sistema di registrazione.
 */
public final class ModContent {
    public static Block RECIPE_BENCH;
    public static Item RECIPE_BENCH_ITEM;
    public static MenuType<RecipeBenchMenu> MENU;
    public static RecipeType<AnvilRecipe> ANVIL_TYPE;
    public static RecipeType<AnvilRepairRecipe> ANVIL_REPAIR_TYPE;
    public static RecipeSerializer<AnvilRecipe> ANVIL_SERIALIZER;
    public static RecipeSerializer<AnvilRepairRecipe> ANVIL_REPAIR_SERIALIZER;

    private ModContent() {
    }

    public static void registerBlocks(BiConsumer<ResourceLocation, Block> r) {
        RECIPE_BENCH = new RecipeBenchBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOD)
                .instrument(NoteBlockInstrument.BASS)
                .strength(2.5F)
                .sound(SoundType.WOOD)
                .ignitedByLava());
        r.accept(RecipeBench.id("recipe_bench"), RECIPE_BENCH);
    }

    public static void registerItems(BiConsumer<ResourceLocation, Item> r) {
        RECIPE_BENCH_ITEM = new BlockItem(RECIPE_BENCH, new Item.Properties());
        r.accept(RecipeBench.id("recipe_bench"), RECIPE_BENCH_ITEM);
    }

    public static void registerRecipeTypes(BiConsumer<ResourceLocation, RecipeType<?>> r) {
        ANVIL_TYPE = recipeType("anvil");
        ANVIL_REPAIR_TYPE = recipeType("anvil_repair");
        r.accept(RecipeBench.id("anvil"), ANVIL_TYPE);
        r.accept(RecipeBench.id("anvil_repair"), ANVIL_REPAIR_TYPE);
    }

    public static void registerRecipeSerializers(BiConsumer<ResourceLocation, RecipeSerializer<?>> r) {
        ANVIL_SERIALIZER = new SimpleSerializer<>(AnvilRecipe.CODEC, AnvilRecipe.STREAM_CODEC);
        ANVIL_REPAIR_SERIALIZER = new SimpleSerializer<>(AnvilRepairRecipe.CODEC, AnvilRepairRecipe.STREAM_CODEC);
        r.accept(RecipeBench.id("anvil"), ANVIL_SERIALIZER);
        r.accept(RecipeBench.id("anvil_repair"), ANVIL_REPAIR_SERIALIZER);
    }

    public static void registerMenu(BiConsumer<ResourceLocation, MenuType<?>> r, MenuType<RecipeBenchMenu> type) {
        MENU = type;
        r.accept(RecipeBench.id("recipe_bench"), type);
    }

    private static <T extends Recipe<?>> RecipeType<T> recipeType(String name) {
        String full = RecipeBench.MOD_ID + ":" + name;
        return new RecipeType<>() {
            @Override
            public String toString() {
                return full;
            }
        };
    }
}
