package dev.recipebench.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.recipebench.ModContent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * Regola di riparazione all'incudine: il materiale ripara l'oggetto di una percentuale per ogni pezzo usato.
 */
public record AnvilRepairRecipe(Item item, Ingredient material, int repairPercent, int xpCost) implements Recipe<AnvilInput> {

    public static final MapCodec<AnvilRepairRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(AnvilRepairRecipe::item),
            Ingredient.CODEC.fieldOf("material").forGetter(AnvilRepairRecipe::material),
            Codec.intRange(1, 100).optionalFieldOf("repair_percent", 25).forGetter(AnvilRepairRecipe::repairPercent),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("xp_cost", 1).forGetter(AnvilRepairRecipe::xpCost)
    ).apply(i, AnvilRepairRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, AnvilRepairRecipe> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.registry(Registries.ITEM), AnvilRepairRecipe::item,
            Ingredient.CONTENTS_STREAM_CODEC, AnvilRepairRecipe::material,
            ByteBufCodecs.VAR_INT, AnvilRepairRecipe::repairPercent,
            ByteBufCodecs.VAR_INT, AnvilRepairRecipe::xpCost,
            AnvilRepairRecipe::new);

    @Override
    public boolean matches(AnvilInput input, Level level) {
        return input.left().is(item) && material.test(input.right());
    }

    @Override
    public ItemStack assemble(AnvilInput input) {
        return input.left().copy();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return RecipeBookCategories.CRAFTING_MISC;
    }

    @Override
    public RecipeSerializer<AnvilRepairRecipe> getSerializer() {
        return ModContent.ANVIL_REPAIR_SERIALIZER;
    }

    @Override
    public RecipeType<AnvilRepairRecipe> getType() {
        return ModContent.ANVIL_REPAIR_TYPE;
    }
}
