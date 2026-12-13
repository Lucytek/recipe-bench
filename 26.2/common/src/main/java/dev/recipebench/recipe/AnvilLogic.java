package dev.recipebench.recipe;

import dev.recipebench.ModContent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Decide cosa produce l'incudine quando contiene oggetti coperti dalle ricette o dalle riparazioni della mod.
 * Le ricette esistono solo sul server (dalla 1.21.2 il client non le riceve piu'): sul client restituisce sempre null
 * e il risultato corretto arriva dal server.
 */
public final class AnvilLogic {
    private AnvilLogic() {
    }

    /**
     * @param custom true per una ricetta A + B = C (consumo gestito dalla mod), false per una riparazione (consumo vanilla)
     */
    public record Match(ItemStack output, int cost, int leftUsed, int rightUsed, boolean custom) {
    }

    public static @Nullable Match find(Level level, ItemStack left, ItemStack right) {
        if (left.isEmpty() || right.isEmpty() || ModContent.ANVIL_TYPE == null || !(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        RecipeManager recipes = serverLevel.recipeAccess();
        AnvilInput input = new AnvilInput(left, right);

        for (RecipeHolder<?> holder : recipes.getRecipes()) {
            if (holder.value() instanceof AnvilRecipe r && r.matches(input, level)) {
                return new Match(r.result().create(), Math.max(1, r.xpCost()), r.leftCount(), r.rightCount(), true);
            }
        }

        if (left.isDamageableItem() && left.isDamaged()) {
            for (RecipeHolder<?> holder : recipes.getRecipes()) {
                if (holder.value() instanceof AnvilRepairRecipe r && r.matches(input, level)) {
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
