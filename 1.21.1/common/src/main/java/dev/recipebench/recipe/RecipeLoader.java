package dev.recipebench.recipe;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.recipebench.menu.GhostTags;
import dev.recipebench.menu.RecipeBenchMenu;
import dev.recipebench.recipe.RecipeStore.Kind;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Riapre nel banco una ricetta salvata, per modificarla. */
public final class RecipeLoader {
    private RecipeLoader() {
    }

    public static void load(MinecraftServer server, RecipeBenchMenu menu, Kind kind, String name) throws IOException {
        RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        HolderLookup.Provider regs = server.registryAccess();
        Path dir = RecipeFiles.kindDir(server, kind);
        switch (kind) {
            case CRAFTING -> loadCrafting(menu, dir, name, ops, regs);
            case COOKING -> loadCooking(menu, dir, name, ops, regs);
            case ANVIL_REPAIR -> loadAnvilRepair(menu, dir, name, ops);
            case ANVIL -> loadAnvil(menu, dir, name, ops);
        }
    }

    private static void loadCrafting(RecipeBenchMenu menu, Path dir, String name, RegistryOps<JsonElement> ops, HolderLookup.Provider regs) throws IOException {
        menu.craft.clearContent();
        Recipe<?> r = RecipeFiles.read(dir.resolve(name + ".json"), ops);
        if (r instanceof ShapedRecipe sr) {
            menu.setData(RecipeBenchMenu.D_SHAPED, 1);
            NonNullList<Ingredient> ings = sr.getIngredients();
            for (int y = 0; y < sr.getHeight(); y++) {
                for (int x = 0; x < sr.getWidth(); x++) {
                    menu.craft.setItem(y * 3 + x, display(ings.get(y * sr.getWidth() + x), ops));
                }
            }
        } else if (r instanceof ShapelessRecipe sl) {
            menu.setData(RecipeBenchMenu.D_SHAPED, 0);
            NonNullList<Ingredient> ings = sl.getIngredients();
            for (int i = 0; i < ings.size() && i < 9; i++) {
                menu.craft.setItem(i, display(ings.get(i), ops));
            }
        }
        menu.craft.setItem(9, r.getResultItem(regs).copy());
    }

    private static void loadCooking(RecipeBenchMenu menu, Path dir, String name, RegistryOps<JsonElement> ops, HolderLookup.Provider regs) throws IOException {
        menu.cook.clearContent();
        Path group = dir.resolve(name);
        int mask = 0;
        AbstractCookingRecipe first = null;
        boolean firstIsSmelting = false;
        String[] files = {"smelting.json", "blasting.json", "smoking.json"};
        int[] bits = {RecipeBenchMenu.COOK_SMELT, RecipeBenchMenu.COOK_BLAST, RecipeBenchMenu.COOK_SMOKE};
        for (int i = 0; i < files.length; i++) {
            Path p = group.resolve(files[i]);
            if (Files.exists(p) && RecipeFiles.read(p, ops) instanceof AbstractCookingRecipe cr) {
                mask |= bits[i];
                if (first == null) {
                    first = cr;
                    firstIsSmelting = i == 0;
                }
            }
        }
        if (first != null) {
            menu.cook.setItem(0, display(first.getIngredients().get(0), ops));
            menu.cook.setItem(1, first.getResultItem(regs).copy());
            menu.setData(RecipeBenchMenu.D_XP, Math.round(first.getExperience() * 10));
            menu.setData(RecipeBenchMenu.D_TIME, Math.max(1, first.getCookingTime() / (firstIsSmelting ? 20 : 10)));
        }
        menu.setData(RecipeBenchMenu.D_COOK, mask);
    }

    private static void loadAnvilRepair(RecipeBenchMenu menu, Path dir, String name, RegistryOps<JsonElement> ops) throws IOException {
        menu.anvil.clearContent();
        if (RecipeFiles.read(dir.resolve(name + ".json"), ops) instanceof AnvilRepairRecipe r) {
            menu.anvil.setItem(0, new ItemStack(r.item()));
            menu.anvil.setItem(1, display(r.material(), ops));
            menu.setData(RecipeBenchMenu.D_PCT, r.repairPercent());
            menu.setData(RecipeBenchMenu.D_COST, r.xpCost());
        }
    }

    private static void loadAnvil(RecipeBenchMenu menu, Path dir, String name, RegistryOps<JsonElement> ops) throws IOException {
        menu.anvil.clearContent();
        if (RecipeFiles.read(dir.resolve(name + ".json"), ops) instanceof AnvilRecipe r) {
            menu.anvil.setItem(0, display(r.left(), ops).copyWithCount(r.leftCount()));
            menu.anvil.setItem(1, display(r.right(), ops).copyWithCount(r.rightCount()));
            menu.anvil.setItem(2, r.result().copy());
            menu.setData(RecipeBenchMenu.D_COST, r.xpCost());
        }
    }

    /** Oggetto da mostrare nel banco per un ingrediente salvato (se era un gruppo, lo ricorda). */
    private static ItemStack display(Ingredient ingredient, RegistryOps<JsonElement> ops) {
        ItemStack[] items = ingredient.getItems();
        if (items.length == 0) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = items[0].copyWithCount(1);
        JsonElement json = Ingredient.CODEC.encodeStart(ops, ingredient).result().orElse(null);
        if (json != null && json.isJsonObject() && json.getAsJsonObject().has("tag")) {
            ResourceLocation tag = ResourceLocation.tryParse(json.getAsJsonObject().get("tag").getAsString());
            if (tag != null) {
                return GhostTags.withTag(stack, tag);
            }
        }
        return stack;
    }
}
