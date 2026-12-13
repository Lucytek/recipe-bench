package dev.recipebench.forge;

import dev.recipebench.network.BenchNet;
import dev.recipebench.platform.Platform;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.crafting.PartialNBTIngredient;
import net.minecraftforge.network.PacketDistributor;

public class ForgePlatform implements Platform {
    @Override
    public Ingredient nbtIngredient(Item item, CompoundTag nbt) {
        return PartialNBTIngredient.of(item, nbt);
    }

    @Override
    public void sendToServer(BenchNet.Payload payload) {
        ForgeNet.CHANNEL.sendToServer(payload);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, BenchNet.Payload payload) {
        ForgeNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), payload);
    }
}
