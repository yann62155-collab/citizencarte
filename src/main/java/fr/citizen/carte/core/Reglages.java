package fr.citizen.carte.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Réglages du système de cartes (config/citizencarte/reglages.json), modifiables à chaud par les administrateurs.
 */
public final class Reglages {

    // ------------------------------------------------------------------ probabilités des boosters (en %)
    public double tauxEpique = 5;
    public double tauxRare = 15;
    public double tauxClassique = 70;
    /** Les 10 % restants, à attribuer par l'administrateur. */
    public double tauxReste = 10;
    /** Rareté qui reçoit le taux restant : CLASSIQUE, RARE, EPIQUE ou AUCUNE (les taux sont alors normalisés). */
    public String resteAttribueA = "CLASSIQUE";

    // ------------------------------------------------------------------ prix par défaut par rareté
    public long rachatClassique = 10;
    public long rachatRare = 40;
    public long rachatEpique = 150;
    public long reventeClassique = 25;
    public long reventeRare = 90;
    public long reventeEpique = 350;

    // ------------------------------------------------------------------ librairie
    /** La librairie peut vendre une carte qu'elle n'a pas en stock (création d'un nouvel exemplaire). */
    public boolean stockIllimite = false;
    /** La librairie rachète les cartes. */
    public boolean rachatActif = true;
    /** Prix d'un booster à la librairie (0 = boosters non vendus). */
    public long prixBooster = 0;
    /** true : librairie accessible partout (bouton du deck) ; false : seulement au présentoir de la librairie. */
    public boolean librairieAccesLibre = true;

    // ------------------------------------------------------------------ monnaie
    public String nomMonnaie = "Seigniorage";
    public String nomMonnaiePluriel = "Seigniorages";
    /** AUTO (Citizen Economy si présent, sinon bourse interne), CITIZEN_ECONOMY ou INTERNE. */
    public String modeMonnaie = "AUTO";

    // ------------------------------------------------------------------ échanges
    public int dureeEchangeSecondes = 300;
    public int maxPropositionsParJoueur = 5;
    public int maxCartesParEchange = 20;

    // ------------------------------------------------------------------ catalogue en ligne
    /** Ajoute automatiquement, sans redémarrage, les nouvelles cartes publiées en ligne. */
    public boolean catalogueEnLigne = true;
    /** Adresse du fichier cartes.json du catalogue en ligne (les illustrations sont dans le dossier illustrations/ à côté). */
    public String catalogueEnLigneUrl = "https://raw.githubusercontent.com/yann62155-collab/citizencarte/main/catalogue/cartes.json";
    /** Fréquence de vérification, en minutes. */
    public int catalogueEnLigneMinutes = 5;

    // ------------------------------------------------------------------ divers
    /** Donne automatiquement le livre de collection à la première connexion. */
    public boolean donnerLivreConnexion = true;
    /** Pseudos (ou UUID) administrateurs des cartes en plus des opérateurs du serveur. */
    public List<String> administrateurs = new ArrayList<>();

    public long rachatDefaut(Rarete r) {
        return switch (r) {
            case CLASSIQUE -> rachatClassique;
            case RARE -> rachatRare;
            case EPIQUE -> rachatEpique;
        };
    }

    public long reventeDefaut(Rarete r) {
        return switch (r) {
            case CLASSIQUE -> reventeClassique;
            case RARE -> reventeRare;
            case EPIQUE -> reventeEpique;
        };
    }

    /** Poids effectifs de chaque rareté (taux + reste éventuel). */
    public Map<Rarete, Double> poidsRaretes() {
        Map<Rarete, Double> m = new EnumMap<>(Rarete.class);
        m.put(Rarete.EPIQUE, Math.max(0, tauxEpique));
        m.put(Rarete.RARE, Math.max(0, tauxRare));
        m.put(Rarete.CLASSIQUE, Math.max(0, tauxClassique));
        Rarete r = Rarete.depuis(resteAttribueA);
        if (r != null) m.merge(r, Math.max(0, tauxReste), Double::sum);
        return m;
    }

    /** Probabilités finales en % (somme = 100), pour l'affichage. */
    public Map<Rarete, Double> probabilitesFinales() {
        Map<Rarete, Double> p = poidsRaretes();
        double total = p.values().stream().mapToDouble(Double::doubleValue).sum();
        Map<Rarete, Double> out = new EnumMap<>(Rarete.class);
        for (Rarete r : Rarete.values()) out.put(r, total <= 0 ? 0 : p.get(r) * 100.0 / total);
        return out;
    }

    public String nomMonnaie(long montant) {
        return Math.abs(montant) > 1 ? nomMonnaiePluriel : nomMonnaie;
    }

    /** Vérifie et borne les valeurs ; renvoie un message d'erreur ou null. */
    public String valider() {
        double[] taux = {tauxEpique, tauxRare, tauxClassique, tauxReste};
        for (double t : taux) if (Double.isNaN(t) || t < 0 || t > 100) return "Chaque taux doit être compris entre 0 et 100.";
        if (resteAttribueA == null) resteAttribueA = "AUCUNE";
        resteAttribueA = resteAttribueA.trim().toUpperCase(java.util.Locale.ROOT);
        if (Rarete.depuis(resteAttribueA) == null && !resteAttribueA.equals("AUCUNE"))
            return "Le taux restant doit être attribué à CLASSIQUE, RARE, EPIQUE ou AUCUNE.";
        if (poidsRaretes().values().stream().mapToDouble(Double::doubleValue).sum() <= 0) return "La somme des taux doit être positive.";
        long[] prix = {rachatClassique, rachatRare, rachatEpique, reventeClassique, reventeRare, reventeEpique, prixBooster};
        for (long p : prix) if (p < 0 || p > 1_000_000_000L) return "Prix invalide (0 à 1 000 000 000).";
        if (modeMonnaie == null) modeMonnaie = "AUTO";
        modeMonnaie = modeMonnaie.trim().toUpperCase(java.util.Locale.ROOT);
        if (!List.of("AUTO", "CITIZEN_ECONOMY", "INTERNE").contains(modeMonnaie)) return "Mode de monnaie : AUTO, CITIZEN_ECONOMY ou INTERNE.";
        if (nomMonnaie == null || nomMonnaie.isBlank()) nomMonnaie = "Seigniorage";
        if (nomMonnaiePluriel == null || nomMonnaiePluriel.isBlank()) nomMonnaiePluriel = nomMonnaie;
        dureeEchangeSecondes = Math.max(30, Math.min(dureeEchangeSecondes, 86_400));
        maxPropositionsParJoueur = Math.max(1, Math.min(maxPropositionsParJoueur, 50));
        maxCartesParEchange = Math.max(1, Math.min(maxCartesParEchange, 200));
        if (administrateurs == null) administrateurs = new ArrayList<>();
        catalogueEnLigneMinutes = Math.max(1, Math.min(catalogueEnLigneMinutes, 1440));
        if (catalogueEnLigneUrl == null) catalogueEnLigneUrl = "";
        catalogueEnLigneUrl = catalogueEnLigneUrl.trim();
        if (catalogueEnLigne && !catalogueEnLigneUrl.startsWith("https://")) return "L'adresse du catalogue en ligne doit commencer par https://";
        return null;
    }
}
