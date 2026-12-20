package dev.recipebench.recipe;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.recipebench.menu.GhostTags;
import dev.recipebench.menu.RecipeBenchMenu;
import dev.recipebench.recipe.RecipeStore.Kind;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** Riapre nel banco una ricetta salvata, per modificarla. */
public final class RecipeLoader {
    private RecipeLoader() {
    }

    public static void load(MinecraftServer server, RecipeBenchMenu menu, Kind kind, String name) throws IOException {
        RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        ContextMap ctx = SlotDisplayContext.fromLevel(server.overworld());
        Path dir = RecipeFiles.kindDir(server, kind);
        switch (kind) {
            case CRAFTING -> loadCrafting(menu, dir, name, ops, ctx);
            case COOKING -> loadCooking(menu, dir, name, ops, ctx);
            case ANVIL_REPAIR -> loadAnvilRepair(menu, dir, name, ops, ctx);
            case ANVIL -> loadAnvil(menu, dir, name, ops, ctx);
        }
    }

    private static void loadCrafting(RecipeBenchMenu menu, Path dir, String name, RegistryOps<JsonElement> ops, ContextMap ctx) throws IOException {
        menu.craft.clearContent();
        RecipeFiles.Loaded loaded = RecipeFiles.read(dir.resolve(name + ".json"), ops);
        Recipe<?> r = loaded.recipe();
        if (r instanceof ShapedRecipe sr) {
            menu.setData(RecipeBenchMenu.D_SHAPED, 1);
            List<Optional<Ingredient>> ings = sr.getIngredients();
            for (int y = 0; y < sr.getHeight(); y++) {
                for (int x = 0; x < sr.getWidth(); x++) {
                    Optional<Ingredient> ing = ings.get(y * sr.getWidth() + x);
                    menu.craft.setItem(y * 3 + x, ing.map(i -> display(i, ctx)).orElse(ItemStack.EMPTY));
                }
            }
        } else if (r instanceof ShapelessRecipe) {
            menu.setData(RecipeBenchMenu.D_SHAPED, 0);
            // la ricetta senza forma non espone i suoi ingredienti: si leggono dal file
            List<Ingredient> ings = loaded.json().isJsonObject() && loaded.json().getAsJsonObject().has("ingredients")
                    ? Ingredient.CODEC.listOf().parse(ops, loaded.json().getAsJsonObject().get("ingredients"))
                    .result().orElse(List.of())
                    : List.of();
            for (int i = 0; i < ings.size() && i < 9; i++) {
                menu.craft.setItem(i, display(ings.get(i), ctx));
            }
        }
        menu.craft.setItem(9, resultOf(loaded.json(), ops));
    }

    private static void loadCooking(RecipeBenchMenu menu, Path dir, String name, RegistryOps<JsonElement> ops, ContextMap ctx) throws IOException {
        menu.cook.clearContent();
        Path group = dir.resolve(name);
        int mask = 0;
        AbstractCookingRecipe first = null;
        JsonElement firstJson = null;
        boolean firstIsSmelting = false;
        String[] files = {"smelting.json", "blasting.json", "smoking.json"};
        int[] bits = {RecipeBenchMenu.COOK_SMELT, RecipeBenchMenu.COOK_BLAST, RecipeBenchMenu.COOK_SMOKE};
        for (int i = 0; i < files.length; i++) {
            Path p = group.resolve(files[i]);
            RecipeFiles.Loaded loaded = Files.exists(p) ? RecipeFiles.read(p, ops) : null;
            if (loaded != null && loaded.recipe() instanceof AbstractCookingRecipe cr) {
                mask |= bits[i];
                if (first == null) {
                    first = cr;
                    firstJson = loaded.json();
                    firstIsSmelting = i == 0;
                }
            }
        }
        if (first != null) {
            menu.cook.setItem(0, display(first.input(), ctx));
            menu.cook.setItem(1, resultOf(firstJson, ops));
            menu.setData(RecipeBenchMenu.D_XP, Math.round(first.experience() * 10));
            menu.setData(RecipeBenchMenu.D_TIME, Math.max(1, first.cookingTime() / (firstIsSmelting ? 20 : 10)));
        }
        menu.setData(RecipeBenchMenu.D_COOK, mask);
    }

    private static void loadAnvilRepair(RecipeBenchMenu menu, Path dir, String name, RegistryOps<JsonElement> ops, ContextMap ctx) throws IOException {
        menu.anvil.clearContent();
        if (RecipeFiles.read(dir.resolve(name + ".json"), ops).recipe() instanceof AnvilRepairRecipe r) {
            menu.anvil.setItem(0, new ItemStack(r.item()));
            menu.anvil.setItem(1, display(r.material(), ctx));
            menu.setData(RecipeBenchMenu.D_PCT, r.repairPercent());
            menu.setData(RecipeBenchMenu.D_COST, r.xpCost());
        }
    }

    private static void loadAnvil(RecipeBenchMenu menu, Path dir, String name, RegistryOps<JsonElement> ops, ContextMap ctx) throws IOException {
        menu.anvil.clearContent();
        if (RecipeFiles.read(dir.resolve(name + ".json"), ops).recipe() instanceof AnvilRecipe r) {
            menu.anvil.setItem(0, display(r.left(), ctx).copyWithCount(r.leftCount()));
            menu.anvil.setItem(1, display(r.right(), ctx).copyWithCount(r.rightCount()));
            menu.anvil.setItem(2, r.result().create());
            menu.setData(RecipeBenchMenu.D_COST, r.xpCost());
        }
    }

    /** Oggetto da mostrare nel banco per un ingrediente salvato (se era un gruppo, lo ricorda). */
    private static ItemStack display(Ingredient ingredient, ContextMap ctx) {
        SlotDisplay slotDisplay = ingredient.display();
        ItemStack stack = slotDisplay.resolveForFirstStack(ctx);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        stack = stack.copyWithCount(1);
        if (slotDisplay instanceof SlotDisplay.TagSlotDisplay tagDisplay) {
            Identifier tagId = tagDisplay.tag().unwrapKey().map(TagKey::location).orElse(null);
            if (tagId != null) {
                return GhostTags.withTag(stack, tagId);
            }
        }
        return stack;
    }

    /** Il risultato scritto nel file della ricetta (campo "result"). */
    static ItemStack resultOf(JsonElement json, RegistryOps<JsonElement> ops) {
        if (json == null || !json.isJsonObject() || !json.getAsJsonObject().has("result")) {
            return ItemStack.EMPTY;
        }
        return ItemStackTemplate.CODEC.parse(ops, json.getAsJsonObject().get("result")).result()
                .map(ItemStackTemplate::create).orElse(ItemStack.EMPTY);
    }
}
