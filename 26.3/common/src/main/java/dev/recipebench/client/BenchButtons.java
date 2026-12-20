package dev.recipebench.client;

import dev.recipebench.menu.RecipeBenchMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static dev.recipebench.menu.RecipeBenchMenu.*;

/** I pulsanti del banco: creazione, visibilita' secondo la scheda aperta e ripetizione di quelli tenuti premuti. */
final class BenchButtons {
    private static final String[] FURNACES = {"smelting", "blasting", "smoking"};
    private static final ItemStack[] FURNACE_ICONS = {
            new ItemStack(Items.FURNACE), new ItemStack(Items.BLAST_FURNACE), new ItemStack(Items.SMOKER)};

    private final RecipeBenchScreen screen;
    private final RecipeBenchMenu menu;
    private final Minecraft minecraft = Minecraft.getInstance();

    private final List<Button> craftButtons = new ArrayList<>();
    private final List<Button> cookButtons = new ArrayList<>();
    private final List<Button> anvilButtons = new ArrayList<>();
    private final List<Button> repairButtons = new ArrayList<>();
    private final List<Button> anvilRecipeButtons = new ArrayList<>();
    private Button shapedButton, deleteButton, subRepair, subRecipe;
    private final Button[] cookToggles = new Button[3];

    /**
     * Suggerimenti dei pulsanti. Sono disegnati dalla schermata (e non dal pulsante) perche' i suggerimenti
     * vengono disegnati alla fine senza la scala del banco: cosi' restano nella posizione giusta anche rimpicciolito.
     */
    final Map<AbstractWidget, Component> tips = new LinkedHashMap<>();

    // pulsante + / - tenuto premuto
    private Button heldButton;
    private int heldId, heldTicks;

    BenchButtons(RecipeBenchScreen screen) {
        this.screen = screen;
        this.menu = screen.getMenu();
    }

    void create() {
        craftButtons.clear();
        cookButtons.clear();
        anvilButtons.clear();
        repairButtons.clear();
        anvilRecipeButtons.clear();
        tips.clear();
        heldButton = null;

        // Banco da lavoro
        shapedButton = button(96, 64, 72, 14, Component.empty(), B_SHAPED, craftButtons, "shaped");
        repeat(CRAFT_OUT_X + 21, CRAFT_OUT_Y - 2, 12, 10, "+", B_OUT_UP, craftButtons, "count");
        repeat(CRAFT_OUT_X + 21, CRAFT_OUT_Y + 9, 12, 10, "-", B_OUT_DOWN, craftButtons, "count");

        // Cottura: tre interruttori con l'icona del blocco
        for (int i = 0; i < 3; i++) {
            final int bit = 1 << i;
            final int id = B_COOK_TOGGLE + i;
            IconToggle toggle = new IconToggle(screen.left() + 8 + i * 54, screen.top() + 52, 52, 28,
                    Component.translatable("gui.recipebench." + FURNACES[i]), FURNACE_ICONS[i],
                    () -> (menu.data(D_COOK) & bit) != 0, b -> send(id));
            tips.put(toggle, Component.translatable("gui.recipebench.tip." + FURNACES[i]));
            screen.addWidget(toggle);
            cookButtons.add(toggle);
            cookToggles[i] = toggle;
        }
        repeat(134, 84, 16, 12, "-", B_XP_DOWN, cookButtons, "hold");
        repeat(152, 84, 16, 12, "+", B_XP_UP, cookButtons, "hold");
        repeat(134, 98, 16, 12, "-", B_TIME_DOWN, cookButtons, "hold");
        repeat(152, 98, 16, 12, "+", B_TIME_UP, cookButtons, "hold");

        // Incudine
        subRepair = button(8, 16, 79, 13, Component.translatable("gui.recipebench.sub.repair"), B_SUB_REPAIR, anvilButtons, "sub.repair");
        subRecipe = button(89, 16, 79, 13, Component.translatable("gui.recipebench.sub.recipe"), B_SUB_RECIPE, anvilButtons, "sub.recipe");
        repeat(134, 62, 16, 12, "-", B_PCT_DOWN, repairButtons, "hold");
        repeat(152, 62, 16, 12, "+", B_PCT_UP, repairButtons, "hold");
        repeat(134, 77, 16, 12, "-", B_COST_DOWN, anvilButtons, "hold");
        repeat(152, 77, 16, 12, "+", B_COST_UP, anvilButtons, "hold");
        repeat(134, 62, 16, 12, "-", B_MAT_DOWN, anvilRecipeButtons, "mat");
        repeat(152, 62, 16, 12, "+", B_MAT_UP, anvilRecipeButtons, "mat");
        repeat(ANVIL_OUT_X + 20, ANVIL_Y - 2, 12, 10, "+", B_OUT_UP, anvilRecipeButtons, "count");
        repeat(ANVIL_OUT_X + 20, ANVIL_Y + 9, 12, 10, "-", B_OUT_DOWN, anvilRecipeButtons, "count");

        // Barra in basso (sempre visibile)
        button(68, RecipeBenchScreen.BAR_Y, 30, 12, Component.translatable("gui.recipebench.new"), B_NEW, null, "new");
        deleteButton = button(100, RecipeBenchScreen.BAR_Y, 38, 12, Component.translatable("gui.recipebench.delete"), B_DELETE, null, "delete");
        Button save = Button.builder(Component.translatable("gui.recipebench.save"), b -> screen.saveNow())
                .bounds(screen.left() + 140, screen.top() + RecipeBenchScreen.BAR_Y, 28, 12).build();
        add(save, null, "save");
    }

