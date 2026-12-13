package dev.recipebench.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.recipebench.menu.RecipeBenchMenu;
import dev.recipebench.network.BenchNet;
import dev.recipebench.platform.Platform;
import dev.recipebench.recipe.RecipeStore;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.MenuTooltipPositioner;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static dev.recipebench.menu.RecipeBenchMenu.*;

public class RecipeBenchScreen extends AbstractContainerScreen<RecipeBenchMenu> {
    private static final int TAB_W = 58, TAB_H = 20;
    // dalla 1.21.6 i colori del testo devono avere anche l'opacita' (0xFF......)
    private static final int TEXT = 0xFF404040;
    private static final String[] TABS = {"crafting", "cooking", "anvil"};
    private static final String[] FURNACES = {"smelting", "blasting", "smoking"};
    private static final ItemStack[] FURNACE_ICONS = {
            new ItemStack(Items.FURNACE), new ItemStack(Items.BLAST_FURNACE), new ItemStack(Items.SMOKER)};
    private static final int STATUS_Y = 113, BAR_Y = 125;

    private final List<Button> craftButtons = new ArrayList<>();
    private final List<Button> cookButtons = new ArrayList<>();
    private final List<Button> anvilButtons = new ArrayList<>();
    private final List<Button> repairButtons = new ArrayList<>();
    private final List<Button> anvilRecipeButtons = new ArrayList<>();
    private Button shapedButton, deleteButton, subRepair, subRecipe;
    private final Button[] cookToggles = new Button[3];
    private EditBox nameBox;
    private String nameKey;

    /**
     * Suggerimenti dei pulsanti. Sono disegnati dalla schermata (e non dal pulsante) perche' i suggerimenti
     * vengono disegnati alla fine senza la scala del banco: cosi' restano nella posizione giusta anche rimpicciolito.
     */
    private final Map<AbstractWidget, Component> widgetTips = new LinkedHashMap<>();

    // lista delle ricette salvate (a destra)
    private static final int LIST_GAP = 4, LIST_TOP = 17, HEADER_H = 12, ROW_H = 18;
    private int listScroll;
    private int listW = 100;

    // pulsante + / - tenuto premuto
    private Button heldButton;
    private int heldId, heldTicks;

