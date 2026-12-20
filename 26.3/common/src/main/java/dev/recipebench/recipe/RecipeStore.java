package dev.recipebench.recipe;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.recipebench.RecipeBench;
import dev.recipebench.menu.RecipeBenchMenu;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Legge e scrive le ricette nel datapack del mondo: world/datapacks/recipebench/data/recipebench/recipe/...
 * I file sono ricette Minecraft standard, generate con i codec del gioco (quindi sempre nel formato giusto per la versione).
 */
public final class RecipeStore {

    public enum Kind {
        CRAFTING("crafting"), COOKING("cooking"), ANVIL_REPAIR("anvil_repair"), ANVIL("anvil");
        final String folder;

        Kind(String folder) {
            this.folder = folder;
        }
    }

    /** Errore da mostrare al giocatore. */
    public static final class BenchException extends Exception {
        public final Component message;

        public BenchException(String key, Object... args) {
            super(key);
            this.message = Component.translatable(key, args);
        }
    }

    private RecipeStore() {
    }

    // ---------------------------------------------------------------- elenco

    public static List<String> list(MinecraftServer server, Kind kind) {
        Path dir = RecipeFiles.kindDir(server, kind);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            if (kind == Kind.COOKING) {
                return files.filter(Files::isDirectory).map(p -> p.getFileName().toString()).sorted().toList();
            }
            return files.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5))
                    .sorted().toList();
        } catch (IOException e) {
            RecipeBench.LOG.error("Impossibile leggere {}", dir, e);
            return List.of();
        }
    }

    // ---------------------------------------------------------------- salvataggio

    /**
     * Salva lo stato del banco come ricetta.
     *
     * @param existing  nome della ricetta da sovrascrivere, o null per crearne una nuova
     * @param requested nome scelto dal giocatore (gia' ripulito con {@link RecipeNames#sanitize}), o null per generarlo
     * @return il nome della ricetta salvata
     */
    public static String save(MinecraftServer server, RecipeBenchMenu menu, Kind kind, String existing, String requested)
            throws BenchException, IOException {
        RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        HolderGetter<Item> items = server.registryAccess().lookupOrThrow(Registries.ITEM);
        Path dir = RecipeFiles.kindDir(server, kind);
        if (requested != null && !requested.equals(existing) && RecipeFiles.exists(dir, kind, requested)) {
            throw new BenchException("message.recipebench.name_taken", RecipeNames.displayName(requested));
        }
        // se il giocatore ha scelto un nome si usa quello; altrimenti si tiene il nome attuale o se ne genera uno
        String chosen = requested != null ? requested : existing;
        String name = switch (kind) {
            case CRAFTING -> saveCrafting(menu, dir, chosen, ops, items);
            case COOKING -> saveCooking(menu, dir, chosen, ops, items);
            case ANVIL_REPAIR -> saveAnvilRepair(menu, dir, chosen, ops, items);
            case ANVIL -> saveAnvil(menu, dir, chosen, ops, items);
        };
        // ricetta rinominata: si toglie il file col vecchio nome
        if (existing != null && !existing.equals(name)) {
            if (kind == Kind.COOKING) {
                RecipeFiles.deleteTree(dir.resolve(existing));
            } else {
                Files.deleteIfExists(dir.resolve(existing + ".json"));
            }
        }
        RecipeFiles.ensurePackMeta(server);
        RecipeFiles.reload(server);
        return name;
    }

    private static String saveCrafting(RecipeBenchMenu menu, Path dir, String chosen, RegistryOps<JsonElement> ops, HolderGetter<Item> items)
            throws BenchException, IOException {
        List<ItemStack> grid = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            grid.add(menu.craft.getItem(i));
        }
        ItemStack result = menu.craft.getItem(9);
        if (grid.stream().allMatch(ItemStack::isEmpty)) {
            throw new BenchException("message.recipebench.need_ingredient");
        }
        if (result.isEmpty()) {
            throw new BenchException("message.recipebench.need_result");
        }
        Recipe<?> recipe = menu.shaped() ? RecipeBuilder.shaped(grid, result, items) : RecipeBuilder.shapeless(grid, result, items);
        String name = chosen != null ? chosen : RecipeNames.uniqueName(dir, RecipeNames.baseName(result), false);
        RecipeFiles.write(dir.resolve(name + ".json"), recipe, ops);
        return name;
    }

    private static String saveCooking(RecipeBenchMenu menu, Path dir, String chosen, RegistryOps<JsonElement> ops, HolderGetter<Item> items)
            throws BenchException, IOException {
        ItemStack in = menu.cook.getItem(0);
        ItemStack out = menu.cook.getItem(1);
        int mask = menu.data(RecipeBenchMenu.D_COOK);
        if (in.isEmpty()) {
            throw new BenchException("message.recipebench.need_input");
        }
        if (out.isEmpty()) {
            throw new BenchException("message.recipebench.need_result");
        }
        if (mask == 0) {
            throw new BenchException("message.recipebench.need_furnace");
        }
        String name = chosen != null ? chosen : RecipeNames.uniqueName(dir, RecipeNames.baseName(out), true);
        Path group = dir.resolve(name);
        RecipeFiles.deleteTree(group);
        Ingredient ing = RecipeBuilder.ingredient(in, items);
        ItemStackTemplate result = ItemStackTemplate.fromNonEmptyStack(out);
        float xp = menu.data(RecipeBenchMenu.D_XP) / 10f;
        int seconds = menu.data(RecipeBenchMenu.D_TIME);
        if ((mask & RecipeBenchMenu.COOK_SMELT) != 0) {
            RecipeFiles.write(group.resolve("smelting.json"), new SmeltingRecipe(RecipeBuilder.COMMON,
                    new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.MISC, ""), ing, result, xp, seconds * 20), ops);
        }
        if ((mask & RecipeBenchMenu.COOK_BLAST) != 0) {
            RecipeFiles.write(group.resolve("blasting.json"), new BlastingRecipe(RecipeBuilder.COMMON,
                    new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.BLOCKS, ""), ing, result, xp, seconds * 10), ops);
        }
        if ((mask & RecipeBenchMenu.COOK_SMOKE) != 0) {
            RecipeFiles.write(group.resolve("smoking.json"), new SmokingRecipe(RecipeBuilder.COMMON,
                    new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.FOOD, ""), ing, result, xp, seconds * 10), ops);
        }
        return name;
    }

    private static String saveAnvilRepair(RecipeBenchMenu menu, Path dir, String chosen, RegistryOps<JsonElement> ops, HolderGetter<Item> items)
            throws BenchException, IOException {
        ItemStack item = menu.anvil.getItem(0);
        ItemStack material = menu.anvil.getItem(1);
        if (item.isEmpty()) {
            throw new BenchException("message.recipebench.need_repair_item");
        }
        if (material.isEmpty()) {
            throw new BenchException("message.recipebench.need_material");
        }
        if (!item.isDamageableItem()) {
            throw new BenchException("message.recipebench.not_damageable");
        }
        AnvilRepairRecipe recipe = new AnvilRepairRecipe(item.getItem(), RecipeBuilder.ingredient(material, items),
                menu.data(RecipeBenchMenu.D_PCT), menu.data(RecipeBenchMenu.D_COST));
        String name = chosen != null ? chosen : RecipeNames.uniqueName(dir, RecipeNames.baseName(item) + "_" + RecipeNames.baseName(material), false);
        RecipeFiles.write(dir.resolve(name + ".json"), recipe, ops);
        return name;
    }

    private static String saveAnvil(RecipeBenchMenu menu, Path dir, String chosen, RegistryOps<JsonElement> ops, HolderGetter<Item> items)
            throws BenchException, IOException {
        ItemStack a = menu.anvil.getItem(0);
        ItemStack b = menu.anvil.getItem(1);
        ItemStack c = menu.anvil.getItem(2);
        if (a.isEmpty() || b.isEmpty()) {
            throw new BenchException("message.recipebench.need_ab");
        }
        if (c.isEmpty()) {
            throw new BenchException("message.recipebench.need_result");
        }
        AnvilRecipe recipe = new AnvilRecipe(RecipeBuilder.ingredient(a, items), a.getCount(), RecipeBuilder.ingredient(b, items), b.getCount(),
                ItemStackTemplate.fromNonEmptyStack(c), menu.data(RecipeBenchMenu.D_COST));
        String name = chosen != null ? chosen : RecipeNames.uniqueName(dir, RecipeNames.baseName(c), false);
        RecipeFiles.write(dir.resolve(name + ".json"), recipe, ops);
        return name;
    }

    public static void delete(MinecraftServer server, Kind kind, String name) throws IOException {
        Path dir = RecipeFiles.kindDir(server, kind);
        if (kind == Kind.COOKING) {
            RecipeFiles.deleteTree(dir.resolve(name));
        } else {
            Files.deleteIfExists(dir.resolve(name + ".json"));
        }
        RecipeFiles.reload(server);
    }

    // ---------------------------------------------------------------- icone

    /** L'oggetto che la ricetta produce (o ripara), da mostrare come icona nella lista. */
    public static ItemStack icon(MinecraftServer server, Kind kind, String name) {
        try {
            RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            Path dir = RecipeFiles.kindDir(server, kind);
            RecipeFiles.Loaded loaded = null;
            if (kind == Kind.COOKING) {
                for (String file : new String[]{"smelting.json", "blasting.json", "smoking.json"}) {
                    Path p = dir.resolve(name).resolve(file);
                    if (Files.exists(p)) {
                        loaded = RecipeFiles.read(p, ops);
                        break;
                    }
                }
            } else {
                loaded = RecipeFiles.read(dir.resolve(name + ".json"), ops);
            }
            if (loaded == null) {
                return ItemStack.EMPTY;
            }
            if (loaded.recipe() instanceof AnvilRepairRecipe r) {
                return new ItemStack(r.item());
            }
            ItemStack result = RecipeLoader.resultOf(loaded.json(), ops);
            return result.isEmpty() ? ItemStack.EMPTY : result.copyWithCount(1);
        } catch (Exception e) {
            return ItemStack.EMPTY;
        }
    }
}
