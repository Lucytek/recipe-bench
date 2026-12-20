package dev.recipebench.client;

import dev.recipebench.network.BenchNet;
import dev.recipebench.platform.Platform;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.recipebench.client.BenchGraphics.*;

/** Pannello degli oggetti a sinistra del banco (solo in creativa): schede, ricerca e griglia. */
final class ItemPicker {
    private static final int GRID_TOP = 34;

    private final RecipeBenchScreen screen;
    private final Minecraft minecraft = Minecraft.getInstance();
    private final Font font = minecraft.font;

    boolean visible;
    int width;
    EditBox searchBox;
    private int cols = 9, tabIndex, scroll;
    private List<CreativeModeTab> tabs = List.of();
    private List<ItemStack> items = List.of();

    ItemPicker(RecipeBenchScreen screen) {
        this.screen = screen;
    }

    void setCols(int cols) {
        this.cols = cols;
        width = cols * 18 + 20;
    }

    void init() {
        // le stesse schede dell'inventario del creativo, comprese quelle aggiunte dalle altre mod
        CreativeModeTabs.tryRebuildTabContents(minecraft.player.connection.enabledFeatures(),
                minecraft.player.canUseGameMasterBlocks() && minecraft.options.operatorItemsTab().get(),
                minecraft.level.registryAccess());
        tabs = CreativeModeTabs.tabs().stream()
                .filter(t -> t.getType() == CreativeModeTab.Type.CATEGORY && t.shouldDisplay())
                .toList();
        if (tabIndex >= tabs.size()) {
            tabIndex = 0;
        }
        int x = left();
        screen.addWidget(Button.builder(Component.literal("<"), b -> changeTab(-1))
                .bounds(x + 6, screen.top() + 5, 12, 12).build());
        screen.addWidget(Button.builder(Component.literal(">"), b -> changeTab(1))
                .bounds(x + width - 18, screen.top() + 5, 12, 12).build());
        String oldSearch = searchBox != null ? searchBox.getValue() : "";
        searchBox = new EditBox(font, x + 7, screen.top() + 20, width - 14, 11, Component.translatable("gui.recipebench.search"));
        searchBox.setHint(Component.translatable("gui.recipebench.search").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setValue(oldSearch);
        searchBox.setResponder(s -> {
            scroll = 0;
            refresh();
        });
        screen.addWidget(searchBox);
        refresh();
    }

    private int left() {
        return screen.left() - RecipeBenchScreen.GAP - width;
    }

    private int rows() {
        return (screen.panelHeight() - GRID_TOP - 6) / 18;
    }

    private void changeTab(int dir) {
        if (tabs.isEmpty()) {
            return;
        }
        tabIndex = Math.floorMod(tabIndex + dir, tabs.size());
        scroll = 0;
        if (!searchBox.getValue().isEmpty()) {
            searchBox.setValue(""); // ricarica anche la lista
        } else {
            refresh();
        }
    }

    /** Oggetti da mostrare: quelli della scheda scelta, oppure i risultati della ricerca ("@mod" cerca per mod). */
    private void refresh() {
        String q = searchBox == null ? "" : searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty()) {
            List<ItemStack> found = new ArrayList<>();
            for (ItemStack s : CreativeModeTabs.searchTab().getDisplayItems()) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(s.getItem());
                boolean match = q.startsWith("@")
                        ? id.getNamespace().contains(q.substring(1))
                        : s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q) || id.toString().contains(q);
                if (match) {
                    found.add(s);
                }
            }
            items = found;
        } else if (!tabs.isEmpty()) {
            items = new ArrayList<>(tabs.get(tabIndex).getDisplayItems());
        } else {
            items = List.of();
        }
        clampScroll();
    }

    private void clampScroll() {
        int totalRows = (items.size() + cols - 1) / cols;
        scroll = Math.max(0, Math.min(Math.max(0, totalRows - rows()), scroll));
    }

    void scroll(double amount) {
        scroll -= (int) Math.signum(amount);
        clampScroll();
    }

    boolean contains(double mx, double my) {
        return visible && mx >= left() && mx < left() + width && my >= screen.top() && my < screen.top() + screen.panelHeight();
    }

    /** Indice della casella del pannello sotto il mouse (anche vuota), o -1 se fuori dalla griglia. */
    private int cellAt(double mx, double my) {
        if (!visible) {
            return -1;
        }
        int gx = left() + 7, gy = screen.top() + GRID_TOP;
        int col = (int) Math.floor((mx - gx) / 18), row = (int) Math.floor((my - gy) / 18);
        if (mx < gx || my < gy || col < 0 || col >= cols || row < 0 || row >= rows()) {
            return -1;
        }
        return (scroll + row) * cols + col;
    }

    /** L'oggetto sotto il mouse, o null. */
    ItemStack itemAt(double mx, double my) {
        int cell = cellAt(mx, my);
        return cell >= 0 && cell < items.size() ? items.get(cell) : null;
    }

    void render(GuiGraphics g, int mx, int my) {
        int x = left();
        panel(g, x, screen.top(), width, screen.panelHeight());
        if (!tabs.isEmpty()) {
            CreativeModeTab tab = tabs.get(tabIndex);
            int maxW = width - 60;
            String name = tab.getDisplayName().getString();
            if (font.width(name) > maxW) {
                name = font.plainSubstrByWidth(name, maxW - font.width("...")) + "...";
            }
            int textW = font.width(name);
            int startX = x + (width - (textW + 18)) / 2;
            g.renderItem(tab.getIconItem(), startX, screen.top() + 3);
            g.drawString(font, name, startX + 18, screen.top() + 7, TEXT, false);
        }
        int gx = x + 7, gy = screen.top() + GRID_TOP;
        int hovered = cellAt(mx, my);
        for (int r = 0; r < rows(); r++) {
            for (int c = 0; c < cols; c++) {
                int sx = gx + c * 18, sy = gy + r * 18;
                slotFrame(g, sx - 1, sy - 1);
                int i = (scroll + r) * cols + c;
                if (i < items.size()) {
                    g.renderItem(items.get(i), sx, sy);
                }
                if (i == hovered) {
                    g.fill(sx, sy, sx + 16, sy + 16, 0x80FFFFFF);
                }
            }
        }
        // barra di scorrimento
        int totalRows = (items.size() + cols - 1) / cols, rows = rows();
        if (totalRows > rows) {
            int top = gy - 1, h = rows * 18;
            int barH = Math.max(10, h * rows / totalRows);
            int barY = top + (h - barH) * scroll / (totalRows - rows);
            int bx = x + width - 9;
            g.fill(bx, top, bx + 3, top + h, 0xFF8B8B8B);
            g.fill(bx, barY, bx + 3, barY + barH, 0xFF555555);
        }
    }

    boolean click(double mx, double my, boolean shift) {
        int cell = cellAt(mx, my);
        if (cell < 0) {
            return false;
        }
        if (!screen.getMenu().getCarried().isEmpty()) {
            // come nel creativo: cliccando il pannello con un oggetto in mano, l'oggetto sparisce
            Platform.INSTANCE.sendToServer(new BenchNet.PickPayload(ItemStack.EMPTY, false));
        } else if (cell < items.size()) {
            Platform.INSTANCE.sendToServer(new BenchNet.PickPayload(items.get(cell), shift));
        }
        return true;
    }
}