    public RecipeBenchScreen(RecipeBenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, NORMAL_H);
        this.inventoryLabelY = INV_Y - 11;
    }

    @Override
    protected void init() {
        // se lo schermo e' troppo piccolo (es. schermo intero con scala automatica), questo banco usa
        // la scala interfaccia intera piu' grande con cui ci sta tutto: i pixel restano nitidi
        Window window = minecraft.getWindow();
        int fbW = window.getWidth(), fbH = window.getHeight();
        int current = window.getGuiScale();
        boolean isCreative = minecraft.player != null && minecraft.player.isCreative();
        int needW = isCreative ? 372 : 276, needH = NORMAL_H + TAB_H + 8;
        int k = current;
        while (k > 1 && (fbW / k < needW || fbH / k < needH)) {
            k--;
        }
        uiScale = (float) k / current;
        width = (int) Math.ceil((double) fbW / k);
        height = (int) Math.ceil((double) fbH / k);
        creative = minecraft != null && minecraft.player != null && minecraft.player.isCreative();
        super.init();
        // in verticale si centra contando anche le schede sopra il banco, cosi' non escono dallo schermo
        topPos = Math.max(TAB_H + 2, (height - (imageHeight + TAB_H)) / 2 + TAB_H);
        // pannello oggetti (solo creativa), banco e lista: larghezze che si adattano allo spazio libero
        int margin = 6;
        int avail = width - 2 * margin - imageWidth - (creative ? 2 : 1) * LIST_GAP;
        if (creative) {
            // prima il pannello oggetti (fino a 7 colonne), poi lo spazio rimasto va alla lista
            pickerCols = Math.max(4, Math.min(7, (avail - 80 - 20) / 18));
            pickerW = pickerCols * 18 + 20;
            listW = Math.max(80, Math.min(130, avail - pickerW));
            leftPos = (width - (pickerW + LIST_GAP + imageWidth + LIST_GAP + listW)) / 2 + pickerW + LIST_GAP;
        } else {
            listW = Math.max(80, Math.min(130, avail));
            leftPos = (width - (imageWidth + listW + LIST_GAP)) / 2;
        }
        craftButtons.clear();
        cookButtons.clear();
        anvilButtons.clear();
        repairButtons.clear();
        anvilRecipeButtons.clear();
        widgetTips.clear();
        heldButton = null;

        // Banco da lavoro
        shapedButton = button(96, 64, 72, 14, Component.empty(), B_SHAPED, craftButtons, "shaped");
        repeat(CRAFT_OUT_X + 21, CRAFT_OUT_Y - 2, 12, 10, "+", B_OUT_UP, craftButtons, "count");
        repeat(CRAFT_OUT_X + 21, CRAFT_OUT_Y + 9, 12, 10, "-", B_OUT_DOWN, craftButtons, "count");

        // Cottura: tre interruttori con l'icona del blocco
        for (int i = 0; i < 3; i++) {
            final int bit = 1 << i;
            final int id = B_COOK_TOGGLE + i;
            IconToggle toggle = new IconToggle(leftPos + 8 + i * 54, topPos + 52, 52, 28,
                    Component.translatable("gui.recipebench." + FURNACES[i]), FURNACE_ICONS[i],
                    () -> (menu.data(D_COOK) & bit) != 0, b -> send(id));
            widgetTips.put(toggle, Component.translatable("gui.recipebench.tip." + FURNACES[i]));
            addRenderableWidget(toggle);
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
        button(68, BAR_Y, 30, 12, Component.translatable("gui.recipebench.new"), B_NEW, null, "new");
        deleteButton = button(100, BAR_Y, 38, 12, Component.translatable("gui.recipebench.delete"), B_DELETE, null, "delete");
        Button save = Button.builder(Component.translatable("gui.recipebench.save"), b -> saveNow())
                .bounds(leftPos + 140, topPos + BAR_Y, 28, 12).build();
        add(save, null, "save");

        // Nome della ricetta (facoltativo: se resta vuoto il nome si genera dal risultato)
        String oldName = nameBox != null ? nameBox.getValue() : "";
        nameBox = new EditBox(font, leftPos + 38, topPos + STATUS_Y, 130, 11, Component.translatable("gui.recipebench.name.hint"));
        nameBox.setMaxLength(BenchNet.NAME_MAX);
        nameBox.setHint(Component.translatable("gui.recipebench.name.hint").withStyle(ChatFormatting.DARK_GRAY));
        nameBox.setValue(oldName);
        addRenderableWidget(nameBox);

        if (creative) {
            initPicker();
        }
        updateWidgets();
    }

    // ---------------------------------------------------------------- pannello oggetti (creativa)

    /** Rimpicciolimento del banco rispetto all'interfaccia normale (1 = nessuno). */
    private float uiScale = 1;
    /** Posizione del mouse in coordinate dello schermo (non rimpicciolite), per i suggerimenti. */
    private int screenMouseX, screenMouseY;

    /** Da coordinate del banco a coordinate dello schermo (per i suggerimenti, disegnati senza scala). */
    private int sc(int v) {
        return Math.round(v * uiScale);
    }

    private static final int NORMAL_H = 232, PICKER_GRID_TOP = 34;
    private boolean creative;
    private int pickerCols = 9, pickerW, pickerTab, pickerScroll;
    private List<CreativeModeTab> pickerTabs = List.of();
    private List<ItemStack> pickerItems = List.of();
    private EditBox searchBox;
    /** Maiusc premuto durante l'ultimo clic (letto dal clic stesso, piu' affidabile). */
    private boolean clickShift;

    private int pickerX() {
        return leftPos - LIST_GAP - pickerW;
    }

    private int pickerRows() {
        return (imageHeight - PICKER_GRID_TOP - 6) / 18;
    }

    private void initPicker() {
        // le stesse schede dell'inventario del creativo, comprese quelle aggiunte dalle altre mod
        CreativeModeTabs.tryRebuildTabContents(minecraft.player.connection.enabledFeatures(),
                minecraft.player.canUseGameMasterBlocks() && minecraft.options.operatorItemsTab().get(),
                minecraft.level.registryAccess());
        pickerTabs = CreativeModeTabs.tabs().stream()
                .filter(t -> t.getType() == CreativeModeTab.Type.CATEGORY && t.shouldDisplay())
                .toList();
        if (pickerTab >= pickerTabs.size()) {
            pickerTab = 0;
        }
        int x = pickerX();
        addRenderableWidget(Button.builder(Component.literal("<"), b -> changeTab(-1))
                .bounds(x + 6, topPos + 5, 12, 12).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> changeTab(1))
                .bounds(x + pickerW - 18, topPos + 5, 12, 12).build());
        String oldSearch = searchBox != null ? searchBox.getValue() : "";
        searchBox = new EditBox(font, x + 7, topPos + 20, pickerW - 14, 11, Component.translatable("gui.recipebench.search"));
        searchBox.setHint(Component.translatable("gui.recipebench.search").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setValue(oldSearch);
        searchBox.setResponder(s -> {
            pickerScroll = 0;
            refreshPicker();
        });
        addRenderableWidget(searchBox);
        refreshPicker();
    }

    private void changeTab(int dir) {
        if (pickerTabs.isEmpty()) {
            return;
        }
        pickerTab = Math.floorMod(pickerTab + dir, pickerTabs.size());
        pickerScroll = 0;
        if (!searchBox.getValue().isEmpty()) {
            searchBox.setValue(""); // ricarica anche la lista
        } else {
            refreshPicker();
        }
    }

    /** Oggetti da mostrare: quelli della scheda scelta, oppure i risultati della ricerca ("@mod" cerca per mod). */
    private void refreshPicker() {
        String q = searchBox == null ? "" : searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty()) {
            List<ItemStack> found = new ArrayList<>();
            for (ItemStack s : CreativeModeTabs.searchTab().getDisplayItems()) {
                Identifier id = BuiltInRegistries.ITEM.getKey(s.getItem());
                boolean match = q.startsWith("@")
                        ? id.getNamespace().contains(q.substring(1))
                        : s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q) || id.toString().contains(q);
                if (match) {
                    found.add(s);
                }
            }
            pickerItems = found;
        } else if (!pickerTabs.isEmpty()) {
            pickerItems = new ArrayList<>(pickerTabs.get(pickerTab).getDisplayItems());
        } else {
            pickerItems = List.of();
        }
        clampPickerScroll();
    }

    private void clampPickerScroll() {
        int totalRows = (pickerItems.size() + pickerCols - 1) / pickerCols;
        pickerScroll = Math.max(0, Math.min(Math.max(0, totalRows - pickerRows()), pickerScroll));
    }

    private boolean overPicker(double mx, double my) {
        return creative && mx >= pickerX() && mx < pickerX() + pickerW && my >= topPos && my < topPos + imageHeight;
    }

    /** Indice della casella del pannello sotto il mouse (anche vuota), o -1 se fuori dalla griglia. */
    private int pickerCellAt(double mx, double my) {
        if (!creative) {
            return -1;
        }
        int gx = pickerX() + 7, gy = topPos + PICKER_GRID_TOP;
        int col = (int) Math.floor((mx - gx) / 18), row = (int) Math.floor((my - gy) / 18);
        if (mx < gx || my < gy || col < 0 || col >= pickerCols || row < 0 || row >= pickerRows()) {
            return -1;
        }
        return (pickerScroll + row) * pickerCols + col;
    }

    private void renderPicker(GuiGraphicsExtractor g, int mx, int my) {
        int x = pickerX();
        panel(g, x, topPos, pickerW, imageHeight);
        if (!pickerTabs.isEmpty()) {
            CreativeModeTab tab = pickerTabs.get(pickerTab);
            int maxW = pickerW - 60;
            String name = tab.getDisplayName().getString();
            if (font.width(name) > maxW) {
                name = font.plainSubstrByWidth(name, maxW - font.width("...")) + "...";
            }
            int textW = font.width(name);
            int startX = x + (pickerW - (textW + 18)) / 2;
            g.item(tab.getIconItem(), startX, topPos + 3);
            g.text(font, name, startX + 18, topPos + 7, TEXT, false);
        }
        int gx = x + 7, gy = topPos + PICKER_GRID_TOP;
        int hovered = pickerCellAt(mx, my);
        for (int r = 0; r < pickerRows(); r++) {
            for (int c = 0; c < pickerCols; c++) {
                int sx = gx + c * 18, sy = gy + r * 18;
                slotFrame(g, sx - 1, sy - 1);
                int i = (pickerScroll + r) * pickerCols + c;
                if (i < pickerItems.size()) {
                    g.item(pickerItems.get(i), sx, sy);
                }
                if (i == hovered) {
                    g.fill(sx, sy, sx + 16, sy + 16, 0x80FFFFFF);
                }
            }
        }
        // barra di scorrimento
        int totalRows = (pickerItems.size() + pickerCols - 1) / pickerCols, rows = pickerRows();
        if (totalRows > rows) {
            int top = gy - 1, h = rows * 18;
            int barH = Math.max(10, h * rows / totalRows);
            int barY = top + (h - barH) * pickerScroll / (totalRows - rows);
            int bx = x + pickerW - 9;
            g.fill(bx, top, bx + 3, top + h, 0xFF8B8B8B);
            g.fill(bx, barY, bx + 3, barY + barH, 0xFF555555);
        }
    }

    private boolean clickPicker(double mx, double my) {
        int cell = pickerCellAt(mx, my);
        if (cell < 0) {
            return false;
        }
        if (!menu.getCarried().isEmpty()) {
            // come nel creativo: cliccando il pannello con un oggetto in mano, l'oggetto sparisce
            Platform.INSTANCE.sendToServer(new BenchNet.PickPayload(ItemStack.EMPTY, false));
        } else if (cell < pickerItems.size()) {
            Platform.INSTANCE.sendToServer(new BenchNet.PickPayload(pickerItems.get(cell), clickShift || minecraft.hasShiftDown()));
        }
        return true;
    }

    private void saveNow() {
        Platform.INSTANCE.sendToServer(new BenchNet.ActionPayload(BenchNet.ACTION_SAVE, 0, nameBox.getValue()));
        nameBox.setFocused(false);
    }

    /** Nome della ricetta salvata aperta ora nel banco, o null se e' una ricetta nuova. */
    private String currentName() {
        int index = menu.data(D_INDEX);
        if (index < 0) {
            return null;
        }
        int kind = menu.kind().ordinal();
        int i = 0;
        for (BenchNet.Entry e : BenchNet.clientEntries) {
            if (e.kind() == kind && i++ == index) {
                return e.name();
            }
        }
        return null;
    }

    /** Quando si apre un'altra ricetta (o se ne inizia una nuova) il campo nome si aggiorna da solo. */
    private void syncName() {
        int index = menu.data(D_INDEX);
        String name = currentName();
        if (index >= 0 && name == null) {
            return; // l'elenco aggiornato non e' ancora arrivato
        }
        String key = menu.kind() + ":" + index + ":" + name;
        if (!key.equals(nameKey)) {
            nameKey = key;
            nameBox.setValue(name == null ? "" : RecipeStore.displayName(name));
            nameBox.moveCursorToStart(false); // mostra l'inizio del nome, non la fine
        }
    }

    private Button button(int x, int y, int w, int h, Component label, int id, List<Button> group, String tooltipKey) {
        Button b = Button.builder(label, btn -> send(id)).bounds(leftPos + x, topPos + y, w, h).build();
        return add(b, group, tooltipKey);
    }

    /** Pulsante che, tenuto premuto, ripete il comando sempre piu' velocemente. */
    private Button repeat(int x, int y, int w, int h, String label, int id, List<Button> group, String tooltipKey) {
        Button b = Button.builder(Component.literal(label), btn -> {
            send(id);
            heldButton = btn;
            heldId = id;
            heldTicks = 0;
        }).bounds(leftPos + x, topPos + y, w, h).build();
        return add(b, group, tooltipKey);
    }

    private Button add(Button b, List<Button> group, String tooltipKey) {
        if (tooltipKey != null) {
            widgetTips.put(b, Component.translatable("gui.recipebench.tip." + tooltipKey));
        }
        addRenderableWidget(b);
        if (group != null) {
            group.add(b);
        }
        return b;
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        tickHeldButton();
        updateWidgets();
        syncName();
    }

    private void tickHeldButton() {
        if (heldButton == null || minecraft == null) {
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

    private void updateWidgets() {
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

    // ---------------------------------------------------------------- disegno

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick); // sfondo scuro trasparente, come prima
        g.pose().pushMatrix();
        g.pose().scale(uiScale, uiScale);
        mouseX = (int) (mouseX / uiScale);
        mouseY = (int) (mouseY / uiScale);
        if (creative) {
            renderPicker(g, mouseX, mouseY);
        }
        int mode = menu.data(D_MODE);
        for (int i = 0; i < TABS.length; i++) {
            if (i != mode) {
                drawTab(g, i, false);
            }
        }
        panel(g, leftPos, topPos, imageWidth, imageHeight);
        drawTab(g, mode, true);

        // separatore sopra la riga di stato
        g.fill(leftPos + 7, topPos + STATUS_Y - 4, leftPos + imageWidth - 7, topPos + STATUS_Y - 3, 0xFF8B8B8B);
        g.fill(leftPos + 7, topPos + STATUS_Y - 3, leftPos + imageWidth - 7, topPos + STATUS_Y - 2, 0xFFFFFFFF);

        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                slotFrame(g, leftPos + slot.x - 1, topPos + slot.y - 1);
            }
        }

        int x = leftPos, y = topPos;
        switch (mode) {
            case MODE_CRAFT -> arrow(g, x + 92, y + GRID_Y + 19);
            case MODE_COOK -> arrow(g, x + 78, y + COOK_Y);
            default -> {
                plus(g, x + 56, y + ANVIL_Y + 4);
                if (menu.data(D_SUB) == SUB_RECIPE) {
                    arrow(g, x + 104, y + ANVIL_Y + 1);
                }
            }
        }
        g.pose().popMatrix();
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(font, title, titleLabelX, titleLabelY, TEXT, false);
        g.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);

        int mode = menu.data(D_MODE);
        if (mode == MODE_COOK) {
            g.text(font, Component.translatable("gui.recipebench.works_in"), 8, 42, TEXT, false);
            g.text(font, Component.translatable("gui.recipebench.xp", String.format("%.1f", menu.data(D_XP) / 10f)), 8, 86, TEXT, false);
            g.text(font, Component.translatable("gui.recipebench.time", menu.data(D_TIME)), 8, 100, TEXT, false);
        } else if (mode == MODE_ANVIL) {
            if (menu.data(D_SUB) == SUB_RECIPE) {
                g.text(font, Component.translatable("gui.recipebench.material_count", menu.anvil.getItem(1).getCount()), 8, 64, TEXT, false);
                g.text(font, Component.translatable("gui.recipebench.cost", menu.data(D_COST)), 8, 79, TEXT, false);
            } else {
                g.text(font, Component.translatable("gui.recipebench.repair", menu.data(D_PCT)), 8, 64, TEXT, false);
                g.text(font, Component.translatable("gui.recipebench.cost_per_piece", menu.data(D_COST)), 8, 79, TEXT, false);
            }
        }

        // riga di stato: dice chiaramente se stai creando una ricetta nuova o modificandone una salvata
        boolean editing = menu.data(D_INDEX) >= 0;
        Component status = editing
                ? Component.translatable("gui.recipebench.status.editing").withStyle(ChatFormatting.DARK_BLUE)
                : Component.translatable("gui.recipebench.status.new");
        g.text(font, status, 8, BAR_Y + 2, TEXT, false);
        g.text(font, Component.translatable("gui.recipebench.name.label"), 8, STATUS_Y + 2, TEXT, false);

        for (int i = 0; i < TABS.length; i++) {
            Component label = Component.translatable("gui.recipebench.tab." + TABS[i]);
            int color = i == mode ? TEXT : 0xFFE0E0E0;
            g.text(font, label, i * (TAB_W + 1) + (TAB_W - font.width(label)) / 2, -TAB_H + 7, color, i != mode);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        screenMouseX = mouseX;
        screenMouseY = mouseY;
        g.pose().pushMatrix();
        g.pose().scale(uiScale, uiScale);
        mouseX = (int) (mouseX / uiScale);
        mouseY = (int) (mouseY / uiScale);
        extractContents(g, mouseX, mouseY, partialTick);
        // "#" arancione sugli ingredienti che accettano un intero gruppo di oggetti (sopra le icone)
        g.nextStratum();
        for (int i = 0; i < GHOSTS; i++) {
            Slot slot = menu.slots.get(i);
            if (slot.isActive() && slot.hasItem() && RecipeBenchMenu.getTag(slot.getItem()) != null) {
                g.text(font, "#", leftPos + slot.x, topPos + slot.y - 1, 0xFFFFAA00, true);
            }
        }
        String fullName = renderList(g, mouseX, mouseY);
        extractCarriedItem(g, mouseX, mouseY);
        extractSnapbackItem(g);
        // suggerimenti: si disegnano alla fine senza scala, quindi in coordinate dello schermo
        extractTooltip(g, mouseX, mouseY);
        int cell = pickerCellAt(mouseX, mouseY);
        if (cell >= 0 && cell < pickerItems.size() && menu.getCarried().isEmpty()) {
            g.setTooltipForNextFrame(font, pickerItems.get(cell), screenMouseX, screenMouseY);
        }
        if (fullName != null) {
            g.setTooltipForNextFrame(font, Component.literal(fullName), screenMouseX, screenMouseY);
        }
        for (Map.Entry<AbstractWidget, Component> tip : widgetTips.entrySet()) {
            AbstractWidget w = tip.getKey();
            if (w.visible && w.isHovered()) {
                ScreenRectangle rect = new ScreenRectangle(sc(w.getX()), sc(w.getY()), sc(w.getWidth()), sc(w.getHeight()));
                g.setTooltipForNextFrame(font, Tooltip.splitTooltip(minecraft, tip.getValue()),
                        new MenuTooltipPositioner(rect), screenMouseX, screenMouseY, false);
                break;
            }
        }
        g.pose().popMatrix();
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor g, int x, int y) {
        if (hoveredSlot instanceof RecipeBenchMenu.GhostSlot ghost) {
            // caselle del banco: nessun suggerimento; se c'e' un oggetto, solo il suo nome (e il gruppo scelto)
            if (menu.getCarried().isEmpty() && ghost.isActive() && ghost.hasItem()) {
                List<Component> lines = new ArrayList<>(getTooltipFromContainerItem(ghost.getItem()));
                Identifier tag = RecipeBenchMenu.getTag(ghost.getItem());
                if (tag != null) {
                    lines.add(Component.translatable("gui.recipebench.hint.tag_active", "#" + tag).withStyle(ChatFormatting.GOLD));
                }
                g.setComponentTooltipForNextFrame(font, lines, screenMouseX, screenMouseY);
            }
            return;
        }
        super.extractTooltip(g, screenMouseX, screenMouseY);
    }

    // ---------------------------------------------------------------- lista delle ricette salvate

    private record Row(int kind, BenchNet.Entry entry) {
    }

    private static final String[] KIND_LABELS = {"crafting", "cooking", "anvil_repair", "anvil"};

    /** Righe della lista: un titolo per ogni tipo di ricetta, poi le sue ricette. */
    private List<Row> listRows() {
        List<Row> rows = new ArrayList<>();
        int lastKind = -1;
        for (BenchNet.Entry e : BenchNet.clientEntries) {
            if (e.kind() != lastKind) {
                rows.add(new Row(e.kind(), null));
                lastKind = e.kind();
            }
            rows.add(new Row(e.kind(), e));
        }
        return rows;
    }

    private int listX() {
        return leftPos + imageWidth + LIST_GAP;
    }

    private int listViewTop() {
        return topPos + LIST_TOP;
    }

    private int listViewBottom() {
        return topPos + imageHeight - 5;
    }

    private boolean overList(double mx, double my) {
        return mx >= listX() && mx < listX() + listW && my >= topPos && my < topPos + imageHeight;
    }

    private int listContentHeight(List<Row> rows) {
        int h = 0;
        for (Row r : rows) {
            h += r.entry() == null ? HEADER_H : ROW_H;
        }
        return h;
    }

    private void clampScroll(List<Row> rows) {
        int max = Math.max(0, listContentHeight(rows) - (listViewBottom() - listViewTop()));
        listScroll = Math.max(0, Math.min(max, listScroll));
    }

    /** Disegna la lista; restituisce il nome completo se il mouse e' sopra un nome accorciato. */
    private String renderList(GuiGraphicsExtractor g, int mx, int my) {
        int x = listX(), w = listW;
        panel(g, x, topPos, w, imageHeight);
        g.text(font, Component.translatable("gui.recipebench.list.title"), x + 7, topPos + 6, TEXT, false);

        List<Row> rows = listRows();
        if (rows.isEmpty()) {
            g.textWithWordWrap(font, Component.translatable("gui.recipebench.list.empty"), x + 7, listViewTop() + 2, w - 14, 0xFF707070, false);
            return null;
        }
        clampScroll(rows);
        int top = listViewTop(), bottom = listViewBottom();
        String selected = currentName();
        int selectedKind = menu.kind().ordinal();
        String hoveredFull = null;

        // il ritaglio segue da solo la scala del banco (viene trasformato con la posa corrente)
        g.enableScissor(x + 3, top, x + w - 3, bottom);
        int y = top - listScroll;
        for (Row r : rows) {
            int h = r.entry() == null ? HEADER_H : ROW_H;
            if (y + h > top && y < bottom) {
                if (r.entry() == null) {
                    g.text(font, Component.translatable("gui.recipebench.list." + KIND_LABELS[r.kind()]),
                            x + 7, y + 3, 0xFF707070, false);
                } else {
                    BenchNet.Entry e = r.entry();
                    boolean isSelected = e.kind() == selectedKind && e.name().equals(selected);
                    boolean hovered = mx >= x + 4 && mx < x + w - 4 && my >= Math.max(y, top) && my < Math.min(y + h, bottom);
                    if (isSelected) {
                        g.fill(x + 4, y, x + w - 4, y + h, 0xFF8B8B8B);
                    } else if (hovered) {
                        g.fill(x + 4, y, x + w - 4, y + h, 0xFFAFAFAF);
                    }
                    g.item(e.icon(), x + 5, y + 1);
                    String full = RecipeStore.displayName(e.name());
                    int maxW = w - 38;
                    String shown = full;
                    if (font.width(full) > maxW) {
                        shown = font.plainSubstrByWidth(full, maxW - font.width("...")) + "...";
                        if (hovered) {
                            hoveredFull = full;
                        }
                    }
                    g.text(font, shown, x + 23, y + 5, isSelected ? 0xFFFFFFFF : TEXT, isSelected);
                }
            }
            y += h;
        }
        g.disableScissor();

        // barra di scorrimento
        int content = listContentHeight(rows), view = bottom - top;
        if (content > view) {
            int barH = Math.max(12, view * view / content);
            int barY = top + (view - barH) * listScroll / (content - view);
            g.fill(x + w - 5, top, x + w - 3, bottom, 0xFF8B8B8B);
            g.fill(x + w - 5, barY, x + w - 3, barY + barH, 0xFF555555);
        }
        return hoveredFull;
    }

    private boolean draggingBar;

    /** Sposta la lista in modo che la barra segua il mouse. */
    private void dragBarTo(double my) {
        List<Row> rows = listRows();
        int content = listContentHeight(rows), view = listViewBottom() - listViewTop();
        if (content <= view) {
            return;
        }
        int barH = Math.max(12, view * view / content);
        double t = (my - listViewTop() - barH / 2.0) / Math.max(1, view - barH);
        listScroll = (int) Math.round(t * (content - view));
        clampScroll(rows);
    }

    /** Lo stesso evento del mouse, con le coordinate del banco (divise per la scala). */
    private MouseButtonEvent scaled(MouseButtonEvent event) {
        return uiScale == 1 ? event : new MouseButtonEvent(event.x() / uiScale, event.y() / uiScale, event.buttonInfo());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        event = scaled(event);
        dragX /= uiScale;
        dragY /= uiScale;
        if (draggingBar) {
            dragBarTo(event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        event = scaled(event);
        draggingBar = false;
        heldButton = null;
        return super.mouseReleased(event);
    }

    /** Clic sulla lista: apre la ricetta, oppure prende la barra di scorrimento. */
    private boolean clickList(double mx, double my) {
        if (!overList(mx, my) || my < listViewTop() || my >= listViewBottom()) {
            return false;
        }
        int content = listContentHeight(listRows()), view = listViewBottom() - listViewTop();
        if (content > view && mx >= listX() + listW - 7) {
            draggingBar = true;
            dragBarTo(my);
            return true;
        }
        int y = listViewTop() - listScroll;
        for (Row r : listRows()) {
            int h = r.entry() == null ? HEADER_H : ROW_H;
            if (my >= y && my < y + h) {
                if (r.entry() != null) {
                    Platform.INSTANCE.sendToServer(new BenchNet.ActionPayload(BenchNet.ACTION_SELECT, r.kind(), r.entry().name()));
                    if (minecraft != null) {
                        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    }
                }
                return true;
            }
            y += h;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        mouseX /= uiScale;
        mouseY /= uiScale;
        if (overList(mouseX, mouseY)) {
            listScroll -= (int) Math.round(scrollY * ROW_H);
            clampScroll(listRows());
            return true;
        }
        if (overPicker(mouseX, mouseY)) {
            pickerScroll -= (int) Math.signum(scrollY);
            clampPickerScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // ---------------------------------------------------------------- tastiera (campo nome)

    @Override
    public boolean keyPressed(KeyEvent event) {
        EditBox box = nameBox != null && nameBox.isFocused() ? nameBox
                : searchBox != null && searchBox.isFocused() ? searchBox : null;
        if (box != null) {
            int keyCode = event.key();
            boolean enter = keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER;
            if (keyCode == InputConstants.KEY_ESCAPE || (enter && box == searchBox)) {
                box.setFocused(false);
                setFocused(null);
                return true;
            }
            if (enter) {
                saveNow();
                return true;
            }
            box.keyPressed(event);
            return true; // cosi' scrivendo "e" non si chiude il banco
        }
        return super.keyPressed(event);
    }

    /** Le lettere vanno sempre alla casella attiva, anche se il clic che l'ha attivata non e' passato dalla schermata. */
    @Override
    public boolean charTyped(CharacterEvent event) {
        EditBox box = nameBox != null && nameBox.isFocused() ? nameBox
                : searchBox != null && searchBox.isFocused() ? searchBox : null;
        if (box != null) {
            return box.charTyped(event);
        }
        return super.charTyped(event);
    }

    // ---------------------------------------------------------------- schede

    private int tabAt(double mouseX, double mouseY) {
        if (mouseY < topPos - TAB_H || mouseY >= topPos) {
            return -1;
        }
        for (int i = 0; i < TABS.length; i++) {
            int tx = leftPos + i * (TAB_W + 1);
            if (mouseX >= tx && mouseX < tx + TAB_W) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX / uiScale, mouseY / uiScale);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        event = scaled(event);
        clickShift = event.hasShiftDown();
        double mouseX = event.x(), mouseY = event.y();
        boolean left = event.button() == InputConstants.MOUSE_BUTTON_LEFT;
        if (nameBox != null && !nameBox.isMouseOver(mouseX, mouseY)) {
            nameBox.setFocused(false);
        }
        if (searchBox != null && !searchBox.isMouseOver(mouseX, mouseY)) {
            searchBox.setFocused(false);
        }
        if (nameBox != null && nameBox.isVisible() && nameBox.isMouseOver(mouseX, mouseY)) {
            setFocused(nameBox);
            nameBox.setFocused(true);
            nameBox.mouseClicked(event, doubleClick);
            return true;
        }
        if (searchBox != null && searchBox.isVisible() && searchBox.isMouseOver(mouseX, mouseY)) {
            setFocused(searchBox); // attiva davvero la casella (prima la prendeva il pannello)
            searchBox.setFocused(true);
            searchBox.mouseClicked(event, doubleClick);
            return true;
        }
        if (left && clickList(mouseX, mouseY)) {
            return true;
        }
        if (left && clickPicker(mouseX, mouseY)) {
            return true;
        }
        int tab = tabAt(mouseX, mouseY);
        if (left && tab >= 0) {
            if (tab != menu.data(D_MODE)) {
                send(B_MODE + tab);
                if (minecraft != null) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                }
            }
            return true;
        }
        return super.mouseClicked(event, false); // niente "doppio clic = raccogli tutto" nel banco
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return tabAt(mouseX, mouseY) < 0 && !overList(mouseX, mouseY) && !overPicker(mouseX, mouseY)
                && super.hasClickedOutside(mouseX, mouseY, left, top);
    }

    // ---------------------------------------------------------------- interruttore con icona (forni)

    private static class IconToggle extends Button {
        private final ItemStack icon;
        private final BooleanSupplier on;

        IconToggle(int x, int y, int w, int h, Component label, ItemStack icon, BooleanSupplier on, OnPress press) {
            super(x, y, w, h, label, press, DEFAULT_NARRATION);
            this.icon = icon;
            this.on = on;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            extractDefaultSprite(g);
            int cx = getX() + width / 2;
            g.item(icon, cx - 8, getY() + 2);
            if (!on.getAsBoolean()) {
                // scurisce in modo uniforme tutto l'interno del pulsante (niente riquadro attorno all'icona);
                // disegnato dopo l'icona, quindi sopra di essa
                g.fill(getX() + 2, getY() + 2, getX() + width - 2, getY() + height - 2, 0x99404040);
            }
            // la scritta va sopra lo strato scuro, cosi' resta leggibile
            int color = active ? 0xFFFFFFFF : 0xFFA0A0A0;
            g.centeredText(Minecraft.getInstance().font, getMessage(), cx, getY() + height - 9, color);
        }
    }

    // ---------------------------------------------------------------- primitive grafiche in stile Minecraft

    private void drawTab(GuiGraphicsExtractor g, int i, boolean active) {
        int x = leftPos + i * (TAB_W + 1);
        int y = topPos - TAB_H;
        int bottom = active ? topPos + 3 : topPos;
        int bg = active ? 0xFFC6C6C6 : 0xFF8B8B8B;
        g.fill(x, y, x + TAB_W, bottom, 0xFF000000);
        g.fill(x + 1, y + 1, x + TAB_W - 1, bottom, bg);
        g.fill(x + 1, y + 1, x + TAB_W - 2, y + 3, active ? 0xFFFFFFFF : 0xFFA8A8A8);
        g.fill(x + 1, y + 1, x + 3, bottom, active ? 0xFFFFFFFF : 0xFFA8A8A8);
        g.fill(x + TAB_W - 3, y + 2, x + TAB_W - 1, bottom, active ? 0xFF555555 : 0xFF666666);
        if (active) {
            g.fill(x + 3, topPos - 1, x + TAB_W - 3, topPos + 3, bg);
        }
    }

    private static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, 0xFF000000);
        g.fill(x, y + 1, x + w, y + h - 1, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC6C6C6);
        g.fill(x + 1, y + 1, x + w - 3, y + 3, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + 3, y + h - 3, 0xFFFFFFFF);
        g.fill(x + 3, y + h - 3, x + w - 1, y + h - 1, 0xFF555555);
        g.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, 0xFF555555);
    }

    private static void slotFrame(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        g.fill(x, y, x + 17, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + 17, 0xFF373737);
        g.fill(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
    }

    private static void arrow(GuiGraphicsExtractor g, int x, int y) {
        int c = 0xFF8B8B8B;
        g.fill(x, y + 6, x + 15, y + 10, c);
        for (int i = 0; i < 8; i++) {
            g.fill(x + 15 + i, y + i, x + 16 + i, y + 16 - i, c);
        }
    }

    private static void plus(GuiGraphicsExtractor g, int x, int y) {
        int c = 0xFF8B8B8B;
        g.fill(x, y + 3, x + 10, y + 7, c);
        g.fill(x + 3, y, x + 7, y + 10, c);
    }
}
