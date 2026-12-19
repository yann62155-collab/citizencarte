package fr.citizen.carte.client;

import fr.citizen.carte.core.Proposition;
import fr.citizen.carte.core.Rarete;
import fr.citizen.carte.core.Transaction;
import fr.citizen.carte.core.Vues;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** État client, tenu à jour par le serveur : les écrans le relisent à chaque image (mise à jour automatique). */
public final class Donnees {
    private Donnees() { }

    public static Vues.Catalogue catalogue = new Vues.Catalogue();
    public static final Map<String, Vues.Carte> cartes = new LinkedHashMap<>();
    /** Personnages dans l'ordre du livre ; chaque ligne = [classique, rare, épique] (null si absent). */
    public static final List<Vues.Carte[]> lignes = new ArrayList<>();
    public static Vues.Collection collection = new Vues.Collection();
    public static Vues.Librairie librairie = new Vues.Librairie();
    public static List<Proposition> recues = new ArrayList<>();
    public static List<Proposition> envoyees = new ArrayList<>();
    public static List<Vues.JoueurEnLigne> joueurs = new ArrayList<>();
    public static Vues.DeckAutre deckAutre;
    public static Vues.Admin admin;
    public static List<Transaction> transactions = new ArrayList<>();
    public static List<Transaction> transactionsAdmin = new ArrayList<>();
    public static long solde = -1;
    /** Fiches complètes reçues avec un booster (cartes pas encore dans le catalogue du joueur). */
    public static final Map<String, Vues.Carte> fiches = new LinkedHashMap<>();

    public static String notif = "";
    public static boolean notifErreur;
    public static long notifTemps;

    public static void definirCatalogue(Vues.Catalogue c) {
        catalogue = c;
        cartes.clear();
        lignes.clear();
        Map<String, Vues.Carte[]> parPerso = new LinkedHashMap<>();
        for (Vues.Carte v : c.cartes) {
            cartes.put(v.id, v);
            Rarete r = Rarete.depuis(v.rarete);
            if (r == null) continue;
            Vues.Carte[] ligne = parPerso.computeIfAbsent(v.personnage, k -> new Vues.Carte[3]);
            if (ligne[r.ordinal()] == null) ligne[r.ordinal()] = v;
            else parPerso.computeIfAbsent(v.personnage + "#" + v.id, k -> new Vues.Carte[3])[r.ordinal()] = v;
        }
        lignes.addAll(parPerso.values());
        for (Vues.Carte v : c.cartes) if (!v.masque) fiches.remove(v.id);
    }

    public static void vider() {
        catalogue = new Vues.Catalogue();
        cartes.clear();
        lignes.clear();
        collection = new Vues.Collection();
        librairie = new Vues.Librairie();
        recues = new ArrayList<>();
        envoyees = new ArrayList<>();
        joueurs = new ArrayList<>();
        deckAutre = null;
        admin = null;
        transactions = new ArrayList<>();
        transactionsAdmin = new ArrayList<>();
        solde = -1;
        fiches.clear();
    }

    /** Fiche connue d'une carte (catalogue ou fiche reçue avec un booster). */
    public static Vues.Carte fiche(String id) {
        Vues.Carte c = cartes.get(id);
        if (c != null && !c.masque) return c;
        Vues.Carte f = fiches.get(id);
        return f != null ? f : c;
    }

    public static Rarete rarete(Vues.Carte c) {
        Rarete r = c == null ? null : Rarete.depuis(c.rarete);
        return r == null ? Rarete.CLASSIQUE : r;
    }

    public static int possedes(String carte) {
        List<Long> l = collection.cartes.get(carte);
        return l == null ? 0 : l.size();
    }

    public static int libres(String carte) {
        List<Long> l = collection.cartes.get(carte);
        if (l == null) return 0;
        int n = 0;
        for (long s : l) if (!collection.reserves.contains(s)) n++;
        return n;
    }

    public static int totalExemplaires() {
        int n = 0;
        for (List<Long> l : collection.cartes.values()) n += l.size();
        return n;
    }

    public static String argent(long v) {
        String n = String.format(Locale.FRANCE, "%,d", v).replace('\u202f', ' ').replace('\u00a0', ' ');
        String m = Math.abs(v) > 1 ? catalogue.monnaiePluriel : catalogue.monnaie;
        return n + " " + (m == null ? "Seigniorages" : m);
    }

    public static void notifier(String texte, boolean erreur) {
        notif = texte;
        notifErreur = erreur;
        notifTemps = System.currentTimeMillis();
    }
}
