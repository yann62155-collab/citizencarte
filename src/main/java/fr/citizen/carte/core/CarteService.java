package fr.citizen.carte.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.random.RandomGenerator;

/**
 * Cœur du système de cartes. Toutes les méthodes s'exécutent sur le thread principal du serveur :
 * les opérations sont donc sérialisées (pas d'achats simultanés possibles sur un même exemplaire).
 * <p>
 * Protection contre la duplication :
 * <ul>
 *   <li>chaque exemplaire a un numéro de série unique et n'appartient qu'à un seul endroit (joueur, librairie, booster en attente) ;</li>
 *   <li>un exemplaire engagé dans une vente, un achat ou un échange est réservé et ne peut servir ailleurs ;</li>
 *   <li>les mouvements d'argent sont journalisés avant exécution et identifiés : rejouer ne paie jamais deux fois ;</li>
 *   <li>au chargement, un numéro de série présent à deux endroits est résolu par sa version (le dernier déplacement gagne).</li>
 * </ul>
 */
public final class CarteService {

    public interface Ecouteur {
        default void collectionModifiee(UUID joueur) { }
        default void catalogueModifie() { }
        default void librairieModifiee() { }
        default void propositionRecue(Proposition p) { }
        default void propositionTerminee(Proposition p) { }
        default void boostersALivrer(UUID joueur) { }
        default void message(UUID joueur, String message, boolean erreur) { }
    }

    public static final String LIBRAIRIE = "librairie";
    private static final int MAX_RECENTES = 500;
    private static final int MAX_TX_BOURSE = 20_000;
    private static final long MONTANT_MAX = 1_000_000_000L;

    private final JsonStockage stockage;
    private final Executor principal;
    private final RandomGenerator rnd;
    private final LongSupplier horloge;
    private final Consumer<String> log;
    private final List<Ecouteur> ecouteurs = new CopyOnWriteArrayList<>();

    private Monnaie monnaie;
    private final BourseInterne bourseInterne = new BourseInterne();
    private Reglages reglages = new Reglages();
    private List<CarteDef> definitions = new ArrayList<>();
    private Catalogue catalogue = new Catalogue(List.of());
    private EtatGlobal global = new EtatGlobal();
    private final Map<UUID, JoueurData> joueurs = new HashMap<>();
    private final Set<UUID> joueursModifies = new HashSet<>();
    private boolean globalModifie;
    private final Set<Long> reserves = new HashSet<>();
    private final Map<Long, Proposition> propositions = new LinkedHashMap<>();
    private final Deque<Transaction> recentes = new ArrayDeque<>();
    private final Set<Long> operationsActives = new HashSet<>();
    private long derniereSauvegarde;
    private long dernierEssaiOperations;

    public CarteService(JsonStockage stockage, Executor principal, RandomGenerator rnd, LongSupplier horloge, Consumer<String> log) {
        this.stockage = stockage;
        this.principal = principal;
        this.rnd = rnd;
        this.horloge = horloge;
        this.log = log;
        this.monnaie = bourseInterne;
    }

    public void ecouter(Ecouteur e) { ecouteurs.add(e); }

    /** La bourse interne, utilisable comme monnaie quand Citizen Economy n'est pas présent. */
    public Monnaie bourseInterne() { return bourseInterne; }

    public void utiliserMonnaie(Monnaie m) { this.monnaie = m == null ? bourseInterne : m; }

    public Monnaie monnaie() { return monnaie; }

    public Reglages reglages() { return reglages; }

    public Catalogue catalogue() { return catalogue; }

    public EtatGlobal etat() { return global; }

    public JsonStockage stockage() { return stockage; }

    // =================================================================== chargement / sauvegarde

    public void charger() {
        Reglages r = stockage.chargerReglages();
        if (r == null) r = new Reglages();
        String err = r.valider();
        if (err != null) {
            log.accept("reglages.json invalide (" + err + ") : valeurs par défaut utilisées.");
            r = new Reglages();
            r.valider();
        }
        reglages = r;
        stockage.sauverReglages(reglages);

        List<CarteDef> defs = stockage.chargerCartes();
        if (defs == null) {
            defs = Defauts.cartes();
            log.accept("Création de cartes.json avec les " + defs.size() + " cartes de base.");
        }
        List<CarteDef> valides = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (CarteDef d : defs) {
            if (d == null) continue;
            String e = d.valider();
            if (e != null) log.accept("Carte ignorée (" + d.id + ") : " + e);
            else if (!ids.add(d.id)) log.accept("Carte en double ignorée : " + d.id);
            else valides.add(d);
        }
        EtatGlobal g = stockage.chargerGlobal();
        global = g == null ? new EtatGlobal() : g;
        global.normaliser();

        // nouvelles cartes de base apportées par une mise à jour du mod
        for (CarteDef d : Defauts.cartes()) {
            if (global.defautsConnus.add(d.id)) {
                globalModifie = true;
                if (ids.add(d.id)) {
                    valides.add(d);
                    log.accept("Nouvelle carte de base ajoutée : " + d.id);
                }
            }
        }
        definitions = valides;
        catalogue = new Catalogue(definitions);
        stockage.sauverCartes(definitions);

        joueurs.clear();
        for (JoueurData j : stockage.chargerJoueurs()) {
            j.normaliser();
            try {
                joueurs.put(UUID.fromString(j.uuid), j);
            } catch (IllegalArgumentException e) {
                log.accept("Collection ignorée (UUID invalide) : " + j.uuid);
            }
        }
        resoudreDoublons();

        recentes.clear();
        for (Transaction t : stockage.dernieresTransactions(MAX_RECENTES)) {
            recentes.addLast(t);
            global.prochaineTransaction = Math.max(global.prochaineTransaction, t.id + 1);
        }
        for (OperationEnAttente op : global.operations) {
            global.prochainId = Math.max(global.prochainId, op.id + 1);
            reserves.addAll(op.series);
            reserves.addAll(op.seriesRetour);
        }
        derniereSauvegarde = horloge.getAsLong();
        log.accept("Citizen Carte : " + catalogue.taille() + " cartes, " + joueurs.size() + " collections, "
                + global.stock.size() + " exemplaires en librairie, " + global.operations.size() + " opération(s) à reprendre.");
    }

