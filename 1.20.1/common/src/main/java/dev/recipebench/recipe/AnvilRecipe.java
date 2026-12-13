package dev.recipebench.recipe;

import com.google.gson.JsonObject;
import dev.recipebench.ModContent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * Ricetta all'incudine: oggetto A (sinistra) + oggetto B (destra) = risultato C, al costo di alcuni livelli.
 */
public record AnvilRecipe(ResourceLocation id, Ingredient left, int leftCount, Ingredient right, int rightCount,
                          ItemStack result, int xpCost) implements Recipe<Container> {

    @Override
    public boolean matches(Container input, Level level) {
        ItemStack l = input.getItem(0), r = input.getItem(1);
        return left.test(l) && l.getCount() >= leftCount && right.test(r) && r.getCount() >= rightCount;
    }

    @Override
    public ItemStack assemble(Container input, RegistryAccess registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess registries) {
        return result;
    }

    @Override
    public ResourceLocation getId() {
        return id;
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

    private static int positive(JsonObject json, String key) {
        int v = GsonHelper.getAsInt(json, key, 1);
        if (v < 1) {
            throw new com.google.gson.JsonSyntaxException("'" + key + "' must be positive");
        }
        return v;
    }

    public static final class Serializer implements RecipeSerializer<AnvilRecipe> {
        @Override
        public AnvilRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new AnvilRecipe(id,
                    Ingredient.fromJson(json.get("left"), false), positive(json, "left_count"),
                    Ingredient.fromJson(json.get("right"), false), positive(json, "right_count"),
                    JsonUtil.stackFromJson(json.get("result")), positive(json, "xp_cost"));
        }

        @Override
        public AnvilRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            Ingredient left = Ingredient.fromNetwork(buf);
            int leftCount = buf.readVarInt();
            Ingredient right = Ingredient.fromNetwork(buf);
            int rightCount = buf.readVarInt();
            ItemStack result = buf.readItem();
            int xp = buf.readVarInt();
            return new AnvilRecipe(id, left, leftCount, right, rightCount, result, xp);
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, AnvilRecipe r) {
            r.left.toNetwork(buf);
            buf.writeVarInt(r.leftCount);
            r.right.toNetwork(buf);
            buf.writeVarInt(r.rightCount);
            buf.writeItem(r.result);
            buf.writeVarInt(r.xpCost);
        }
    }
}
