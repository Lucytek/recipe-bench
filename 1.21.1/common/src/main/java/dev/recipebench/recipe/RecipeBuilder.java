package dev.recipebench.recipe;

import dev.recipebench.menu.GhostTags;
import dev.recipebench.platform.Platform;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Costruisce le ricette a partire dagli oggetti messi nel banco. */
final class RecipeBuilder {
    /** Dati di un oggetto da non considerare negli ingredienti: un'arma rovinata deve valere come una nuova. */
    private static final Set<DataComponentType<?>> IGNORED = Set.of(DataComponents.DAMAGE, DataComponents.REPAIR_COST);

    private RecipeBuilder() {
    }

    static ShapedRecipe shaped(List<ItemStack> grid, ItemStack result) {
        List<ItemStack> keys = new ArrayList<>();
        char[] cells = new char[9];
        for (int i = 0; i < 9; i++) {
            ItemStack st = grid.get(i);
            if (st.isEmpty()) {
                cells[i] = ' ';
                continue;
            }
            int found = -1;
            for (int k = 0; k < keys.size(); k++) {
                if (ItemStack.isSameItemSameComponents(keys.get(k), st)) {
                    found = k;
                    break;
                }
            }
            if (found < 0) {
                keys.add(st);
                found = keys.size() - 1;
            }
            cells[i] = (char) ('A' + found);
        }
        int minR = 3, maxR = -1, minC = 3, maxC = -1;
        for (int i = 0; i < 9; i++) {
            if (cells[i] != ' ') {
                minR = Math.min(minR, i / 3);
                maxR = Math.max(maxR, i / 3);
                minC = Math.min(minC, i % 3);
                maxC = Math.max(maxC, i % 3);
            }
        }
        List<String> pattern = new ArrayList<>();
        for (int r = minR; r <= maxR; r++) {
            StringBuilder row = new StringBuilder();
            for (int c = minC; c <= maxC; c++) {
                row.append(cells[r * 3 + c]);
            }
            pattern.add(row.toString());
        }
        Map<Character, Ingredient> key = new LinkedHashMap<>();
        for (int k = 0; k < keys.size(); k++) {
            key.put((char) ('A' + k), ingredient(keys.get(k)));
        }
        return new ShapedRecipe("", CraftingBookCategory.MISC, ShapedRecipePattern.of(key, pattern), result.copy(), true);
    }

    static ShapelessRecipe shapeless(List<ItemStack> grid, ItemStack result) {
        NonNullList<Ingredient> list = NonNullList.create();
        for (ItemStack st : grid) {
            if (!st.isEmpty()) {
                list.add(ingredient(st));
            }
        }
        return new ShapelessRecipe("", CraftingBookCategory.MISC, result.copy(), list);
    }

    /** Ingrediente dall'oggetto messo nel banco; se ha dati speciali (es. tipo di pozione) li richiede. */
    static Ingredient ingredient(ItemStack stack) {
        ResourceLocation tag = GhostTags.getTag(stack);
        if (tag != null) {
            return Ingredient.of(TagKey.create(Registries.ITEM, tag));
        }
        DataComponentPatch.Builder builder = DataComponentPatch.builder();
        boolean any = false;
        for (Map.Entry<DataComponentType<?>, Optional<?>> e : stack.getComponentsPatch().entrySet()) {
            if (IGNORED.contains(e.getKey()) || e.getValue().isEmpty()) {
                continue;
            }
            put(builder, e.getKey(), e.getValue().get());
            any = true;
        }
        return any ? Platform.INSTANCE.componentsIngredient(stack.getItem(), builder.build()) : Ingredient.of(stack.getItem());
    }

    @SuppressWarnings("unchecked")
    private static <T> void put(DataComponentPatch.Builder builder, DataComponentType<T> type, Object value) {
        builder.set(type, (T) value);
    }
}
