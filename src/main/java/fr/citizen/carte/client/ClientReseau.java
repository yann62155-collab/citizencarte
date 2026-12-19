package fr.citizen.carte.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import fr.citizen.carte.core.JsonStockage;
import fr.citizen.carte.core.Proposition;
import fr.citizen.carte.core.Transaction;
import fr.citizen.carte.core.Vues;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Map;

/** Réception des messages du serveur. */
public final class ClientReseau {
    private ClientReseau() { }

    private static <T> T lire(String json, Class<T> c) {
        return JsonStockage.GSON.fromJson(json, c);
    }

    public static void message(String type, String json) {
        try {
            switch (type) {
                case "catalogue" -> Donnees.definirCatalogue(lire(json, Vues.Catalogue.class));
                case "collection" -> Donnees.collection = lire(json, Vues.Collection.class);
                case "librairie" -> Donnees.librairie = lire(json, Vues.Librairie.class);
                case "solde" -> Donnees.solde = JsonParser.parseString(json).getAsJsonObject().get("solde").getAsLong();
                case "propositions" -> {
                    Map<String, List<Proposition>> m = JsonStockage.GSON.fromJson(json, new TypeToken<Map<String, List<Proposition>>>() { }.getType());
                    Donnees.recues = m.getOrDefault("recues", List.of());
                    Donnees.envoyees = m.getOrDefault("envoyees", List.of());
                }
                case "joueurs" -> Donnees.joueurs = JsonStockage.GSON.fromJson(json, new TypeToken<List<Vues.JoueurEnLigne>>() { }.getType());
                case "deck_autre" -> Donnees.deckAutre = lire(json, Vues.DeckAutre.class);
                case "admin" -> Donnees.admin = lire(json, Vues.Admin.class);
                case "transactions" -> Donnees.transactions = JsonStockage.GSON.fromJson(json, new TypeToken<List<Transaction>>() { }.getType());
                case "transactions_admin" -> Donnees.transactionsAdmin = JsonStockage.GSON.fromJson(json, new TypeToken<List<Transaction>>() { }.getType());
                case "notif" -> {
                    JsonObject o = JsonParser.parseString(json).getAsJsonObject();
                    Donnees.notifier(o.get("texte").getAsString(), o.get("erreur").getAsBoolean());
                }
                case "booster" -> {
                    BoosterData b = lire(json, BoosterData.class);
                    for (Vues.Carte f : b.fiches) Donnees.fiches.put(f.id, f);
                    Minecraft.getInstance().setScreen(new BoosterScreen(b.cartes));
                }
                case "ouvrir" -> ouvrir(JsonParser.parseString(json).getAsJsonObject().get("ecran").getAsString());
                default -> { }
            }
        } catch (RuntimeException e) {
            fr.citizen.carte.mc.CitizenCarte.LOGGER.warn("Citizen Carte : message {} illisible", type, e);
        }
    }

    public static final class BoosterData {
        public List<Vues.CarteTiree> cartes = List.of();
        public List<Vues.Carte> fiches = List.of();
    }

    public static void ouvrir(String ecran) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof BoosterScreen) return;
        switch (ecran) {
            case "livre" -> mc.setScreen(new LivreScreen());
            case "deck" -> mc.setScreen(new DeckScreen(null));
            case "librairie" -> mc.setScreen(new LibrairieScreen());
            case "echanges" -> mc.setScreen(new EchangeScreen(null));
            case "admin" -> mc.setScreen(new AdminScreen());
            default -> { }
        }
    }
}
