package dev.recipebench.fabric.mixin;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.recipebench.recipe.JsonUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.SimpleCookingSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Su Fabric 1.20.1 il risultato delle ricette di cottura e' solo un id (sempre 1 oggetto, senza dati).
 * Come fa gia' Forge, si accetta anche un oggetto {"item","count","nbt"}: cosi' la quantita' del risultato scelta nel
 * banco funziona anche su Fabric. I file con il risultato come semplice id restano letti come prima.
 */
@Mixin(SimpleCookingSerializer.class)
public abstract class SimpleCookingSerializerMixin {
    @Unique
    private static final String FROM_JSON =
            "fromJson(Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonObject;)Lnet/minecraft/world/item/crafting/AbstractCookingRecipe;";

    @Redirect(method = FROM_JSON, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/GsonHelper;getAsString(Lcom/google/gson/JsonObject;Ljava/lang/String;)Ljava/lang/String;"))
    private String recipebench$resultId(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if ("result".equals(key) && element != null && element.isJsonObject()) {
            return GsonHelper.getAsString(element.getAsJsonObject(), "item");
        }
        return GsonHelper.getAsString(json, key);
    }

    @Inject(method = FROM_JSON, at = @At("RETURN"))
    private void recipebench$resultData(ResourceLocation id, JsonObject json, CallbackInfoReturnable<AbstractCookingRecipe> cir) {
        JsonElement element = json.get("result");
        if (element != null && element.isJsonObject()) {
            ItemStack wanted = JsonUtil.stackFromJson(element);
            // getResultItem restituisce direttamente l'oggetto interno della ricetta: lo si completa con quantita' e dati
            ItemStack result = cir.getReturnValue().getResultItem(null);
            result.setCount(wanted.getCount());
            result.setTag(wanted.getTag());
        }
    }
}