    /** Un numéro de série ne peut exister qu'à un seul endroit : on garde la version la plus récente. */
    private void resoudreDoublons() {
        record Lieu(List<Exemplaire> liste, Exemplaire ex, UUID joueur) { }
        Map<Long, Lieu> vus = new HashMap<>();
        long maxSerie = 0, maxVersion = 0;
        int corriges = 0;
        List<Lieu> lieux = new ArrayList<>();
        for (Map.Entry<UUID, JoueurData> e : joueurs.entrySet()) {
            JoueurData j = e.getValue();
            for (Exemplaire x : j.cartes) lieux.add(new Lieu(j.cartes, x, e.getKey()));
            if (j.boosterEnAttente != null)
                for (Exemplaire x : j.boosterEnAttente.cartes) lieux.add(new Lieu(j.boosterEnAttente.cartes, x, e.getKey()));
        }
        for (Exemplaire x : global.stock) lieux.add(new Lieu(global.stock, x, null));
        for (Lieu l : lieux) {
            maxSerie = Math.max(maxSerie, l.ex.serie);
            maxVersion = Math.max(maxVersion, l.ex.version);
            Lieu deja = vus.get(l.ex.serie);
            if (deja == null) {
                vus.put(l.ex.serie, l);
                continue;
            }
            Lieu perdant = l.ex.version > deja.ex.version ? deja : l;
            Lieu gagnant = perdant == l ? deja : l;
            perdant.liste.removeIf(x -> x == perdant.ex);
            if (perdant.joueur != null) joueursModifies.add(perdant.joueur);
            globalModifie = true;
            vus.put(l.ex.serie, gagnant);
            corriges++;
        }
        if (corriges > 0) log.accept("Citizen Carte : " + corriges + " exemplaire(s) en double corrigé(s) au chargement.");
        global.prochaineSerie = Math.max(global.prochaineSerie, maxSerie + 1);
        global.prochaineVersion = Math.max(global.prochaineVersion, maxVersion + 1);
    }

    /** Sauvegarde des collections et de l'état modifiés. */
    public void sauver() {
        if (joueursModifies.isEmpty() && !globalModifie) return;
        List<JoueurData> l = new ArrayList<>();
        for (UUID u : joueursModifies) {
            JoueurData j = joueurs.get(u);
            if (j != null) l.add(j);
        }
        joueursModifies.clear();
        stockage.sauver(l, globalModifie ? global : null);
        globalModifie = false;
        derniereSauvegarde = horloge.getAsLong();
    }

    /** Appelé régulièrement (toutes les secondes environ) par le serveur. */
    public void tick() {
        long now = horloge.getAsLong();
        Iterator<Proposition> it = propositions.values().iterator();
        List<Proposition> expirees = new ArrayList<>();
        while (it.hasNext()) {
            Proposition p = it.next();
            if (p.etat == Proposition.Etat.EN_ATTENTE && now >= p.expire) {
                it.remove();
                liberer(p.offre);
                p.etat = Proposition.Etat.EXPIREE;
                p.raison = "La proposition a expiré.";
                expirees.add(p);
            }
        }
        for (Proposition p : expirees) {
            ecouteurs.forEach(e -> e.propositionTerminee(p));
            ecouteurs.forEach(e -> e.collectionModifiee(p.de));
        }
        if (now - dernierEssaiOperations > 60_000) {
            dernierEssaiOperations = now;
            reprendreOperations();
        }
        if (now - derniereSauvegarde > 30_000) sauver();
    }

    /** Reprend les opérations d'argent interrompues (redémarrage, monnaie indisponible). */
    public void reprendreOperations() {
        for (OperationEnAttente op : new ArrayList<>(global.operations)) {
            if (!operationsActives.contains(op.id)) executer(op, null);
        }
    }

    // =================================================================== joueurs

    public JoueurData joueur(UUID id, String nom) {
        JoueurData j = joueurs.get(id);
        if (j == null) {
            j = new JoueurData();
            j.uuid = id.toString();
            j.nom = nom == null ? "" : nom;
            joueurs.put(id, j);
            joueursModifies.add(id);
        } else if (nom != null && !nom.isEmpty() && !nom.equals(j.nom)) {
            j.nom = nom;
            joueursModifies.add(id);
        }
        return j;
    }

    public JoueurData joueurSiExiste(UUID id) { return joueurs.get(id); }

    public UUID chercherJoueur(String nom) {
        for (Map.Entry<UUID, JoueurData> e : joueurs.entrySet())
            if (e.getValue().nom.equalsIgnoreCase(nom)) return e.getKey();
        return null;
    }

    public int nombreJoueurs() { return joueurs.size(); }

    public void marquerLivreRecu(UUID id, String nom) {
        JoueurData j = joueur(id, nom);
        if (!j.livreRecu) {
            j.livreRecu = true;
            joueursModifies.add(id);
        }
    }

    public boolean estReserve(long serie) { return reserves.contains(serie); }

    public Set<Long> reservesDe(JoueurData j) {
        Set<Long> s = new HashSet<>();
        for (Exemplaire e : j.cartes) if (reserves.contains(e.serie)) s.add(e.serie);
        return s;
    }

    /** Exemplaires libres d'une carte (non engagés), du plus grand numéro de série au plus petit. */
    public List<Exemplaire> disponibles(JoueurData j, String carte) {
        List<Exemplaire> l = new ArrayList<>();
        for (Exemplaire e : j.cartes) if (e.carte.equals(carte) && !reserves.contains(e.serie)) l.add(e);
        l.sort(Comparator.comparingLong((Exemplaire e) -> e.serie).reversed());
        return l;
    }

    public long prixRachat(CarteDef d) { return d.prixRachat >= 0 ? d.prixRachat : reglages.rachatDefaut(d.rarete); }

    public long prixRevente(CarteDef d) { return d.prixRevente >= 0 ? d.prixRevente : reglages.reventeDefaut(d.rarete); }

    /** Valeur de rachat totale de la collection. */
    public long valeur(JoueurData j) {
        long v = 0;
        for (Exemplaire e : j.cartes) {
            CarteDef d = catalogue.get(e.carte);
            if (d != null) v += prixRachat(d);
        }
        return v;
    }

    private long nouvelleVersion() {
        globalModifie = true;
        return global.prochaineVersion++;
    }

    private Exemplaire nouvelExemplaire(String carte, String source) {
        globalModifie = true;
        long now = horloge.getAsLong();
        return new Exemplaire(global.prochaineSerie++, carte, now, source, nouvelleVersion());
    }

    private void donnerAJoueur(UUID id, JoueurData j, Exemplaire e, String source) {
        e.version = nouvelleVersion();
        e.obtenu = horloge.getAsLong();
        e.source = source;
        j.cartes.add(e);
        j.decouvertes.add(e.carte);
        joueursModifies.add(id);
    }

