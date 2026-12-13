package dev.recipebench.fabric.mixin;

import com.google.gson.JsonObject;
import dev.recipebench.recipe.JsonUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Su Fabric 1.20.1 il risultato delle ricette da banco non legge i dati NBT: si aggiunge il campo "nbt"
 * (lo stesso formato che Forge legge da solo), cosi' i risultati con dati (es. pozioni) restano identici.
 * Serve sia alle ricette con forma sia a quelle senza forma (usano lo stesso metodo).
 */
@Mixin(ShapedRecipe.class)
public abstract class ShapedRecipeMixin {
    @Inject(method = "itemStackFromJson", at = @At("RETURN"))
    private static void recipebench$readNbt(JsonObject json, CallbackInfoReturnable<ItemStack> cir) {
        if (json.has("nbt")) {
            cir.getReturnValue().setTag(JsonUtil.nbt(json.get("nbt")));
        }
    }
}
