package dev.recipebench.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