    private void journaliser(Transaction t) {
        t.id = global.prochaineTransaction++;
        t.date = horloge.getAsLong();
        globalModifie = true;
        recentes.addLast(t);
        while (recentes.size() > MAX_RECENTES) recentes.removeFirst();
        stockage.journaliser(t);
    }

    private void notifierCollection(UUID... ids) {
        for (UUID id : ids) if (id != null) ecouteurs.forEach(e -> e.collectionModifiee(id));
    }

    private void liberer(List<Long> series) {
        if (series != null) series.forEach(reserves::remove);
    }

    private String argent(long montant) {
        return String.format(Locale.FRANCE, "%,d", montant).replace('\u202f', ' ').replace('\u00a0', ' ') + " " + reglages.nomMonnaie(montant);
    }

    // =================================================================== boosters

    /** Vérifie qu'un booster peut être ouvert (à appeler avant de retirer l'objet). Null si oui. */
    public String verifierBooster(UUID id) {
        JoueurData j = joueurs.get(id);
        if (j != null && j.boosterEnAttente != null) return "Vous avez déjà un booster ouvert : récupérez d'abord vos cartes.";
        if (catalogue.actives().stream().noneMatch(c -> c.poids > 0)) return "Aucune carte n'est disponible dans les boosters pour le moment.";
        return null;
    }

    /** Tire les 5 cartes côté serveur. Elles sont sauvegardées immédiatement en « booster en attente ». */
    public Resultat<List<Exemplaire>> ouvrirBooster(UUID id, String nom) {
        String err = verifierBooster(id);
        if (err != null) return Resultat.echec(err);
        List<CarteDef> tirees = Tirage.booster(reglages, catalogue, rnd);
        if (tirees.size() != Tirage.CARTES_PAR_BOOSTER) return Resultat.echec("Aucune carte n'est disponible dans les boosters pour le moment.");
        JoueurData j = joueur(id, nom);
        JoueurData.BoosterEnAttente b = new JoueurData.BoosterEnAttente();
        b.id = global.prochainId++;
        b.ouvert = horloge.getAsLong();
        Transaction t = new Transaction();
        t.type = "BOOSTER";
        t.joueur = j.uuid;
        t.joueurNom = j.nom;
        for (CarteDef d : tirees) {
            Exemplaire e = nouvelExemplaire(d.id, "booster");
            b.cartes.add(e);
            t.series.add(e.serie);
            t.cartes.add(d.id);
            global.stats.parRarete.merge(d.rarete.name(), 1L, Long::sum);
            global.stats.parCarte.merge(d.id, 1L, Long::sum);
        }
        j.boosterEnAttente = b;
        j.boostersOuverts++;
        global.stats.boostersOuverts++;
        joueursModifies.add(id);
        journaliser(t);
        sauver();
        return Resultat.ok(new ArrayList<>(b.cartes));
    }

    public List<Exemplaire> boosterEnAttente(UUID id) {
        JoueurData j = joueurs.get(id);
        return j == null || j.boosterEnAttente == null ? null : new ArrayList<>(j.boosterEnAttente.cartes);
    }

    /** « Récupérer mes cartes » : les 5 cartes rejoignent le deck et le livre. */
    public Resultat<List<Exemplaire>> recupererBooster(UUID id) {
        JoueurData j = joueurs.get(id);
        if (j == null || j.boosterEnAttente == null) return Resultat.echec("Aucun booster à récupérer.");
        List<Exemplaire> l = new ArrayList<>(j.boosterEnAttente.cartes);
        j.boosterEnAttente = null;
        for (Exemplaire e : l) donnerAJoueur(id, j, e, "booster");
        joueursModifies.add(id);
        sauver();
        notifierCollection(id);
        return Resultat.ok(l);
    }

    /** Boosters achetés à livrer : le serveur les remet dans l'inventaire puis appelle confirmer. */
    public int boostersALivrer(UUID id) {
        JoueurData j = joueurs.get(id);
        return j == null ? 0 : j.boostersALivrer;
    }

    public void confirmerLivraisonBoosters(UUID id, int n) {
        JoueurData j = joueurs.get(id);
        if (j == null || n <= 0) return;
        j.boostersALivrer = Math.max(0, j.boostersALivrer - n);
        joueursModifies.add(id);
        sauver();
    }

    // =================================================================== librairie : rachat

    public void vendre(UUID id, String nom, String carte, int quantite, long prixAttendu, Consumer<Resultat<Long>> fin) {
        CarteDef d = catalogue.get(carte);
        if (!reglages.rachatActif) { fin.accept(Resultat.echec("La librairie ne rachète pas de cartes en ce moment.")); return; }
        if (d == null) { fin.accept(Resultat.echec("Carte inconnue.")); return; }
        if (quantite < 1 || quantite > 64) { fin.accept(Resultat.echec("Quantité invalide (1 à 64).")); return; }
        JoueurData j = joueur(id, nom);
        List<Exemplaire> dispo = disponibles(j, carte);
        if (dispo.size() < quantite)
            { fin.accept(Resultat.echec("Vous n'avez que " + dispo.size() + " exemplaire(s) disponible(s) de cette carte.")); return; }
        long prix = prixRachat(d);
        if (prix != prixAttendu) { fin.accept(Resultat.echec("Le prix de rachat a changé : " + argent(prix) + " par carte. Vérifiez et recommencez.")); return; }
        long total = prix * quantite;
        OperationEnAttente op = nouvelleOperation(OperationEnAttente.Type.VENTE, j);
        op.carte = carte;
        op.quantite = quantite;
        op.prixUnitaire = prix;
        for (int i = 0; i < quantite; i++) op.series.add(dispo.get(i).serie);
        if (total > 0) op.mouvements.add(mouvement(null, null, id, j.nom, total,
                "Librairie Citizen : rachat de " + quantite + " × " + d.nom + " (" + d.rarete.libelle + ")"));
        demarrer(op, r -> fin.accept(r.reussi() ? Resultat.ok(total) : r.autre()));
    }

    // =================================================================== librairie : vente

    public List<Exemplaire> stockLibre(String carte) {
        List<Exemplaire> l = new ArrayList<>();
        for (Exemplaire e : global.stock) if (e.carte.equals(carte) && !reserves.contains(e.serie)) l.add(e);
        l.sort(Comparator.comparingLong(e -> e.serie));
        return l;
    }

