package dev.recipebench.recipe;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.recipebench.ModContent;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * Ricetta all'incudine: oggetto A (sinistra) + oggetto B (destra) = risultato C, al costo di alcuni livelli.
 */
public record AnvilRecipe(Ingredient left, int leftCount, Ingredient right, int rightCount, ItemStack result, int xpCost)
        implements Recipe<AnvilInput> {

    public static final MapCodec<AnvilRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("left").forGetter(AnvilRecipe::left),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("left_count", 1).forGetter(AnvilRecipe::leftCount),
            Ingredient.CODEC_NONEMPTY.fieldOf("right").forGetter(AnvilRecipe::right),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("right_count", 1).forGetter(AnvilRecipe::rightCount),
            ItemStack.STRICT_CODEC.fieldOf("result").forGetter(AnvilRecipe::result),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("xp_cost", 1).forGetter(AnvilRecipe::xpCost)
    ).apply(i, AnvilRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, AnvilRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, AnvilRecipe::left,
            ByteBufCodecs.VAR_INT, AnvilRecipe::leftCount,
            Ingredient.CONTENTS_STREAM_CODEC, AnvilRecipe::right,
            ByteBufCodecs.VAR_INT, AnvilRecipe::rightCount,
            ItemStack.STREAM_CODEC, AnvilRecipe::result,
            ByteBufCodecs.VAR_INT, AnvilRecipe::xpCost,
            AnvilRecipe::new);

    @Override
    public boolean matches(AnvilInput input, Level level) {
        return left.test(input.left()) && input.left().getCount() >= leftCount
                && right.test(input.right()) && input.right().getCount() >= rightCount;
    }

    @Override
    public ItemStack assemble(AnvilInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return NonNullList.of(Ingredient.EMPTY, left, right);
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModContent.ANVIL_SERIALIZER;
    }

    @Override
    public RecipeType<?> getType() {
        return ModContent.ANVIL_TYPE;
    }
}
