package fr.citizen.carte.reseau;

import fr.citizen.carte.mc.CitizenCarte;
import fr.citizen.carte.mc.Serveur;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client → serveur : une action du joueur (type + données JSON). Tout est revérifié côté serveur. */
public record ActionC2S(String genre, String json) implements CustomPacketPayload {

    public static final Type<ActionC2S> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CitizenCarte.MODID, "action"));

    public static final StreamCodec<ByteBuf, ActionC2S> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), ActionC2S::genre,
            ByteBufCodecs.stringUtf8(262_144), ActionC2S::json,
            ActionC2S::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void traiter(ActionC2S p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer joueur) Serveur.action(joueur, p.genre(), p.json());
        });
    }
}
