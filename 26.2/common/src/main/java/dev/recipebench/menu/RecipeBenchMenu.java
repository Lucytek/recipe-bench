package dev.recipebench.menu;

import dev.recipebench.ModContent;
import dev.recipebench.RecipeBench;
import dev.recipebench.network.BenchNet;
import dev.recipebench.platform.Platform;
import dev.recipebench.recipe.RecipeStore;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.component.CustomData;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Menu del banco delle ricette. Gli slot del banco sono "fantasma": cliccandoli con un oggetto in mano ne
 * memorizzano una copia, senza consumare l'oggetto. Tutti i comandi passano dai pulsanti vanilla (clickMenuButton),
 * quindi non servono pacchetti di rete personalizzati.
 */
public class RecipeBenchMenu extends AbstractContainerMenu {
    // modalita'
    public static final int MODE_CRAFT = 0, MODE_COOK = 1, MODE_ANVIL = 2;
    public static final int SUB_REPAIR = 0, SUB_RECIPE = 1;
    public static final int COOK_SMELT = 1, COOK_BLAST = 2, COOK_SMOKE = 4;

    // dati sincronizzati
    public static final int D_MODE = 0, D_SUB = 1, D_SHAPED = 2, D_COOK = 3, D_XP = 4, D_TIME = 5, D_PCT = 6,
            D_COST = 7, D_INDEX = 8, D_TOTAL = 9, DATA_COUNT = 10;

    // indici degli slot
    public static final int S_GRID = 0, S_CRAFT_OUT = 9, S_COOK_IN = 10, S_COOK_OUT = 11,
            S_ANVIL_A = 12, S_ANVIL_B = 13, S_ANVIL_OUT = 14, GHOSTS = 15;

    // pulsanti
    public static final int B_MODE = 0, B_SUB_REPAIR = 3, B_SUB_RECIPE = 4, B_SHAPED = 5, B_COOK_TOGGLE = 6,
            B_XP_DOWN = 10, B_XP_UP = 11, B_TIME_DOWN = 12, B_TIME_UP = 13, B_PCT_DOWN = 14, B_PCT_UP = 15,
            B_COST_DOWN = 16, B_COST_UP = 17, B_OUT_DOWN = 18, B_OUT_UP = 19, B_MAT_DOWN = 20, B_MAT_UP = 21,
            B_PREV = 30, B_NEXT = 31, B_NEW = 32, B_DELETE = 34, B_SAVE = 35;

    // posizioni (usate anche dalla schermata)
    public static final int GRID_X = 30, GRID_Y = 20, CRAFT_OUT_X = 124, CRAFT_OUT_Y = 38;
    public static final int COOK_IN_X = 44, COOK_OUT_X = 116, COOK_Y = 20;
    public static final int ANVIL_A_X = 27, ANVIL_B_X = 77, ANVIL_OUT_X = 135, ANVIL_Y = 37;
    public static final int INV_Y = 150;

    /** Chiave nei dati dell'oggetto fantasma che indica "accetta tutto il gruppo (tag)". */
    public static final String TAG_KEY = "recipebench:tag";

    public final SimpleContainer craft = new SimpleContainer(10);
    public final SimpleContainer cook = new SimpleContainer(2);
    public final SimpleContainer anvil = new SimpleContainer(3);
    private final ContainerData data = new SimpleContainerData(DATA_COUNT);
    private final ContainerLevelAccess access;
    private final Player player;
    private List<String> entries = List.of();
    /** Nome della ricetta salvata aperta ora nel banco (null = ricetta nuova). */
    private String current;

    public RecipeBenchMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public RecipeBenchMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(ModContent.MENU, id);
        this.access = access;
        this.player = inventory.player;

        data.set(D_SHAPED, 1);
        data.set(D_COOK, COOK_SMELT | COOK_BLAST | COOK_SMOKE);
        data.set(D_XP, 1);
        data.set(D_TIME, 10);
        data.set(D_PCT, 25);
        data.set(D_COST, 1);
        data.set(D_INDEX, -1);

