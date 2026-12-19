package fr.citizen.carte.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Données envoyées aux clients (sérialisées en JSON). Construites côté serveur pour un joueur donné. */
public final class Vues {
    private Vues() { }

    public static final class Carte {
        public String id, personnage, nom, titre, faction, rarete, description, lore;
        /** Clé de l'illustration (empreinte SHA-1 du PNG), vide si inconnue. */
        public String image;
        public long prixRachat, prixRevente;
        public boolean active;
        public int ordre;
        /** Carte jamais découverte : nom, textes et illustration ne sont pas envoyés. */
        public boolean masque;
    }

    public static final class Catalogue {
        public List<Carte> cartes = new ArrayList<>();
        public Map<String, Double> probabilites = new LinkedHashMap<>();
        public String monnaie, monnaiePluriel;
        public long prixBooster;
        public boolean accesLibre, rachatActif, admin;
    }

    public static final class Collection {
        /** carte -> numéros de série possédés. */
        public Map<String, List<Long>> cartes = new LinkedHashMap<>();
        public Set<Long> reserves = new LinkedHashSet<>();
        public Set<String> decouvertes = new LinkedHashSet<>();
        public int boostersOuverts, cartesVendues, cartesAchetees, echanges;
        public boolean boosterEnAttente;
        public long valeur;
    }

    public static final class LigneStock {
        public String carte;
        public int quantite;
        public long prix, rachat;
    }

    public static final class Librairie {
        public List<LigneStock> lignes = new ArrayList<>();
        public boolean illimite, rachatActif;
        public long prixBooster;
    }

    public static final class CarteTiree {
        public long serie;
        public String carte;
    }

    public static final class Booster {
        public List<CarteTiree> cartes = new ArrayList<>();
    }

    public static final class JoueurEnLigne {
        public String uuid, nom;
    }

    /** Deck d'un autre joueur (pour composer un échange) : seulement les exemplaires libres. */
    public static final class DeckAutre {
        public String uuid, nom;
        public Map<String, List<Long>> cartes = new LinkedHashMap<>();
    }

    public static final class Admin {
        public List<CarteDef> cartes = new ArrayList<>();
        public Reglages reglages;
        public EtatGlobal.Stats stats;
        public Map<String, Integer> stock = new LinkedHashMap<>();
        public Map<String, Integer> enCirculation = new LinkedHashMap<>();
        public Map<String, Double> probabilites = new LinkedHashMap<>();
        public String monnaie;
        public int joueurs, operationsEnCours;
        public List<String> illustrations = new ArrayList<>();
    }

    // ------------------------------------------------------------------ construction

    public static Catalogue catalogue(CarteService s, JoueurData j, boolean admin, Function<String, String> empreinte) {
        Catalogue c = new Catalogue();
        Set<String> possedes = new java.util.HashSet<>();
        if (j != null) for (Exemplaire e : j.cartes) possedes.add(e.carte);
        for (CarteDef d : s.catalogue().toutes()) {
            boolean connue = j != null && (j.decouvertes.contains(d.id) || possedes.contains(d.id));
            if (!d.active && !connue && !admin) continue;
            Carte v = new Carte();
            v.id = d.id;
            v.personnage = d.personnage;
            v.rarete = d.rarete.name();
            v.ordre = d.ordre;
            v.active = d.active;
            v.prixRachat = s.prixRachat(d);
            v.prixRevente = s.prixRevente(d);
            if (connue || admin) {
                v.nom = d.nom;
                v.titre = d.titre;
                v.faction = d.faction;
                v.description = d.description;
                v.lore = d.lore;
                v.image = d.image.isEmpty() ? "" : empreinte.apply(d.image);
            } else {
                v.masque = true;
                v.nom = "???";
                v.titre = v.faction = v.description = v.lore = v.image = "";
            }
            c.cartes.add(v);
        }
        s.reglages().probabilitesFinales().forEach((r, p) -> c.probabilites.put(r.name(), p));
        c.monnaie = s.reglages().nomMonnaie;
        c.monnaiePluriel = s.reglages().nomMonnaiePluriel;
        c.prixBooster = s.reglages().prixBooster;
        c.accesLibre = s.reglages().librairieAccesLibre;
        c.rachatActif = s.reglages().rachatActif;
        c.admin = admin;
        return c;
    }

