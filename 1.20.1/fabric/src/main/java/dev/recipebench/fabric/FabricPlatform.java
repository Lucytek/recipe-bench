package dev.recipebench.fabric;

import dev.recipebench.network.BenchNet;
import dev.recipebench.platform.Platform;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.recipe.v1.ingredient.DefaultCustomIngredients;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;

public class FabricPlatform implements Platform {
    @Override
    public Ingredient nbtIngredient(Item item, CompoundTag nbt) {
        return DefaultCustomIngredients.nbt(Ingredient.of(item), nbt, false);
    }

    @Override
    public void sendToServer(BenchNet.Payload payload) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        payload.write(buf);
        ClientPlayNetworking.send(payload.id(), buf);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, BenchNet.Payload payload) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        payload.write(buf);
        ServerPlayNetworking.send(player, payload.id(), buf);
    }
}
