package fr.citizen.carte.reseau;

import fr.citizen.carte.mc.CitizenCarte;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Serveur → client : un morceau d'illustration PNG (clé = empreinte SHA-1). */
public record ImageS2C(String cle, int partie, int total, byte[] donnees) implements CustomPacketPayload {

    public static final int TAILLE_PARTIE = 400_000;

    public static final Type<ImageS2C> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CitizenCarte.MODID, "image"));

    public static final StreamCodec<ByteBuf, ImageS2C> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), ImageS2C::cle,
            ByteBufCodecs.VAR_INT, ImageS2C::partie,
            ByteBufCodecs.VAR_INT, ImageS2C::total,
            ByteBufCodecs.BYTE_ARRAY, ImageS2C::donnees,
            ImageS2C::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void traiter(ImageS2C p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> fr.citizen.carte.client.Illustrations.recevoir(p.cle(), p.partie(), p.total(), p.donnees()));
    }
}