    /** Fiche d'une carte qu'on vient de découvrir (booster, achat, échange). */
    public static Carte carte(CarteService s, CarteDef d, Function<String, String> empreinte) {
        Carte v = new Carte();
        v.id = d.id; v.personnage = d.personnage; v.nom = d.nom; v.titre = d.titre; v.faction = d.faction;
        v.rarete = d.rarete.name(); v.description = d.description; v.lore = d.lore; v.ordre = d.ordre; v.active = d.active;
        v.image = d.image.isEmpty() ? "" : empreinte.apply(d.image);
        v.prixRachat = s.prixRachat(d);
        v.prixRevente = s.prixRevente(d);
        return v;
    }

    public static Collection collection(CarteService s, JoueurData j) {
        Collection c = new Collection();
        for (Exemplaire e : j.cartes) c.cartes.computeIfAbsent(e.carte, k -> new ArrayList<>()).add(e.serie);
        c.cartes.values().forEach(l -> l.sort(null));
        c.reserves.addAll(s.reservesDe(j));
        c.decouvertes.addAll(j.decouvertes);
        c.boostersOuverts = j.boostersOuverts;
        c.cartesVendues = j.cartesVendues;
        c.cartesAchetees = j.cartesAchetees;
        c.echanges = j.echanges;
        c.boosterEnAttente = j.boosterEnAttente != null;
        c.valeur = s.valeur(j);
        return c;
    }

    public static Librairie librairie(CarteService s) {
        Librairie l = new Librairie();
        Map<String, Integer> stock = s.stockParCarte();
        for (CarteDef d : s.catalogue().toutes()) {
            int q = stock.getOrDefault(d.id, 0);
            if (q <= 0 && !(s.reglages().stockIllimite && d.active)) continue;
            LigneStock ls = new LigneStock();
            ls.carte = d.id;
            ls.quantite = q;
            ls.prix = s.prixRevente(d);
            ls.rachat = s.prixRachat(d);
            l.lignes.add(ls);
        }
        l.illimite = s.reglages().stockIllimite;
        l.rachatActif = s.reglages().rachatActif;
        l.prixBooster = s.reglages().prixBooster;
        return l;
    }

    public static Booster booster(List<Exemplaire> cartes) {
        Booster b = new Booster();
        for (Exemplaire e : cartes) {
            CarteTiree t = new CarteTiree();
            t.serie = e.serie;
            t.carte = e.carte;
            b.cartes.add(t);
        }
        return b;
    }

    public static DeckAutre deckAutre(CarteService s, UUID id, JoueurData j) {
        DeckAutre d = new DeckAutre();
        d.uuid = id.toString();
        d.nom = j.nom;
        for (Exemplaire e : j.cartes) {
            if (s.estReserve(e.serie)) continue;
            d.cartes.computeIfAbsent(e.carte, k -> new ArrayList<>()).add(e.serie);
        }
        return d;
    }

    public static Admin admin(CarteService s, List<String> illustrations) {
        Admin a = new Admin();
        for (CarteDef d : s.definitions()) {
            a.cartes.add(d.copie());
            a.enCirculation.put(d.id, s.exemplairesEnCirculation(d.id));
        }
        a.cartes.sort(fr.citizen.carte.core.Catalogue.ORDRE);
        a.reglages = s.reglages();
        a.stats = s.etat().stats;
        a.stock = s.stockParCarte();
        s.reglages().probabilitesFinales().forEach((r, p) -> a.probabilites.put(r.name(), p));
        a.monnaie = s.monnaie().nom();
        a.joueurs = s.nombreJoueurs();
        a.operationsEnCours = s.etat().operations.size();
        a.illustrations = illustrations;
        return a;
    }
}
