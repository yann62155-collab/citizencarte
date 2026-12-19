package fr.citizen.carte.reseau;

import com.google.gson.Gson;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Reseau {
    private static final Gson GSON = fr.citizen.carte.core.JsonStockage.GSON;

    private Reseau() { }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(ActionC2S.TYPE, ActionC2S.STREAM_CODEC, ActionC2S::traiter);
        r.playToClient(MessageS2C.TYPE, MessageS2C.STREAM_CODEC, MessageS2C::traiter);
        r.playToClient(ImageS2C.TYPE, ImageS2C.STREAM_CODEC, ImageS2C::traiter);
    }

    public static void envoyer(ServerPlayer joueur, String type, Object donnees) {
        PacketDistributor.sendToPlayer(joueur, new MessageS2C(type, donnees instanceof String s ? s : GSON.toJson(donnees)));
    }

    /** Côté client uniquement. */
    public static void action(String type, Object donnees) {
        PacketDistributor.sendToServer(new ActionC2S(type, donnees instanceof String s ? s : GSON.toJson(donnees)));
    }
}
