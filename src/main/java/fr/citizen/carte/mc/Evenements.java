package fr.citizen.carte.mc;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Événements serveur (bus NeoForge). */
public final class Evenements {
    private Evenements() { }

    @SubscribeEvent
    public static void commandes(RegisterCommandsEvent e) {
        Commandes.enregistrer(e.getDispatcher());
    }

    @SubscribeEvent
    public static void demarrage(ServerStartingEvent e) {
        Serveur.demarrer(e.getServer());
    }

    @SubscribeEvent
    public static void demarre(ServerStartedEvent e) {
        Serveur.choisirMonnaie();
        Serveur.reprendre();
    }

    @SubscribeEvent
    public static void arret(ServerStoppingEvent e) {
        Serveur.arreter();
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        Serveur.tick();
    }

    @SubscribeEvent
    public static void connexion(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) Serveur.connexion(sp);
    }

    @SubscribeEvent
    public static void deconnexion(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) Serveur.deconnexion(sp);
    }
}
