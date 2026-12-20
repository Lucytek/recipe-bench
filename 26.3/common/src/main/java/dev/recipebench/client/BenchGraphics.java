package dev.recipebench.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Primitive grafiche in stile Minecraft, usate da tutte le parti della schermata. */
final class BenchGraphics {
    // dalla 1.21.6 i colori del testo devono avere anche l'opacita' (0xFF......)
    static final int TEXT = 0xFF404040;

    private BenchGraphics() {
    }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, 0xFF000000);
        g.fill(x, y + 1, x + w, y + h - 1, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC6C6C6);
        g.fill(x + 1, y + 1, x + w - 3, y + 3, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + 3, y + h - 3, 0xFFFFFFFF);
        g.fill(x + 3, y + h - 3, x + w - 1, y + h - 1, 0xFF555555);
        g.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, 0xFF555555);
    }

    static void slotFrame(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        g.fill(x, y, x + 17, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + 17, 0xFF373737);
        g.fill(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
    }

    static void arrow(GuiGraphicsExtractor g, int x, int y) {
        int c = 0xFF8B8B8B;
        g.fill(x, y + 6, x + 15, y + 10, c);
        for (int i = 0; i < 8; i++) {
            g.fill(x + 15 + i, y + i, x + 16 + i, y + 16 - i, c);
        }
    }

    static void plus(GuiGraphicsExtractor g, int x, int y) {
        int c = 0xFF8B8B8B;
        g.fill(x, y + 3, x + 10, y + 7, c);
        g.fill(x + 3, y, x + 7, y + 10, c);
    }
}
