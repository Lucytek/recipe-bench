package dev.recipebench.forge;

import dev.recipebench.RecipeBench;
import dev.recipebench.network.BenchNet;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** Canale di rete della mod su Forge: un unico SimpleChannel con i tre messaggi. */
public final class ForgeNet {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            RecipeBench.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private ForgeNet() {
    }

    public static void register() {
        CHANNEL.messageBuilder(BenchNet.ActionPayload.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BenchNet.ActionPayload::write)
                .decoder(BenchNet.ActionPayload::read)
                .consumerMainThread((payload, ctx) -> BenchNet.handleAction(payload, ctx.get().getSender()))
                .add();
        CHANNEL.messageBuilder(BenchNet.PickPayload.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BenchNet.PickPayload::write)
                .decoder(BenchNet.PickPayload::read)
                .consumerMainThread((payload, ctx) -> BenchNet.handlePick(payload, ctx.get().getSender()))
                .add();
        CHANNEL.messageBuilder(BenchNet.ListPayload.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BenchNet.ListPayload::write)
                .decoder(BenchNet.ListPayload::read)
                .consumerMainThread((payload, ctx) -> BenchNet.handleList(payload))
                .add();
    }
}