    /** Quantité disponible par carte dans la librairie. */
    public Map<String, Integer> stockParCarte() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (CarteDef d : catalogue.toutes()) m.put(d.id, 0);
        for (Exemplaire e : global.stock) if (!reserves.contains(e.serie)) m.merge(e.carte, 1, Integer::sum);
        return m;
    }

    public void acheter(UUID id, String nom, String carte, int quantite, long prixAttendu, Consumer<Resultat<Long>> fin) {
        CarteDef d = catalogue.get(carte);
        if (d == null) { fin.accept(Resultat.echec("Carte inconnue.")); return; }
        if (quantite < 1 || quantite > 64) { fin.accept(Resultat.echec("Quantité invalide (1 à 64).")); return; }
        List<Exemplaire> stock = stockLibre(carte);
        boolean illimite = reglages.stockIllimite && d.active;
        if (stock.size() < quantite && !illimite)
            { fin.accept(Resultat.echec("Stock insuffisant : la librairie n'a que " + stock.size() + " exemplaire(s).")); return; }
        long prix = prixRevente(d);
        if (prix != prixAttendu) { fin.accept(Resultat.echec("Le prix a changé : " + argent(prix) + " par carte. Vérifiez et recommencez.")); return; }
        JoueurData j = joueur(id, nom);
        long total = prix * quantite;
        OperationEnAttente op = nouvelleOperation(OperationEnAttente.Type.ACHAT, j);
        op.carte = carte;
        op.quantite = quantite;
        op.prixUnitaire = prix;
        for (int i = 0; i < Math.min(quantite, stock.size()); i++) op.series.add(stock.get(i).serie);
        if (total > 0) op.mouvements.add(mouvement(id, j.nom, null, null, total,
                "Librairie Citizen : achat de " + quantite + " × " + d.nom + " (" + d.rarete.libelle + ")"));
        demarrer(op, r -> fin.accept(r.reussi() ? Resultat.ok(total) : r.autre()));
    }

    public void acheterBoosters(UUID id, String nom, int quantite, long prixAttendu, Consumer<Resultat<Long>> fin) {
        long prix = reglages.prixBooster;
        if (prix <= 0) { fin.accept(Resultat.echec("La librairie ne vend pas de boosters.")); return; }
        if (quantite < 1 || quantite > 16) { fin.accept(Resultat.echec("Quantité invalide (1 à 16).")); return; }
        if (prix != prixAttendu) { fin.accept(Resultat.echec("Le prix du booster a changé : " + argent(prix) + ".")); return; }
        JoueurData j = joueur(id, nom);
        OperationEnAttente op = nouvelleOperation(OperationEnAttente.Type.ACHAT_BOOSTER, j);
        op.quantite = quantite;
        op.prixUnitaire = prix;
        op.mouvements.add(mouvement(id, j.nom, null, null, prix * quantite, "Librairie Citizen : achat de " + quantite + " booster(s)"));
        demarrer(op, r -> fin.accept(r.reussi() ? Resultat.ok(prix * quantite) : r.autre()));
    }

    // =================================================================== échanges

    public Resultat<Proposition> proposer(UUID de, String deNom, UUID vers, String versNom, List<Long> offre, List<Long> demande,
                                          long argentDe, long argentVers) {
        if (de.equals(vers)) return Resultat.echec("Vous ne pouvez pas échanger avec vous-même.");
        offre = offre == null ? List.of() : offre;
        demande = demande == null ? List.of() : demande;
        if (offre.isEmpty() && demande.isEmpty()) return Resultat.echec("Un échange doit contenir au moins une carte.");
        if (offre.size() + demande.size() > reglages.maxCartesParEchange)
            return Resultat.echec("Trop de cartes dans l'échange (maximum " + reglages.maxCartesParEchange + ").");
        if (argentDe < 0 || argentVers < 0 || argentDe > MONTANT_MAX || argentVers > MONTANT_MAX) return Resultat.echec("Montant invalide.");
        if (new HashSet<>(offre).size() != offre.size() || new HashSet<>(demande).size() != demande.size())
            return Resultat.echec("Un même exemplaire apparaît deux fois.");
        long enAttente = propositions.values().stream().filter(p -> p.de.equals(de) && p.etat == Proposition.Etat.EN_ATTENTE).count();
        if (enAttente >= reglages.maxPropositionsParJoueur)
            return Resultat.echec("Vous avez déjà " + enAttente + " proposition(s) en attente.");
        JoueurData a = joueur(de, deNom);
        JoueurData b = joueur(vers, versNom);
        Proposition p = new Proposition();
        for (long s : offre) {
            Exemplaire e = a.trouver(s);
            if (e == null) return Resultat.echec("Une carte proposée ne vous appartient plus.");
            if (reserves.contains(s)) return Resultat.echec("Une carte proposée est déjà engagée dans une autre opération.");
            p.offreCartes.add(e.carte);
        }
        for (long s : demande) {
            Exemplaire e = b.trouver(s);
            if (e == null) return Resultat.echec("Une carte demandée n'appartient plus à " + b.nom + ".");
            if (reserves.contains(s)) return Resultat.echec("Une carte demandée est déjà engagée dans une autre opération.");
            p.demandeCartes.add(e.carte);
        }
        long now = horloge.getAsLong();
        p.id = global.prochainId++;
        globalModifie = true;
        p.de = de;
        p.deNom = a.nom;
        p.vers = vers;
        p.versNom = b.nom;
        p.offre = new ArrayList<>(offre);
        p.demande = new ArrayList<>(demande);
        p.argentDe = argentDe;
        p.argentVers = argentVers;
        p.cree = now;
        p.expire = now + reglages.dureeEchangeSecondes * 1000L;
        reserves.addAll(p.offre);
        propositions.put(p.id, p);
        ecouteurs.forEach(e -> e.propositionRecue(p));
        notifierCollection(de);
        return Resultat.ok(p);
    }

    public List<Proposition> propositionsRecues(UUID id) {
        List<Proposition> l = new ArrayList<>();
        for (Proposition p : propositions.values()) if (p.vers.equals(id) && p.etat == Proposition.Etat.EN_ATTENTE) l.add(p);
        return l;
    }

    public List<Proposition> propositionsEnvoyees(UUID id) {
        List<Proposition> l = new ArrayList<>();
        for (Proposition p : propositions.values()) if (p.de.equals(id) && p.etat == Proposition.Etat.EN_ATTENTE) l.add(p);
        return l;
    }

    public Proposition proposition(long id) { return propositions.get(id); }

    public Resultat<Proposition> refuser(UUID id, long propId) {
        Proposition p = propositions.get(propId);
        if (p == null || p.etat != Proposition.Etat.EN_ATTENTE || !p.vers.equals(id)) return Resultat.echec("Proposition introuvable ou déjà traitée.");
        return terminer(p, Proposition.Etat.REFUSEE, p.versNom + " a refusé la proposition.");
    }

    public Resultat<Proposition> annuler(UUID id, long propId) {
        Proposition p = propositions.get(propId);
        if (p == null || p.etat != Proposition.Etat.EN_ATTENTE || !p.de.equals(id)) return Resultat.echec("Proposition introuvable ou déjà traitée.");
        return terminer(p, Proposition.Etat.ANNULEE, p.deNom + " a annulé la proposition.");
    }

    /** Annule les propositions d'un joueur qui se déconnecte. */
    public void deconnexion(UUID id) {
        for (Proposition p : new ArrayList<>(propositions.values())) {
            if (p.etat != Proposition.Etat.EN_ATTENTE) continue;
            if (p.de.equals(id)) terminer(p, Proposition.Etat.ANNULEE, p.deNom + " s'est déconnecté.");
            else if (p.vers.equals(id)) terminer(p, Proposition.Etat.ANNULEE, p.versNom + " s'est déconnecté.");
        }
        sauver();
    }

    private Resultat<Proposition> terminer(Proposition p, Proposition.Etat etat, String raison) {
        propositions.remove(p.id);
        liberer(p.offre);
        p.etat = etat;
        p.raison = raison;
        ecouteurs.forEach(e -> e.propositionTerminee(p));
        notifierCollection(p.de);
        return Resultat.ok(p);
    }

    /** Le destinataire accepte : dernière vérification, puis argent et cartes changent de mains. */
    public void accepter(UUID id, long propId, Consumer<Resultat<Proposition>> fin) {
        Proposition p = propositions.get(propId);
        if (p == null || p.etat != Proposition.Etat.EN_ATTENTE || !p.vers.equals(id)) {
            fin.accept(Resultat.echec("Proposition introuvable ou déjà traitée."));
            return;
        }
        if (horloge.getAsLong() >= p.expire) {
            terminer(p, Proposition.Etat.EXPIREE, "La proposition a expiré.");
            fin.accept(Resultat.echec("La proposition a expiré."));
            return;
        }
        JoueurData a = joueur(p.de, p.deNom);
        JoueurData b = joueur(p.vers, p.versNom);
        for (long s : p.offre) {
            if (a.trouver(s) == null) {
                terminer(p, Proposition.Etat.ECHOUEE, p.deNom + " ne possède plus toutes les cartes proposées.");
                fin.accept(Resultat.echec(p.raison));
                return;
            }
        }
        for (long s : p.demande) {
            if (b.trouver(s) == null || reserves.contains(s)) {
                fin.accept(Resultat.echec("Une des cartes demandées n'est plus disponible dans votre deck."));
                return;
            }
        }
        propositions.remove(p.id);
        p.etat = Proposition.Etat.EN_COURS;
        reserves.addAll(p.demande);
        OperationEnAttente op = nouvelleOperation(OperationEnAttente.Type.ECHANGE, a);
        op.autre = b.uuid;
        op.autreNom = b.nom;
        op.proposition = p.id;
        op.series.addAll(p.offre);
        op.seriesRetour.addAll(p.demande);
        if (p.argentDe > 0) op.mouvements.add(mouvement(p.de, a.nom, p.vers, b.nom, p.argentDe, "Échange de cartes avec " + b.nom));
        if (p.argentVers > 0) op.mouvements.add(mouvement(p.vers, b.nom, p.de, a.nom, p.argentVers, "Échange de cartes avec " + a.nom));
        demarrer(op, r -> {
            if (r.reussi()) {
                p.etat = Proposition.Etat.ACCEPTEE;
                p.raison = "Échange effectué.";
            } else {
                p.etat = Proposition.Etat.ECHOUEE;
                p.raison = r.erreur();
            }
            ecouteurs.forEach(e -> e.propositionTerminee(p));
            fin.accept(r.reussi() ? Resultat.ok(p) : r.autre());
        });
    }

    // =================================================================== opérations journalisées

    private OperationEnAttente nouvelleOperation(OperationEnAttente.Type type, JoueurData j) {
        OperationEnAttente op = new OperationEnAttente();
        op.id = global.prochainId++;
        op.type = type;
        op.cree = horloge.getAsLong();
        op.joueur = j.uuid;
        op.joueurNom = j.nom;
        return op;
    }

    private OperationEnAttente.MouvementJournal mouvement(UUID de, String deNom, UUID vers, String versNom, long montant, String motif) {
        OperationEnAttente.MouvementJournal m = new OperationEnAttente.MouvementJournal();
        m.tx = UUID.randomUUID().toString();
        m.de = de == null ? null : de.toString();
        m.deNom = deNom;
        m.vers = vers == null ? null : vers.toString();
        m.versNom = versNom;
        m.montant = montant;
        m.motif = motif;
        return m;
    }

    /** Réserve les cartes, journalise l'opération sur disque, puis l'exécute. */
    private void demarrer(OperationEnAttente op, Consumer<Resultat<OperationEnAttente>> fin) {
        reserves.addAll(op.series);
        reserves.addAll(op.seriesRetour);
        global.operations.add(op);
        globalModifie = true;
        sauver();
        notifierCollection(uuid(op.joueur), uuid(op.autre));
        executer(op, fin);
    }

    private static UUID uuid(String s) {
        return s == null ? null : UUID.fromString(s);
    }

    private void executer(OperationEnAttente op, Consumer<Resultat<OperationEnAttente>> fin) {
        if (!operationsActives.add(op.id)) return;
        if (op.phase == OperationEnAttente.Phase.COMPENSATION) compenser(op, op.effectues - 1, "Opération annulée.", fin);
        else etape(op, 0, fin);
    }

    private void etape(OperationEnAttente op, int i, Consumer<Resultat<OperationEnAttente>> fin) {
        if (i >= op.mouvements.size()) {
            operationsActives.remove(op.id);
            finaliser(op);
            if (fin != null) fin.accept(Resultat.ok(op));
            return;
        }
        appliquer(op.mouvements.get(i).versMouvement(), r -> {
            if (r.reussi()) {
                etape(op, i + 1, fin);
            } else if (r.temporaire()) {
                operationsActives.remove(op.id);
                log.accept("Opération " + op.id + " en attente (" + r.erreur() + ") : nouvel essai automatique.");
                if (fin != null) fin.accept(Resultat.echec("La banque ne répond pas : l'opération sera finalisée automatiquement dès que possible."));
            } else if (i == 0) {
                operationsActives.remove(op.id);
                abandonner(op);
                if (fin != null) fin.accept(Resultat.echec(r.erreur()));
            } else {
                op.phase = OperationEnAttente.Phase.COMPENSATION;
                op.effectues = i;
                globalModifie = true;
                sauver();
                compenser(op, i - 1, r.erreur(), fin);
            }
        });
    }

    private void compenser(OperationEnAttente op, int k, String erreur, Consumer<Resultat<OperationEnAttente>> fin) {
        if (k < 0) {
            operationsActives.remove(op.id);
            abandonner(op);
            if (fin != null) fin.accept(Resultat.echec(erreur));
            return;
        }
        appliquer(op.mouvements.get(k).inverse(), r -> {
            if (r.reussi()) {
                compenser(op, k - 1, erreur, fin);
            } else {
                operationsActives.remove(op.id);
                log.accept("Remboursement de l'opération " + op.id + " impossible pour l'instant (" + r.erreur() + ") : nouvel essai automatique.");
                if (fin != null) fin.accept(Resultat.echec(erreur + " Le remboursement sera effectué automatiquement."));
            }
        });
    }

    private void appliquer(Monnaie.Mouvement m, Consumer<Resultat<Void>> suite) {
        CompletableFuture<Resultat<Void>> f;
        try {
            f = monnaie.appliquer(m);
        } catch (RuntimeException e) {
            f = CompletableFuture.completedFuture(Resultat.indisponible("Monnaie indisponible : " + e.getMessage()));
        }
        f.whenComplete((r, ex) -> principal.execute(() -> {
            Resultat<Void> res = ex != null ? Resultat.indisponible("Monnaie indisponible : " + ex.getMessage())
                    : r == null ? Resultat.indisponible("Réponse vide de la monnaie") : r;
            suite.accept(res);
        }));
    }

    /** Échec : rien n'a bougé, on libère les cartes. */
    private void abandonner(OperationEnAttente op) {
        global.operations.removeIf(o -> o.id == op.id);
        liberer(op.series);
        liberer(op.seriesRetour);
        globalModifie = true;
        sauver();
        notifierCollection(uuid(op.joueur), uuid(op.autre));
    }

    /** Succès de l'argent : les cartes changent de mains. */
    private void finaliser(OperationEnAttente op) {
        global.operations.removeIf(o -> o.id == op.id);
        liberer(op.series);
        liberer(op.seriesRetour);
        globalModifie = true;
        UUID id = uuid(op.joueur);
        JoueurData j = joueur(id, op.joueurNom);
        Transaction t = new Transaction();
        t.joueur = j.uuid;
        t.joueurNom = j.nom;
        CarteDef d = op.carte == null ? null : catalogue.get(op.carte);
        switch (op.type) {
            case VENTE -> {
                long now = horloge.getAsLong();
                for (long s : op.series) {
                    Exemplaire e = j.trouver(s);
                    if (e == null) continue;
                    j.cartes.remove(e);
                    e.version = nouvelleVersion();
                    e.obtenu = now;
                    e.source = LIBRAIRIE;
                    global.stock.add(e);
                    t.series.add(s);
                    t.cartes.add(e.carte);
                }
                j.cartesVendues += t.series.size();
                global.stats.ventesLibrairie += t.series.size();
                global.stats.montantRachats += op.prixUnitaire * op.quantite;
                t.type = "VENTE";
                t.montant = op.prixUnitaire * op.quantite;
                t.details = "Rachat par la librairie à " + argent(op.prixUnitaire) + " l'unité";
                joueursModifies.add(id);
                ecouteurs.forEach(e -> e.librairieModifiee());
                ecouteurs.forEach(e -> e.message(id, "Vous avez vendu " + t.series.size() + " carte(s) "
                        + (d == null ? "" : d.nom + " " + d.rarete.libelle + " ") + "pour " + argent(t.montant) + ".", false));
            }
            case ACHAT -> {
                int recus = 0;
                for (long s : op.series) {
                    Exemplaire e = null;
                    for (Exemplaire x : global.stock) if (x.serie == s) { e = x; break; }
                    if (e == null) continue;
                    global.stock.remove(e);
                    donnerAJoueur(id, j, e, LIBRAIRIE);
                    t.series.add(s);
                    t.cartes.add(e.carte);
                    recus++;
                }
                while (recus < op.quantite) {
                    Exemplaire e = nouvelExemplaire(op.carte, LIBRAIRIE);
                    donnerAJoueur(id, j, e, LIBRAIRIE);
                    t.series.add(e.serie);
                    t.cartes.add(e.carte);
                    recus++;
                }
                j.cartesAchetees += recus;
                global.stats.achatsLibrairie += recus;
                global.stats.montantVentes += op.prixUnitaire * op.quantite;
                t.type = "ACHAT";
                t.montant = op.prixUnitaire * op.quantite;
                t.details = "Achat à la librairie à " + argent(op.prixUnitaire) + " l'unité";
                ecouteurs.forEach(e -> e.librairieModifiee());
                int n = recus;
                ecouteurs.forEach(e -> e.message(id, "Vous avez acheté " + n + " carte(s) "
                        + (d == null ? "" : d.nom + " " + d.rarete.libelle + " ") + "pour " + argent(t.montant) + ".", false));
            }
            case ACHAT_BOOSTER -> {
                j.boostersALivrer += op.quantite;
                global.stats.boostersVendus += op.quantite;
                global.stats.montantVentes += op.prixUnitaire * op.quantite;
                t.type = "ACHAT_BOOSTER";
                t.montant = op.prixUnitaire * op.quantite;
                t.details = op.quantite + " booster(s)";
                joueursModifies.add(id);
                ecouteurs.forEach(e -> e.boostersALivrer(id));
            }
            case ECHANGE -> {
                UUID idB = uuid(op.autre);
                JoueurData b = joueur(idB, op.autreNom);
                List<Exemplaire> versB = new ArrayList<>();
                List<Exemplaire> versA = new ArrayList<>();
                for (long s : op.series) { Exemplaire e = j.trouver(s); if (e != null) versB.add(e); }
                for (long s : op.seriesRetour) { Exemplaire e = b.trouver(s); if (e != null) versA.add(e); }
                for (Exemplaire e : versB) { j.cartes.remove(e); donnerAJoueur(idB, b, e, "echange"); t.series.add(e.serie); t.cartes.add(e.carte); }
                for (Exemplaire e : versA) { b.cartes.remove(e); donnerAJoueur(id, j, e, "echange"); t.seriesRetour.add(e.serie); t.cartesRetour.add(e.carte); }
                j.echanges++;
                b.echanges++;
                global.stats.echanges++;
                t.type = "ECHANGE";
                t.autre = b.uuid;
                t.autreNom = b.nom;
                for (OperationEnAttente.MouvementJournal m : op.mouvements) {
                    if (j.uuid.equals(m.de)) t.montant += m.montant; else t.montantRetour += m.montant;
                }
                joueursModifies.add(id);
                joueursModifies.add(idB);
                String resume = "Échange effectué entre " + j.nom + " et " + b.nom + ".";
                ecouteurs.forEach(e -> e.message(id, resume, false));
                ecouteurs.forEach(e -> e.message(idB, resume, false));
                notifierCollection(idB);
            }
        }
        journaliser(t);
        sauver();
        notifierCollection(id);
    }

    // =================================================================== bourse interne

    public long soldeInterne(UUID id) {
        JoueurData j = joueurs.get(id);
        return j == null ? 0 : j.bourse;
    }

    private final class BourseInterne implements Monnaie {
        @Override
        public CompletableFuture<Resultat<Void>> appliquer(Mouvement m) {
            String tx = m.tx().toString();
            if (global.txBourse.contains(tx)) return CompletableFuture.completedFuture(Resultat.ok(null));
            if (m.montant() < 0 || m.montant() > MONTANT_MAX) return CompletableFuture.completedFuture(Resultat.echec("Montant invalide."));
            JoueurData de = m.de() == null ? null : joueur(m.de(), null);
            JoueurData vers = m.vers() == null ? null : joueur(m.vers(), null);
            if (de != null && de.bourse < m.montant()) {
                return CompletableFuture.completedFuture(Resultat.echec("Fonds insuffisants : " + de.nom + " ne dispose que de "
                        + argent(de.bourse) + " (il faut " + argent(m.montant()) + ")."));
            }
            if (de != null) { de.bourse -= m.montant(); joueursModifies.add(m.de()); }
            if (vers != null) { vers.bourse = Math.min(Long.MAX_VALUE / 4, vers.bourse + m.montant()); joueursModifies.add(m.vers()); }
            global.txBourse.add(tx);
            while (global.txBourse.size() > MAX_TX_BOURSE) {
                Iterator<String> it = global.txBourse.iterator();
                it.next();
                it.remove();
            }
            globalModifie = true;
            return CompletableFuture.completedFuture(Resultat.ok(null));
        }

        @Override
        public CompletableFuture<Long> solde(UUID joueur, String nom) {
            return CompletableFuture.completedFuture(soldeInterne(joueur));
        }

        @Override
        public String nom() { return "Bourse interne Citizen Carte"; }
    }

    // =================================================================== administration

    public Resultat<List<Exemplaire>> adminDonner(UUID id, String nom, String carte, int n, String admin) {
        CarteDef d = catalogue.get(carte);
        if (d == null) return Resultat.echec("Carte inconnue : " + carte);
        if (n < 1 || n > 1000) return Resultat.echec("Quantité invalide (1 à 1000).");
        JoueurData j = joueur(id, nom);
        Transaction t = new Transaction();
        t.type = "ADMIN_DON";
        t.joueur = j.uuid;
        t.joueurNom = j.nom;
        t.details = "Par " + admin;
        List<Exemplaire> l = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Exemplaire e = nouvelExemplaire(carte, "admin");
            donnerAJoueur(id, j, e, "admin");
            l.add(e);
            t.series.add(e.serie);
            t.cartes.add(carte);
        }
        journaliser(t);
        sauver();
        notifierCollection(id);
        return Resultat.ok(l);
    }

    public Resultat<Integer> adminRetirer(UUID id, String carte, int n, String admin) {
        JoueurData j = joueurs.get(id);
        if (j == null) return Resultat.echec("Ce joueur n'a aucune collection.");
        if (n < 1) return Resultat.echec("Quantité invalide.");
        List<Exemplaire> dispo = disponibles(j, carte);
        if (dispo.isEmpty()) return Resultat.echec("Aucun exemplaire libre de " + carte + " (les cartes engagées dans une opération ne peuvent pas être retirées).");
        int k = Math.min(n, dispo.size());
        Transaction t = new Transaction();
        t.type = "ADMIN_RETRAIT";
        t.joueur = j.uuid;
        t.joueurNom = j.nom;
        t.details = "Par " + admin;
        for (int i = 0; i < k; i++) {
            j.cartes.remove(dispo.get(i));
            t.series.add(dispo.get(i).serie);
            t.cartes.add(carte);
        }
        joueursModifies.add(id);
        journaliser(t);
        sauver();
        notifierCollection(id);
        return Resultat.ok(k);
    }

    public Resultat<Integer> adminStock(String carte, int delta, String admin) {
        CarteDef d = catalogue.get(carte);
        if (d == null) return Resultat.echec("Carte inconnue : " + carte);
        if (delta == 0 || Math.abs(delta) > 10_000) return Resultat.echec("Quantité invalide.");
        Transaction t = new Transaction();
        t.type = delta > 0 ? "ADMIN_STOCK_AJOUT" : "ADMIN_STOCK_RETRAIT";
        t.details = "Par " + admin;
        int fait = 0;
        if (delta > 0) {
            for (int i = 0; i < delta; i++) {
                Exemplaire e = nouvelExemplaire(carte, LIBRAIRIE);
                global.stock.add(e);
                t.series.add(e.serie);
                t.cartes.add(carte);
                fait++;
            }
        } else {
            List<Exemplaire> l = stockLibre(carte);
            for (int i = 0; i < Math.min(-delta, l.size()); i++) {
                global.stock.remove(l.get(i));
                t.series.add(l.get(i).serie);
                t.cartes.add(carte);
                fait++;
            }
        }
        globalModifie = true;
        journaliser(t);
        sauver();
        ecouteurs.forEach(e -> e.librairieModifiee());
        return Resultat.ok(fait);
    }

    public Resultat<Long> adminBourse(UUID id, String nom, long delta, String admin) {
        JoueurData j = joueur(id, nom);
        if (j.bourse + delta < 0) return Resultat.echec(j.nom + " n'a que " + argent(j.bourse) + " dans sa bourse interne.");
        j.bourse += delta;
        joueursModifies.add(id);
        Transaction t = new Transaction();
        t.type = "ADMIN_BOURSE";
        t.joueur = j.uuid;
        t.joueurNom = j.nom;
        t.montant = delta;
        t.details = "Par " + admin;
        journaliser(t);
        sauver();
        return Resultat.ok(j.bourse);
    }

    /** Crée ou modifie une carte. L'identifiant ne change jamais. */
    public Resultat<CarteDef> adminCarte(CarteDef nouvelle, String admin) {
        if (nouvelle == null) return Resultat.echec("Carte vide.");
        CarteDef c = nouvelle.copie();
        String err = c.valider();
        if (err != null) return Resultat.echec(err);
        boolean existe = false;
        for (int i = 0; i < definitions.size(); i++) {
            if (definitions.get(i).id.equals(c.id)) {
                definitions.set(i, c);
                existe = true;
            }
        }
        if (!existe) definitions.add(c);
        catalogue = new Catalogue(definitions);
        stockage.sauverCartes(definitions);
        Transaction t = new Transaction();
        t.type = existe ? "ADMIN_CARTE_MODIF" : "ADMIN_CARTE_AJOUT";
        t.cartes.add(c.id);
        t.details = "Par " + admin;
        journaliser(t);
        sauver();
        ecouteurs.forEach(e -> e.catalogueModifie());
        return Resultat.ok(c);
    }

    /** Supprime une carte seulement si aucun exemplaire n'existe ; sinon elle est désactivée. */
    public Resultat<String> adminSupprimerCarte(String id, String admin) {
        CarteDef d = catalogue.get(id);
        if (d == null) return Resultat.echec("Carte inconnue : " + id);
        boolean existe = global.stock.stream().anyMatch(e -> e.carte.equals(id));
        for (JoueurData j : joueurs.values()) {
            if (existe) break;
            existe = j.cartes.stream().anyMatch(e -> e.carte.equals(id))
                    || (j.boosterEnAttente != null && j.boosterEnAttente.cartes.stream().anyMatch(e -> e.carte.equals(id)));
        }
        if (existe) {
            CarteDef c = d.copie();
            c.active = false;
            adminCarte(c, admin);
            return Resultat.ok("Des exemplaires existent : la carte est désactivée (elle ne sort plus des boosters).");
        }
        definitions.removeIf(c -> c.id.equals(id));
        catalogue = new Catalogue(definitions);
        stockage.sauverCartes(definitions);
        ecouteurs.forEach(e -> e.catalogueModifie());
        return Resultat.ok("Carte supprimée.");
    }

    public Resultat<Reglages> adminReglages(Reglages r, String admin) {
        if (r == null) return Resultat.echec("Réglages vides.");
        String err = r.valider();
        if (err != null) return Resultat.echec(err);
        reglages = r;
        stockage.sauverReglages(r);
        Transaction t = new Transaction();
        t.type = "ADMIN_REGLAGES";
        t.details = "Par " + admin;
        journaliser(t);
        sauver();
        ecouteurs.forEach(e -> e.catalogueModifie());
        ecouteurs.forEach(e -> e.librairieModifiee());
        return Resultat.ok(r);
    }

    /** Recharge cartes.json et reglages.json modifiés à la main. */
    public String adminRecharger() {
        Reglages r = stockage.chargerReglages();
        if (r != null && r.valider() == null) reglages = r;
        List<CarteDef> defs = stockage.chargerCartes();
        int n = 0;
        if (defs != null) {
            List<CarteDef> v = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            for (CarteDef d : defs) if (d != null && d.valider() == null && ids.add(d.id)) v.add(d);
            definitions = v;
            catalogue = new Catalogue(definitions);
            n = v.size();
        }
        ecouteurs.forEach(e -> e.catalogueModifie());
        ecouteurs.forEach(e -> e.librairieModifiee());
        return n + " cartes chargées.";
    }

    public List<Transaction> transactions(String filtreUuid, int max) {
        List<Transaction> out = new ArrayList<>();
        Iterator<Transaction> it = recentes.descendingIterator();
        while (it.hasNext() && out.size() < max) {
            Transaction t = it.next();
            if (filtreUuid == null || t.concerne(filtreUuid)) out.add(t);
        }
        return out;
    }

    public List<CarteDef> definitions() { return new ArrayList<>(definitions); }

    // =================================================================== catalogue en ligne

    /** Cartes en ligne valides jamais ajoutées sur ce serveur. */
    public List<CarteDef> nouvellesCartesDistantes(List<CarteDef> distantes) {
        List<CarteDef> l = new ArrayList<>();
        if (distantes == null) return l;
        Set<String> vus = new HashSet<>();
        for (CarteDef d : distantes) {
            if (d == null) continue;
            CarteDef c = d.copie();
            if (c.valider() != null || !vus.add(c.id)) continue;
            boolean connue = global.distantsConnus.contains(c.id);
            int appliquee = global.distantsVersions.getOrDefault(c.id, 0);
            if (!connue) l.add(c);
            else if (c.version > appliquee && catalogue.get(c.id) != null) l.add(c); // mise à jour (pas si l'admin l'a supprimée)
            else if (c.version > appliquee) { global.distantsVersions.put(c.id, c.version); globalModifie = true; }
        }
        return l;
    }

    /** Ajoute une carte du catalogue en ligne (une seule fois ; une carte qui existe déjà n'est pas modifiée). */
    public Resultat<CarteDef> ajouterCarteDistante(CarteDef d) {
        if (d == null) return Resultat.echec("Carte vide.");
        CarteDef c = d.copie();
        String err = c.valider();
        if (err != null) return Resultat.echec(err);
        boolean connue = global.distantsConnus.contains(c.id);
        int appliquee = global.distantsVersions.getOrDefault(c.id, 0);
        global.distantsConnus.add(c.id);
        global.distantsVersions.put(c.id, Math.max(appliquee, c.version));
        globalModifie = true;
        CarteDef locale = catalogue.get(c.id);
        if (locale != null) {
            if (connue && c.version <= appliquee || !connue && c.version <= 0) {
                sauver();
                return Resultat.ok(locale);
            }
            // mise à jour : textes, illustration et rareté du catalogue ; réglages de l'admin conservés
            CarteDef m = c.copie();
            m.active = locale.active;
            m.poids = locale.poids;
            m.prixRachat = locale.prixRachat;
            m.prixRevente = locale.prixRevente;
            log.accept("Carte mise à jour depuis le catalogue en ligne : " + c.id + " (version " + c.version + ")");
            return adminCarte(m, "catalogue en ligne");
        }
        log.accept("Nouvelle carte du catalogue en ligne : " + c.id);
        return adminCarte(c, "catalogue en ligne");
    }

    public int exemplairesEnCirculation(String carte) {
        int n = 0;
        for (JoueurData j : joueurs.values()) n += j.compter(carte);
        return n;
    }
}
