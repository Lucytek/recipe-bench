package dev.recipebench.client;

import dev.recipebench.network.BenchNet;
import dev.recipebench.platform.Platform;
import dev.recipebench.recipe.RecipeNames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;

import static dev.recipebench.client.BenchGraphics.*;

/** Lista delle ricette salvate, a destra del banco. */
final class RecipeList {
    private static final int TOP = 17, HEADER_H = 12, ROW_H = 18;
    private static final String[] KIND_LABELS = {"crafting", "cooking", "anvil_repair", "anvil"};

    private record Row(int kind, BenchNet.Entry entry) {
    }

    private final RecipeBenchScreen screen;
    private final Minecraft minecraft = Minecraft.getInstance();
    private final Font font = minecraft.font;

    int width = 100;
    boolean draggingBar;
    private int scroll;

    RecipeList(RecipeBenchScreen screen) {
        this.screen = screen;
    }

    /** Righe della lista: un titolo per ogni tipo di ricetta, poi le sue ricette. */
    private List<Row> rows() {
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

    private int left() {
        return screen.left() + screen.panelWidth() + RecipeBenchScreen.GAP;
    }

    private int viewTop() {
        return screen.top() + TOP;
    }

    private int viewBottom() {
        return screen.top() + screen.panelHeight() - 5;
    }

    boolean contains(double mx, double my) {
        return mx >= left() && mx < left() + width && my >= screen.top() && my < screen.top() + screen.panelHeight();
    }

    private int contentHeight(List<Row> rows) {
        int h = 0;
        for (Row r : rows) {
            h += r.entry() == null ? HEADER_H : ROW_H;
        }
        return h;
    }

    private void clampScroll(List<Row> rows) {
        int max = Math.max(0, contentHeight(rows) - (viewBottom() - viewTop()));
        scroll = Math.max(0, Math.min(max, scroll));
    }

    void scroll(double amount) {
        scroll -= (int) Math.round(amount * ROW_H);
        clampScroll(rows());
    }

    /** Disegna la lista; restituisce il nome completo se il mouse e' sopra un nome accorciato. */
    String render(GuiGraphicsExtractor g, int mx, int my) {
        int x = left(), w = width;
        panel(g, x, screen.top(), w, screen.panelHeight());
        g.text(font, Component.translatable("gui.recipebench.list.title"), x + 7, screen.top() + 6, TEXT, false);

        List<Row> rows = rows();
        if (rows.isEmpty()) {
            g.textWithWordWrap(font, Component.translatable("gui.recipebench.list.empty"), x + 7, viewTop() + 2, w - 14, 0xFF707070, false);
            return null;
        }
        clampScroll(rows);
        int top = viewTop(), bottom = viewBottom();
        String selected = screen.currentName();
        int selectedKind = screen.getMenu().kind().ordinal();
        String hoveredFull = null;

        // il ritaglio segue da solo la scala del banco (viene trasformato con la posa corrente)
        g.enableScissor(x + 3, top, x + w - 3, bottom);
        int y = top - scroll;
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
                    String full = RecipeNames.displayName(e.name());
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
        int content = contentHeight(rows), view = bottom - top;
        if (content > view) {
            int barH = Math.max(12, view * view / content);
            int barY = top + (view - barH) * scroll / (content - view);
            g.fill(x + w - 5, top, x + w - 3, bottom, 0xFF8B8B8B);
            g.fill(x + w - 5, barY, x + w - 3, barY + barH, 0xFF555555);
        }
        return hoveredFull;
    }

    /** Sposta la lista in modo che la barra segua il mouse. */
    void dragBarTo(double my) {
        List<Row> rows = rows();
        int content = contentHeight(rows), view = viewBottom() - viewTop();
        if (content <= view) {
            return;
        }
        int barH = Math.max(12, view * view / content);
        double t = (my - viewTop() - barH / 2.0) / Math.max(1, view - barH);
        scroll = (int) Math.round(t * (content - view));
        clampScroll(rows);
    }

    /** Clic sulla lista: apre la ricetta, oppure prende la barra di scorrimento. */
    boolean click(double mx, double my) {
        if (!contains(mx, my) || my < viewTop() || my >= viewBottom()) {
            return false;
        }
        int content = contentHeight(rows()), view = viewBottom() - viewTop();
        if (content > view && mx >= left() + width - 7) {
            draggingBar = true;
            dragBarTo(my);
            return true;
        }
        int y = viewTop() - scroll;
        for (Row r : rows()) {
            int h = r.entry() == null ? HEADER_H : ROW_H;
            if (my >= y && my < y + h) {
                if (r.entry() != null) {
                    Platform.INSTANCE.sendToServer(new BenchNet.ActionPayload(BenchNet.ACTION_SELECT, r.kind(), r.entry().name()));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                }
                return true;
            }
            y += h;
        }
        return true;
    }
}