    private Button button(int x, int y, int w, int h, Component label, int id, List<Button> group, String tooltipKey) {
        Button b = Button.builder(label, btn -> send(id)).bounds(screen.left() + x, screen.top() + y, w, h).build();
        return add(b, group, tooltipKey);
    }

    /** Pulsante che, tenuto premuto, ripete il comando sempre piu' velocemente. */
    private Button repeat(int x, int y, int w, int h, String label, int id, List<Button> group, String tooltipKey) {
        Button b = Button.builder(Component.literal(label), btn -> {
            send(id);
            heldButton = btn;
            heldId = id;
            heldTicks = 0;
        }).bounds(screen.left() + x, screen.top() + y, w, h).build();
        return add(b, group, tooltipKey);
    }

    private Button add(Button b, List<Button> group, String tooltipKey) {
        if (tooltipKey != null) {
            tips.put(b, Component.translatable("gui.recipebench.tip." + tooltipKey));
        }
        screen.addWidget(b);
        if (group != null) {
            group.add(b);
        }
        return b;
    }

    void send(int id) {
        if (minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    /** Il tasto del mouse e' stato lasciato. */
    void release() {
        heldButton = null;
    }

    void tickHeld() {
        if (heldButton == null) {
            return;
        }
        boolean down = minecraft.mouseHandler.isLeftPressed();
        if (!down || !heldButton.visible || !heldButton.isHovered()) {
            heldButton = null;
            return;
        }
        heldTicks++;
        // mezzo secondo di attesa, poi ~7 al secondo, poi 20 al secondo, poi 60 al secondo
        int repeats = heldTicks < 10 ? 0 : heldTicks < 30 ? (heldTicks % 3 == 0 ? 1 : 0) : heldTicks < 60 ? 1 : 3;
        for (int i = 0; i < repeats; i++) {
            send(heldId);
        }
    }

    void update() {
        int mode = menu.data(D_MODE);
        boolean anvilRecipe = menu.data(D_SUB) == SUB_RECIPE;
        craftButtons.forEach(b -> b.visible = mode == MODE_CRAFT);
        cookButtons.forEach(b -> b.visible = mode == MODE_COOK);
        anvilButtons.forEach(b -> b.visible = mode == MODE_ANVIL);
        repairButtons.forEach(b -> b.visible = mode == MODE_ANVIL && !anvilRecipe);
        anvilRecipeButtons.forEach(b -> b.visible = mode == MODE_ANVIL && anvilRecipe);

        shapedButton.setMessage(Component.translatable(menu.shaped() ? "gui.recipebench.shaped" : "gui.recipebench.shapeless"));
        int mask = menu.data(D_COOK);
        for (int i = 0; i < 3; i++) {
            boolean on = (mask & (1 << i)) != 0;
            cookToggles[i].setMessage(Component.translatable("gui.recipebench." + FURNACES[i])
                    .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
        subRepair.active = anvilRecipe;
        subRecipe.active = !anvilRecipe;
        deleteButton.active = menu.data(D_INDEX) >= 0;
    }
}
