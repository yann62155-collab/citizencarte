package fr.citizen.carte.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** Données partagées (global.json) : stock de la librairie, compteurs, statistiques, opérations en cours. */
public final class EtatGlobal {
    public long prochaineSerie = 1;
    public long prochaineVersion = 1;
    public long prochaineTransaction = 1;
    public long prochainId = 1;
    /** Stock centralisé de la librairie. */
    public List<Exemplaire> stock = new ArrayList<>();
    public List<OperationEnAttente> operations = new ArrayList<>();
    /** Identifiants de mouvements déjà appliqués à la bourse interne (idempotence). */
    public LinkedHashSet<String> txBourse = new LinkedHashSet<>();
    public Stats stats = new Stats();
    /** Cartes de base déjà proposées une fois (une carte supprimée par l'admin n'est pas recréée). */
    public LinkedHashSet<String> defautsConnus = new LinkedHashSet<>();
    /** Cartes du catalogue en ligne déjà ajoutées une fois (une carte supprimée par l'admin n'est pas recréée). */
    public LinkedHashSet<String> distantsConnus = new LinkedHashSet<>();
    /** Version de chaque carte du catalogue en ligne déjà appliquée sur ce serveur. */
    public Map<String, Integer> distantsVersions = new HashMap<>();

    public static final class Stats {
        public long boostersOuverts;
        public Map<String, Long> parRarete = new HashMap<>();
        public Map<String, Long> parCarte = new HashMap<>();
        public long ventesLibrairie;
        public long achatsLibrairie;
        public long montantRachats;
        public long montantVentes;
        public long echanges;
        public long boostersVendus;
    }

    void normaliser() {
        if (stock == null) stock = new ArrayList<>();
        stock.removeIf(e -> e == null || e.carte == null);
        if (operations == null) operations = new ArrayList<>();
        if (txBourse == null) txBourse = new LinkedHashSet<>();
        if (stats == null) stats = new Stats();
        if (defautsConnus == null) defautsConnus = new LinkedHashSet<>();
        if (distantsConnus == null) distantsConnus = new LinkedHashSet<>();
        if (distantsVersions == null) distantsVersions = new HashMap<>();
        if (stats.parRarete == null) stats.parRarete = new HashMap<>();
        if (stats.parCarte == null) stats.parCarte = new HashMap<>();
    }
}
