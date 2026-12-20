package dev.recipebench.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.function.BooleanSupplier;

/** Interruttore con l'icona di un blocco (i tre forni): da spento e' scurito. */
class IconToggle extends Button {
    private final ItemStack icon;
    private final BooleanSupplier on;

    IconToggle(int x, int y, int w, int h, Component label, ItemStack icon, BooleanSupplier on, OnPress press) {
        super(x, y, w, h, label, press, DEFAULT_NARRATION);
        this.icon = icon;
        this.on = on;
    }

    @Override
    public void renderString(GuiGraphics g, Font font, int color) {
        int cx = getX() + width / 2;
        g.renderItem(icon, cx - 8, getY() + 2);
        if (!on.getAsBoolean()) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 250);
            // scurisce in modo uniforme tutto l'interno del pulsante (niente riquadro attorno all'icona)
            g.fill(getX() + 2, getY() + 2, getX() + width - 2, getY() + height - 2, 0x99404040);
            g.pose().popPose();
        }
        // la scritta va sopra lo strato scuro, cosi' resta leggibile
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.drawCenteredString(font, getMessage(), cx, getY() + height - 9, color);
        g.pose().popPose();
    }
}