        BooleanSupplier isCraft = () -> data.get(D_MODE) == MODE_CRAFT;
        BooleanSupplier isCook = () -> data.get(D_MODE) == MODE_COOK;
        BooleanSupplier isAnvil = () -> data.get(D_MODE) == MODE_ANVIL;
        BooleanSupplier isAnvilRecipe = () -> data.get(D_MODE) == MODE_ANVIL && data.get(D_SUB) == SUB_RECIPE;

        BooleanSupplier yes = () -> true;
        BooleanSupplier no = () -> false;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                addSlot(new GhostSlot(craft, r * 3 + c, GRID_X + c * 18, GRID_Y + r * 18, true, isCraft, yes, "grid", "grid"));
            }
        }
        addSlot(new GhostSlot(craft, 9, CRAFT_OUT_X, CRAFT_OUT_Y, false, isCraft, no, "result", "result"));
        addSlot(new GhostSlot(cook, 0, COOK_IN_X, COOK_Y, true, isCook, yes, "cook_in", "cook_in"));
        addSlot(new GhostSlot(cook, 1, COOK_OUT_X, COOK_Y, false, isCook, no, "cook_out", "cook_out"));
        addSlot(new GhostSlot(anvil, 0, ANVIL_A_X, ANVIL_Y, true, isAnvil, isAnvilRecipe, "repair_item", "anvil_a"));
        addSlot(new GhostSlot(anvil, 1, ANVIL_B_X, ANVIL_Y, false, isAnvil, yes, "repair_material", "anvil_b"));
        addSlot(new GhostSlot(anvil, 2, ANVIL_OUT_X, ANVIL_Y, false, isAnvilRecipe, no, "anvil_c", "anvil_c"));

        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new Slot(inventory, c + r * 9 + 9, 8 + c * 18, INV_Y + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlot(new Slot(inventory, c, 8 + c * 18, INV_Y + 58));
        }

        addDataSlots(data);
        refreshEntries();
        sendList();
        if (!player.level().isClientSide()) {
            access.execute((level, pos) -> {
                benchPos = GlobalPos.of(level.dimension(), pos);
                IN_USE.put(benchPos, player.getUUID());
            });
        }
    }

    // ---------------------------------------------------------------- un giocatore alla volta per banco

    /** Chi sta usando ciascun banco (solo lato server). */
    private static final Map<GlobalPos, UUID> IN_USE = new HashMap<>();
    /** Posizione del banco aperto (solo lato server). */
    private GlobalPos benchPos;

    /** Il giocatore che sta usando il banco in quella posizione, o null se e' libero. */
    @Nullable
    public static ServerPlayer userOf(MinecraftServer server, GlobalPos pos) {
        UUID id = IN_USE.get(pos);
        if (id == null) {
            return null;
        }
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p != null && p.containerMenu instanceof RecipeBenchMenu m && pos.equals(m.benchPos)) {
            return p;
        }
        IN_USE.remove(pos); // il giocatore e' uscito o ha chiuso: il banco e' libero
        return null;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (benchPos != null) {
            IN_USE.remove(benchPos, player.getUUID());
        }
    }

    public static boolean canUse(Player player) {
        return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    public int data(int index) {
        return data.get(index);
    }

    public void setData(int index, int value) {
        data.set(index, value);
    }

    public boolean shaped() {
        return data.get(D_SHAPED) == 1;
    }

    public RecipeStore.Kind kind() {
        return switch (data.get(D_MODE)) {
            case MODE_COOK -> RecipeStore.Kind.COOKING;
            case MODE_ANVIL -> data.get(D_SUB) == SUB_RECIPE ? RecipeStore.Kind.ANVIL : RecipeStore.Kind.ANVIL_REPAIR;
            default -> RecipeStore.Kind.CRAFTING;
        };
    }

    // ---------------------------------------------------------------- slot fantasma

    @Override
    public void clicked(int slotId, int button, ContainerInput type, Player player) {
        if (slotId >= 0 && slotId < GHOSTS && type != ContainerInput.QUICK_CRAFT) {
            GhostSlot slot = (GhostSlot) slots.get(slotId);
            if (!slot.isActive()) {
                return;
            }
            if (type == ContainerInput.PICKUP || type == ContainerInput.QUICK_MOVE) {
                ItemStack carried = getCarried();
                if (type == ContainerInput.PICKUP && button == 1 && carried.isEmpty() && slot.hasItem()) {
                    // tasto destro a mano vuota: scorre i gruppi (tag) dell'oggetto
                    if (slot.tagAllowed()) {
                        slot.set(cycleTag(slot.getItem()));
                    }
                    return;
                }
                slot.set(carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(slot.single ? 1 : carried.getCount()));
            }
            return;
        }
        super.clicked(slotId, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        // Shift+clic su un oggetto dell'inventario: lo copia nel primo slot libero del banco
        if (index >= GHOSTS && index < slots.size()) {
            copyToFirstFree(slots.get(index).getItem());
        }
        return ItemStack.EMPTY;
    }

    /** Copia l'oggetto nella prima casella libera del banco (senza consumarlo). */
    public void copyToFirstFree(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        for (int i = 0; i < GHOSTS; i++) {
            GhostSlot g = (GhostSlot) slots.get(i);
            if (g.isActive() && !g.hasItem()) {
                g.set(stack.copyWithCount(g.single ? 1 : stack.getCount()));
                return;
            }
        }
    }


    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !(slot instanceof GhostSlot) && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public boolean stillValid(Player player) {
        return canUse(player) && stillValid(access, player, ModContent.RECIPE_BENCH);
    }

    // ---------------------------------------------------------------- pulsanti (solo lato server)

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!canUse(player)) {
            return false;
        }
        switch (id) {
            case B_MODE, B_MODE + 1, B_MODE + 2 -> {
                data.set(D_MODE, id - B_MODE);
                current = null;
                refreshEntries();
            }
            case B_SUB_REPAIR, B_SUB_RECIPE -> {
                data.set(D_SUB, id == B_SUB_RECIPE ? SUB_RECIPE : SUB_REPAIR);
                current = null;
                refreshEntries();
            }
            case B_SHAPED -> data.set(D_SHAPED, shaped() ? 0 : 1);
            case B_COOK_TOGGLE, B_COOK_TOGGLE + 1, B_COOK_TOGGLE + 2 ->
                    data.set(D_COOK, data.get(D_COOK) ^ (1 << (id - B_COOK_TOGGLE)));
            case B_XP_DOWN, B_XP_UP -> add(D_XP, id == B_XP_UP ? 1 : -1, 0, 100);
            case B_TIME_DOWN, B_TIME_UP -> add(D_TIME, id == B_TIME_UP ? 1 : -1, 1, 300);
            case B_PCT_DOWN, B_PCT_UP -> add(D_PCT, id == B_PCT_UP ? 5 : -5, 5, 100);
            case B_COST_DOWN, B_COST_UP -> add(D_COST, id == B_COST_UP ? 1 : -1, 1, 39);
            case B_OUT_DOWN, B_OUT_UP -> changeCount(outputContainer(), outputIndex(), id == B_OUT_UP ? 1 : -1);
            case B_MAT_DOWN, B_MAT_UP -> changeCount(anvil, 1, id == B_MAT_UP ? 1 : -1);
            case B_PREV, B_NEXT -> browse(player, id == B_NEXT ? 1 : -1);
            case B_NEW -> {
                clearCurrent();
                setCurrent(null);
            }
            case B_DELETE -> delete(player);
            case B_SAVE -> save(player);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void add(int index, int delta, int min, int max) {
        data.set(index, Math.max(min, Math.min(max, data.get(index) + delta)));
    }

    private Container outputContainer() {
        return switch (data.get(D_MODE)) {
            case MODE_COOK -> cook;
            case MODE_ANVIL -> anvil;
            default -> craft;
        };
    }

    private int outputIndex() {
        return switch (data.get(D_MODE)) {
            case MODE_COOK -> 1;
            case MODE_ANVIL -> 2;
            default -> 9;
        };
    }

    private void changeCount(Container container, int index, int delta) {
        ItemStack stack = container.getItem(index);
        if (stack.isEmpty()) {
            return;
        }
        int count = Math.max(1, Math.min(stack.getMaxStackSize(), stack.getCount() + delta));
        container.setItem(index, stack.copyWithCount(count));
    }

    private void clearCurrent() {
        switch (data.get(D_MODE)) {
            case MODE_COOK -> cook.clearContent();
            case MODE_ANVIL -> anvil.clearContent();
            default -> craft.clearContent();
        }
    }

    private MinecraftServer server(Player player) {
        return player.level().getServer();
    }

    /**
     * Ricarica l'elenco delle ricette di questo tipo. La ricetta aperta e' ricordata per NOME, non per posizione:
     * cosi', se intanto un altro giocatore ne aggiunge o ne elimina una, non si rischia di sovrascrivere quella sbagliata.
     */
    private void refreshEntries() {
        MinecraftServer server = server(player);
        if (server == null || player.level().isClientSide()) {
            return;
        }
        entries = RecipeStore.list(server, kind());
        if (current != null && !entries.contains(current)) {
            current = null; // eliminata da qualcun altro: diventa una ricetta nuova
        }
        data.set(D_TOTAL, entries.size());
        data.set(D_INDEX, current == null ? -1 : entries.indexOf(current));
    }

    private void setCurrent(String name) {
        current = name;
        data.set(D_INDEX, name == null ? -1 : entries.indexOf(name));
    }

    private void browse(Player player, int dir) {
        refreshEntries();
        int total = entries.size();
        if (total == 0) {
            tell(player, Component.translatable("message.recipebench.none_saved"), false);
            return;
        }
        int index = data.get(D_INDEX);
        index = dir > 0 ? (index + 1) % total : (index <= 0 ? total - 1 : index - 1);
        String name = entries.get(index);
        try {
            RecipeStore.load(server(player), this, kind(), name);
            setCurrent(name);
        } catch (Exception e) {
            RecipeBench.LOG.error("Impossibile caricare la ricetta {}", name, e);
            tell(player, Component.translatable("message.recipebench.load_error", RecipeStore.displayName(name)), false);
        }
    }

    private void save(Player player) {
        saveNamed(player, "");
    }

    /** Salva la ricetta; se il nome e' vuoto tiene quello attuale o ne genera uno dal risultato. */
    public void saveNamed(Player player, String rawName) {
        refreshEntries();
        try {
            String name = RecipeStore.save(server(player), this, kind(), current, RecipeStore.sanitize(rawName));
            current = name;
            broadcastList(server(player));
            tell(player, Component.translatable("message.recipebench.saved", RecipeStore.displayName(name)), true);
        } catch (RecipeStore.BenchException e) {
            tell(player, e.message, false);
        } catch (Exception e) {
            RecipeBench.LOG.error("Salvataggio della ricetta fallito", e);
            tell(player, Component.translatable("message.recipebench.save_error", String.valueOf(e.getMessage())), false);
        }
    }

    private void delete(Player player) {
        refreshEntries();
        if (current == null) {
            tell(player, Component.translatable("message.recipebench.nothing_to_delete"), false);
            return;
        }
        String name = current;
        try {
            RecipeStore.delete(server(player), kind(), name);
            clearCurrent();
            current = null;
            broadcastList(server(player));
            tell(player, Component.translatable("message.recipebench.deleted", RecipeStore.displayName(name)), true);
        } catch (Exception e) {
            RecipeBench.LOG.error("Eliminazione della ricetta fallita", e);
            tell(player, Component.translatable("message.recipebench.save_error", String.valueOf(e.getMessage())), false);
        }
    }

    /** Apre nel banco una ricetta scelta dalla lista (cambiando scheda se serve). */
    public void select(Player player, int kindOrdinal, String name) {
        RecipeStore.Kind[] kinds = RecipeStore.Kind.values();
        if (kindOrdinal < 0 || kindOrdinal >= kinds.length) {
            return;
        }
        RecipeStore.Kind kind = kinds[kindOrdinal];
        switch (kind) {
            case CRAFTING -> data.set(D_MODE, MODE_CRAFT);
            case COOKING -> data.set(D_MODE, MODE_COOK);
            case ANVIL_REPAIR -> {
                data.set(D_MODE, MODE_ANVIL);
                data.set(D_SUB, SUB_REPAIR);
            }
            case ANVIL -> {
                data.set(D_MODE, MODE_ANVIL);
                data.set(D_SUB, SUB_RECIPE);
            }
        }
        current = null;
        refreshEntries();
        if (!entries.contains(name)) {
            sendList(); // non esiste piu': aggiorna la lista del giocatore
            return;
        }
        try {
            RecipeStore.load(server(player), this, kind, name);
            setCurrent(name);
        } catch (Exception e) {
            RecipeBench.LOG.error("Impossibile caricare la ricetta {}", name, e);
            tell(player, Component.translatable("message.recipebench.load_error", RecipeStore.displayName(name)), false);
        }
    }

    /** Dopo un salvataggio o un'eliminazione aggiorna tutti i giocatori che hanno un banco aperto. */
    private static void broadcastList(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.containerMenu instanceof RecipeBenchMenu menu) {
                menu.refreshEntries();
                menu.sendList();
            }
        }
    }

    /** Manda al giocatore l'elenco di tutte le ricette salvate, per la lista a sinistra. */
    private void sendList() {
        MinecraftServer server = server(player);
        if (server == null || !(player instanceof ServerPlayer sp)) {
            return;
        }
        List<BenchNet.Entry> list = new ArrayList<>();
        for (RecipeStore.Kind kind : RecipeStore.Kind.values()) {
            for (String name : RecipeStore.list(server, kind)) {
                list.add(new BenchNet.Entry(kind.ordinal(), name, RecipeStore.icon(server, kind, name)));
            }
        }
        Platform.INSTANCE.sendToPlayer(sp, new BenchNet.ListPayload(list));
    }

    private static void tell(Player player, Component message, boolean ok) {
        player.sendOverlayMessage(message.copy().withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    // ---------------------------------------------------------------- gruppi di oggetti (tag)

    /** Il gruppo scelto per questo oggetto fantasma, o null se vale solo l'oggetto esatto. */
    @Nullable
    public static Identifier getTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        return tag.getString(TAG_KEY).map(Identifier::tryParse).orElse(null);
    }

    public static ItemStack withTag(ItemStack stack, @Nullable Identifier id) {
        ItemStack copy = stack.copy();
        CompoundTag tag = copy.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (id == null) {
            tag.remove(TAG_KEY);
        } else {
            tag.putString(TAG_KEY, id.toString());
        }
        if (tag.isEmpty()) {
            copy.remove(DataComponents.CUSTOM_DATA);
        } else {
            copy.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
        return copy;
    }

    /** Tutti i gruppi dell'oggetto: prima quelli comuni tra le mod ("c:"), poi quelli di Minecraft, poi gli altri. */
    public static List<Identifier> tagsOf(ItemStack stack) {
        return stack.typeHolder().tags().map(TagKey::location)
                .sorted(Comparator.comparingInt((Identifier rl) -> switch (rl.getNamespace()) {
                    case "c" -> 0;
                    case "minecraft" -> 1;
                    default -> 2;
                }).thenComparing(Identifier::toString))
                .toList();
    }

    private static ItemStack cycleTag(ItemStack stack) {
        List<Identifier> tags = tagsOf(stack);
        if (tags.isEmpty()) {
            return stack;
        }
        Identifier current = getTag(stack);
        int next = current == null ? 0 : tags.indexOf(current) + 1;
        return withTag(stack, next < tags.size() ? tags.get(next) : null);
    }

    // ---------------------------------------------------------------- slot

    public static class GhostSlot extends Slot {
        public final boolean single;
        private final BooleanSupplier active;
        private final BooleanSupplier tagAllowed;
        private final String hint;
        private final String anvilRecipeHint;

        GhostSlot(Container container, int index, int x, int y, boolean single, BooleanSupplier active,
                  BooleanSupplier tagAllowed, String hint, String anvilRecipeHint) {
            super(container, index, x, y);
            this.single = single;
            this.active = active;
            this.tagAllowed = tagAllowed;
            this.hint = hint;
            this.anvilRecipeHint = anvilRecipeHint;
        }

        /** Se in questo slot si puo' scegliere un gruppo di oggetti (gli ingredienti si', i risultati no). */
        public boolean tagAllowed() {
            return tagAllowed.getAsBoolean();
        }

        /** Chiave di traduzione del suggerimento mostrato passando sopra lo slot vuoto. */
        public String hintKey(boolean anvilRecipe) {
            return "gui.recipebench.hint." + (anvilRecipe ? anvilRecipeHint : hint);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean isActive() {
            return active.getAsBoolean();
        }
    }
}
