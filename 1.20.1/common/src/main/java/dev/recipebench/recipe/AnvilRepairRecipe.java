package dev.recipebench.recipe;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import dev.recipebench.ModContent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * Regola di riparazione all'incudine: il materiale ripara l'oggetto di una percentuale per ogni pezzo usato.
 */
public record AnvilRepairRecipe(ResourceLocation id, Item item, Ingredient material, int repairPercent, int xpCost)
        implements Recipe<Container> {

    @Override
    public boolean matches(Container input, Level level) {
        return input.getItem(0).is(item) && material.test(input.getItem(1));
    }

    @Override
    public ItemStack assemble(Container input, RegistryAccess registries) {
        return input.getItem(0).copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess registries) {
        return new ItemStack(item);
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return NonNullList.of(Ingredient.EMPTY, Ingredient.of(item), material);
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModContent.ANVIL_REPAIR_SERIALIZER;
    }

    @Override
    public RecipeType<?> getType() {
        return ModContent.ANVIL_REPAIR_TYPE;
    }

    public static final class Serializer implements RecipeSerializer<AnvilRepairRecipe> {
        @Override
        public AnvilRepairRecipe fromJson(ResourceLocation id, JsonObject json) {
            int pct = GsonHelper.getAsInt(json, "repair_percent", 25);
            if (pct < 1 || pct > 100) {
                throw new JsonSyntaxException("'repair_percent' must be between 1 and 100");
            }
            int xp = GsonHelper.getAsInt(json, "xp_cost", 1);
            if (xp < 1) {
                throw new JsonSyntaxException("'xp_cost' must be positive");
            }
            return new AnvilRepairRecipe(id, JsonUtil.item(GsonHelper.getAsString(json, "item")),
                    Ingredient.fromJson(json.get("material"), false), pct, xp);
        }

        @Override
        public AnvilRepairRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            Item item = buf.readById(BuiltInRegistries.ITEM);
            Ingredient material = Ingredient.fromNetwork(buf);
            return new AnvilRepairRecipe(id, item, material, buf.readVarInt(), buf.readVarInt());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, AnvilRepairRecipe r) {
            buf.writeId(BuiltInRegistries.ITEM, r.item);
            r.material.toNetwork(buf);
            buf.writeVarInt(r.repairPercent);
            buf.writeVarInt(r.xpCost);
        }
    }
}
