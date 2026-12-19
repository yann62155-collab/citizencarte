package fr.citizen.carte.reseau;

import fr.citizen.carte.mc.CitizenCarte;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Serveur → client : données de cartes (type + JSON). */
public record MessageS2C(String genre, String json) implements CustomPacketPayload {

    public static final Type<MessageS2C> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CitizenCarte.MODID, "message"));

    public static final StreamCodec<ByteBuf, MessageS2C> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), MessageS2C::genre,
            ByteBufCodecs.stringUtf8(900_000), MessageS2C::json,
            MessageS2C::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void traiter(MessageS2C p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> fr.citizen.carte.client.ClientReseau.message(p.genre(), p.json()));
    }
}
