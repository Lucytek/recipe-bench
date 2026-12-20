package dev.recipebench.client;

import com.mojang.blaze3d.platform.Window;
import dev.recipebench.menu.GhostSlot;
import dev.recipebench.menu.GhostTags;
import dev.recipebench.menu.RecipeBenchMenu;
import dev.recipebench.network.BenchNet;
import dev.recipebench.platform.Platform;
import dev.recipebench.recipe.RecipeNames;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static dev.recipebench.client.BenchGraphics.*;
import static dev.recipebench.menu.RecipeBenchMenu.*;

public class RecipeBenchScreen extends AbstractContainerScreen<RecipeBenchMenu> {
    private static final int TAB_W = 58, TAB_H = 20;
    private static final String[] TABS = {"crafting", "cooking", "anvil"};
    private static final int NORMAL_H = 232, STATUS_Y = 113;
    static final int BAR_Y = 125;
    /** Spazio tra il banco e i due pannelli ai lati. */
    static final int GAP = 4;

    private final BenchButtons buttons = new BenchButtons(this);
    private final ItemPicker picker = new ItemPicker(this);
    private final RecipeList list = new RecipeList(this);
    private EditBox nameBox;
    private String nameKey;

    /** Rimpicciolimento del banco rispetto all'interfaccia normale (1 = nessuno). */
    private float uiScale = 1;

    public RecipeBenchScreen(RecipeBenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 232;
        this.inventoryLabelY = INV_Y - 11;
    }

    @Override
    protected void init() {
        // se lo schermo e' troppo piccolo (es. schermo intero con scala automatica), questo banco usa
        // la scala interfaccia intera piu' grande con cui ci sta tutto: i pixel restano nitidi
        Window window = minecraft.getWindow();
        int fbW = window.getWidth(), fbH = window.getHeight();
        int current = (int) Math.round(window.getGuiScale());
        boolean isCreative = minecraft.player != null && minecraft.player.isCreative();
        int needW = isCreative ? 372 : 276, needH = NORMAL_H + TAB_H + 8;
        int k = current;
        while (k > 1 && (fbW / k < needW || fbH / k < needH)) {
            k--;
        }
        uiScale = (float) k / current;
        width = (int) Math.ceil((double) fbW / k);
        height = (int) Math.ceil((double) fbH / k);
        picker.visible = minecraft.player != null && minecraft.player.isCreative();
        imageHeight = NORMAL_H;
        super.init();
        // in verticale si centra contando anche le schede sopra il banco, cosi' non escono dallo schermo
        topPos = Math.max(TAB_H + 2, (height - (imageHeight + TAB_H)) / 2 + TAB_H);
        // pannello oggetti (solo creativa), banco e lista: larghezze che si adattano allo spazio libero
        int margin = 6;
        int avail = width - 2 * margin - imageWidth - (picker.visible ? 2 : 1) * GAP;
        if (picker.visible) {
            // prima il pannello oggetti (fino a 7 colonne), poi lo spazio rimasto va alla lista
            picker.setCols(Math.max(4, Math.min(7, (avail - 80 - 20) / 18)));
            list.width = Math.max(80, Math.min(130, avail - picker.width));
            leftPos = (width - (picker.width + GAP + imageWidth + GAP + list.width)) / 2 + picker.width + GAP;
        } else {
            list.width = Math.max(80, Math.min(130, avail));
            leftPos = (width - (imageWidth + list.width + GAP)) / 2;
        }
        buttons.create();

        // Nome della ricetta (facoltativo: se resta vuoto il nome si genera dal risultato)
        String oldName = nameBox != null ? nameBox.getValue() : "";
        nameBox = new EditBox(font, leftPos + 38, topPos + STATUS_Y, 130, 11, Component.translatable("gui.recipebench.name.hint"));
        nameBox.setMaxLength(BenchNet.NAME_MAX);
        nameBox.setHint(Component.translatable("gui.recipebench.name.hint").withStyle(ChatFormatting.DARK_GRAY));
        nameBox.setValue(oldName);
        addRenderableWidget(nameBox);

        if (picker.visible) {
            picker.init();
        }
        buttons.update();
    }

