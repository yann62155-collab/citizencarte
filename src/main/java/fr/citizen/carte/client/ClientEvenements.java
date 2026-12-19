package fr.citizen.carte.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.citizen.carte.mc.CitizenCarte;
import fr.citizen.carte.reseau.Reseau;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

/** Événements côté client : touche du deck et nettoyage à la déconnexion. */
public final class ClientEvenements {
    private ClientEvenements() { }

    public static final KeyMapping TOUCHE_DECK = new KeyMapping("key.citizencarte.deck", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K, "key.categories.citizencarte");

    @EventBusSubscriber(modid = CitizenCarte.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Mod {
        private Mod() { }

        @SubscribeEvent
        public static void touches(RegisterKeyMappingsEvent e) {
            e.register(TOUCHE_DECK);
        }
    }

    @EventBusSubscriber(modid = CitizenCarte.MODID, value = Dist.CLIENT)
    public static final class Jeu {
        private Jeu() { }

        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            while (TOUCHE_DECK.consumeClick()) {
                if (mc.player != null && mc.screen == null) Reseau.action("ouvrir", "{\"ecran\":\"deck\"}");
            }
        }

        @SubscribeEvent
        public static void deconnexion(ClientPlayerNetworkEvent.LoggingOut e) {
            Donnees.vider();
            Illustrations.vider();
        }
    }
}
