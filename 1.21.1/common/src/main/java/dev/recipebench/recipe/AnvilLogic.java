package dev.recipebench.recipe;

import dev.recipebench.ModContent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Decide cosa produce l'incudine quando contiene oggetti coperti dalle ricette o dalle riparazioni della mod.
 */
public final class AnvilLogic {
    private AnvilLogic() {
    }

    /**
     * @param custom true per una ricetta A + B = C (consumo gestito dalla mod), false per una riparazione (consumo vanilla)
     */
    public record Match(ItemStack output, int cost, int leftUsed, int rightUsed, boolean custom) {
    }

    @Nullable
    public static Match find(Level level, ItemStack left, ItemStack right) {
        if (left.isEmpty() || right.isEmpty() || ModContent.ANVIL_TYPE == null) {
            return null;
        }
        RecipeManager recipes = level.getRecipeManager();
        AnvilInput input = new AnvilInput(left, right);

        for (RecipeHolder<AnvilRecipe> holder : recipes.getAllRecipesFor(ModContent.ANVIL_TYPE)) {
            AnvilRecipe r = holder.value();
            if (r.matches(input, level)) {
                return new Match(r.result().copy(), Math.max(1, r.xpCost()), r.leftCount(), r.rightCount(), true);
            }
        }

        if (left.isDamageableItem() && left.isDamaged()) {
            for (RecipeHolder<AnvilRepairRecipe> holder : recipes.getAllRecipesFor(ModContent.ANVIL_REPAIR_TYPE)) {
                AnvilRepairRecipe r = holder.value();
                if (r.matches(input, level)) {
                    int perPiece = Math.max(1, left.getMaxDamage() * r.repairPercent() / 100);
                    int damage = left.getDamageValue();
                    int pieces = Math.min(right.getCount(), (damage + perPiece - 1) / perPiece);
                    ItemStack out = left.copy();
                    out.setDamageValue(Math.max(0, damage - perPiece * pieces));
                    return new Match(out, Math.max(1, r.xpCost() * pieces), 1, pieces, false);
                }
            }
        }
        return null;
    }
}