    /** Da coordinate del banco a coordinate dello schermo (per il ritaglio della lista). */
    int sc(int v) {
        return Math.round(v * uiScale);
    }

    // ---------------------------------------------------------------- per i pannelli della schermata

    int left() {
        return leftPos;
    }

    int top() {
        return topPos;
    }

    int panelWidth() {
        return imageWidth;
    }

    int panelHeight() {
        return imageHeight;
    }

    void addWidget(AbstractWidget widget) {
        addRenderableWidget(widget);
    }

    // ---------------------------------------------------------------- nome della ricetta

    void saveNow() {
        Platform.INSTANCE.sendToServer(new BenchNet.ActionPayload(BenchNet.ACTION_SAVE, 0, nameBox.getValue()));
        nameBox.setFocused(false);
    }

    /** Nome della ricetta salvata aperta ora nel banco, o null se e' una ricetta nuova. */
    String currentName() {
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
            nameBox.setValue(name == null ? "" : RecipeNames.displayName(name));
            nameBox.moveCursorToStart(); // mostra l'inizio del nome, non la fine
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        buttons.tickHeld();
        buttons.update();
        syncName();
    }

    // ---------------------------------------------------------------- disegno

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        if (picker.visible) {
            picker.render(g, mouseX, mouseY);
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
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, TEXT, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);

        int mode = menu.data(D_MODE);
        if (mode == MODE_COOK) {
            g.drawString(font, Component.translatable("gui.recipebench.works_in"), 8, 42, TEXT, false);
            g.drawString(font, Component.translatable("gui.recipebench.xp", String.format("%.1f", menu.data(D_XP) / 10f)), 8, 86, TEXT, false);
            g.drawString(font, Component.translatable("gui.recipebench.time", menu.data(D_TIME)), 8, 100, TEXT, false);
        } else if (mode == MODE_ANVIL) {
            if (menu.data(D_SUB) == SUB_RECIPE) {
                g.drawString(font, Component.translatable("gui.recipebench.material_count", menu.anvil.getItem(1).getCount()), 8, 64, TEXT, false);
                g.drawString(font, Component.translatable("gui.recipebench.cost", menu.data(D_COST)), 8, 79, TEXT, false);
            } else {
                g.drawString(font, Component.translatable("gui.recipebench.repair", menu.data(D_PCT)), 8, 64, TEXT, false);
                g.drawString(font, Component.translatable("gui.recipebench.cost_per_piece", menu.data(D_COST)), 8, 79, TEXT, false);
            }
        }

        // riga di stato: dice chiaramente se stai creando una ricetta nuova o modificandone una salvata
        boolean editing = menu.data(D_INDEX) >= 0;
        Component status = editing
                ? Component.translatable("gui.recipebench.status.editing").withStyle(ChatFormatting.DARK_BLUE)
                : Component.translatable("gui.recipebench.status.new");
        g.drawString(font, status, 8, BAR_Y + 2, TEXT, false);
        g.drawString(font, Component.translatable("gui.recipebench.name.label"), 8, STATUS_Y + 2, TEXT, false);

