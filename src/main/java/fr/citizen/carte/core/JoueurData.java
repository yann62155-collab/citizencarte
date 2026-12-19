package fr.citizen.carte.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Collection d'un joueur, identifiée par son UUID (fichier joueurs/&lt;uuid&gt;.json). */
public final class JoueurData {
    public String uuid;
    public String nom = "";
    public List<Exemplaire> cartes = new ArrayList<>();
    /** Cartes déjà découvertes au moins une fois (progression du livre). */
    public Set<String> decouvertes = new LinkedHashSet<>();
    /** Booster ouvert mais pas encore récupéré (animation en cours, déconnexion…). */
    public BoosterEnAttente boosterEnAttente;
    /** Boosters achetés à la librairie, en attente de livraison dans l'inventaire. */
    public int boostersALivrer;
    /** Bourse interne (utilisée seulement si Citizen Economy n'est pas utilisé). */
    public long bourse;
    public boolean livreRecu;
    public int boostersOuverts;
    public int cartesVendues;
    public int cartesAchetees;
    public int echanges;

    public static final class BoosterEnAttente {
        public long id;
        public long ouvert;
        public List<Exemplaire> cartes = new ArrayList<>();
    }

    void normaliser() {
        if (cartes == null) cartes = new ArrayList<>();
        cartes.removeIf(e -> e == null || e.carte == null);
        if (decouvertes == null) decouvertes = new LinkedHashSet<>();
        if (nom == null) nom = "";
        if (boosterEnAttente != null && boosterEnAttente.cartes == null) boosterEnAttente = null;
    }

    public Exemplaire trouver(long serie) {
        for (Exemplaire e : cartes) if (e.serie == serie) return e;
        return null;
    }

    public int compter(String carte) {
        int n = 0;
        for (Exemplaire e : cartes) if (e.carte.equals(carte)) n++;
        return n;
    }
}