        for (int i = 0; i < TABS.length; i++) {
            Component label = Component.translatable("gui.recipebench.tab." + TABS[i]);
            int color = i == mode ? TEXT : 0xE0E0E0;
            g.drawString(font, label, i * (TAB_W + 1) + (TAB_W - font.width(label)) / 2, -TAB_H + 7, color, i != mode);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.pose().pushPose();
        g.pose().scale(uiScale, uiScale, 1);
        mouseX = (int) (mouseX / uiScale);
        mouseY = (int) (mouseY / uiScale);
        // in 1.20.1 lo sfondo scuro non viene disegnato automaticamente
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        // "#" arancione sugli ingredienti che accettano un intero gruppo di oggetti
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        for (int i = 0; i < GHOSTS; i++) {
            Slot slot = menu.slots.get(i);
            if (slot.isActive() && slot.hasItem() && GhostTags.getTag(slot.getItem()) != null) {
                g.drawString(font, "#", leftPos + slot.x, topPos + slot.y - 1, 0xFFFFAA00, true);
            }
        }
        g.pose().popPose();
        String fullName = list.render(g, mouseX, mouseY);
        renderTooltip(g, mouseX, mouseY);
        ItemStack pickerItem = picker.itemAt(mouseX, mouseY);
        if (pickerItem != null && menu.getCarried().isEmpty()) {
            g.renderTooltip(font, pickerItem, mouseX, mouseY);
        }
        if (fullName != null) {
            g.renderTooltip(font, Component.literal(fullName), mouseX, mouseY);
        }
        g.pose().popPose();
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int x, int y) {
        if (hoveredSlot instanceof GhostSlot ghost) {
            // caselle del banco: nessun suggerimento; se c'e' un oggetto, solo il suo nome (e il gruppo scelto)
            if (menu.getCarried().isEmpty() && ghost.isActive() && ghost.hasItem()) {
                List<Component> lines = new ArrayList<>(getTooltipFromContainerItem(ghost.getItem()));
                ResourceLocation tag = GhostTags.getTag(ghost.getItem());
                if (tag != null) {
                    lines.add(Component.translatable("gui.recipebench.hint.tag_active", "#" + tag).withStyle(ChatFormatting.GOLD));
                }
                g.renderComponentTooltip(font, lines, x, y);
            }
            return;
        }
        super.renderTooltip(g, x, y);
    }

    // ---------------------------------------------------------------- mouse

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        mouseX /= uiScale;
        mouseY /= uiScale;
        dragX /= uiScale;
        dragY /= uiScale;
        if (list.draggingBar) {
            list.dragBarTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        mouseX /= uiScale;
        mouseY /= uiScale;
        list.draggingBar = false;
        buttons.release();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        mouseX /= uiScale;
        mouseY /= uiScale;
        if (list.contains(mouseX, mouseY)) {
            list.scroll(scrollY);
            return true;
        }
        if (picker.contains(mouseX, mouseY)) {
            picker.scroll(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollY);
    }

    // ---------------------------------------------------------------- tastiera (campo nome)

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        EditBox box = nameBox != null && nameBox.isFocused() ? nameBox
                : picker.searchBox != null && picker.searchBox.isFocused() ? picker.searchBox : null;
        if (box != null) {
            boolean enter = keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER;
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || (enter && box == picker.searchBox)) {
                box.setFocused(false);
                setFocused(null);
                return true;
            }
            if (enter) {
                saveNow();
                return true;
            }
            box.keyPressed(keyCode, scanCode, modifiers);
            return true; // cosi' scrivendo "e" non si chiude il banco
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX /= uiScale;
        mouseY /= uiScale;
        if (nameBox != null && !nameBox.isMouseOver(mouseX, mouseY)) {
            nameBox.setFocused(false);
        }
        if (picker.searchBox != null && !picker.searchBox.isMouseOver(mouseX, mouseY)) {
            picker.searchBox.setFocused(false);
        }
        if (button == 0 && list.click(mouseX, mouseY)) {
            return true;
        }
        if (button == 0 && picker.click(mouseX, mouseY, hasShiftDown())) {
            return true;
        }
        int tab = tabAt(mouseX, mouseY);
        if (button == 0 && tab >= 0) {
            if (tab != menu.data(D_MODE)) {
                buttons.send(B_MODE + tab);
                if (minecraft != null) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                }
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        return tabAt(mouseX, mouseY) < 0 && !list.contains(mouseX, mouseY) && !picker.contains(mouseX, mouseY)
                && super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    private void drawTab(GuiGraphics g, int i, boolean active) {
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
}
