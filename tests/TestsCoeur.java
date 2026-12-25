import fr.citizen.carte.core.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/** Tests du cœur logique (sans Minecraft). Lancer : voir tests/lancer.sh */
public class TestsCoeur {
    static int ok, ko;
    static long temps = 1_000_000;

    static void verifier(boolean cond, String nom) {
        if (cond) { ok++; } else { ko++; System.out.println("ÉCHEC : " + nom); }
    }

    static CarteService service(Path dir, Monnaie m) {
        JsonStockage st = new JsonStockage(dir.resolve("config"), dir.resolve("monde"), s -> System.out.println("  [log] " + s));
        CarteService s = new CarteService(st, Runnable::run, new java.util.SplittableRandom(42), () -> temps, s2 -> System.out.println("  [log] " + s2));
        s.charger();
        if (m != null) s.utiliserMonnaie(m);
        return s;
    }

    static CarteDef withPoids(CarteDef c, int p) { c.poids = p; return c; }

    static <T> Resultat<T> sync(java.util.function.Consumer<java.util.function.Consumer<Resultat<T>>> f) {
        AtomicReference<Resultat<T>> r = new AtomicReference<>();
        f.accept(r::set);
        return r.get();
    }

    public static void main(String[] a) throws Exception {
        Path dir = Files.createTempDirectory("cc");
        UUID alice = UUID.randomUUID(), bob = UUID.randomUUID();
        CarteService s = service(dir, null);

        // --- catalogue par défaut
        verifier(s.catalogue().taille() == 22, "22 cartes par défaut");

        // --- probabilités
        Reglages r = s.reglages();
        Map<Rarete, Double> p = r.probabilitesFinales();
        verifier(Math.abs(p.get(Rarete.EPIQUE) - 5) < 1e-9 && Math.abs(p.get(Rarete.RARE) - 15) < 1e-9
                && Math.abs(p.get(Rarete.CLASSIQUE) - 80) < 1e-9, "taux 5/15/70+10");
        Map<Rarete, Integer> cpt = new EnumMap<>(Rarete.class);
        java.util.SplittableRandom rnd = new java.util.SplittableRandom(1);
        for (int i = 0; i < 200_000; i++) cpt.merge(Tirage.tirerRarete(r, s.catalogue(), rnd), 1, Integer::sum);
        verifier(Math.abs(cpt.get(Rarete.EPIQUE) / 2000.0 - 5) < 0.3, "tirage épique ≈ 5 % (" + cpt.get(Rarete.EPIQUE) / 2000.0 + ")");
        verifier(Math.abs(cpt.get(Rarete.RARE) / 2000.0 - 15) < 0.5, "tirage rare ≈ 15 %");
        Reglages r2 = JsonStockage.GSON.fromJson(JsonStockage.GSON.toJson(r), Reglages.class);
        r2.resteAttribueA = "AUCUNE";
        verifier(r2.valider() == null && Math.abs(r2.probabilitesFinales().get(Rarete.EPIQUE) - 5 / 0.9) < 1e-9, "reste non attribué -> normalisé");
        r2.tauxEpique = -1;
        verifier(r2.valider() != null, "taux négatif refusé");

        // --- booster
        Resultat<List<Exemplaire>> b = s.ouvrirBooster(alice, "Alice");
        verifier(b.reussi() && b.valeur().size() == 5, "booster = 5 cartes");
        verifier(s.ouvrirBooster(alice, "Alice").erreur() != null, "pas de second booster tant que le premier n'est pas récupéré");
        verifier(s.joueurSiExiste(alice).cartes.isEmpty(), "cartes en attente, pas encore dans le deck");
        Resultat<List<Exemplaire>> rec = s.recupererBooster(alice);
        verifier(rec.reussi() && s.joueurSiExiste(alice).cartes.size() == 5, "récupération -> 5 cartes au deck");
        verifier(!s.recupererBooster(alice).reussi(), "récupération double impossible");
        Set<Long> series = new HashSet<>();
        for (Exemplaire e : s.joueurSiExiste(alice).cartes) series.add(e.serie);
        verifier(series.size() == 5, "numéros de série uniques");

        // --- vente partielle d'exemplaires
        s.adminDonner(alice, "Alice", "guts_freaks_classique", 3, "test");
        int avant = s.joueurSiExiste(alice).compter("guts_freaks_classique");
        long prix = s.prixRachat(s.catalogue().get("guts_freaks_classique"));
        Resultat<Long> v = sync(f -> s.vendre(alice, "Alice", "guts_freaks_classique", 2, prix, f));
        verifier(v.reussi() && v.valeur() == prix * 2, "vente de 2 exemplaires");
        verifier(s.joueurSiExiste(alice).compter("guts_freaks_classique") == avant - 2, "les autres exemplaires restent");
        verifier(s.soldeInterne(alice) == prix * 2, "bourse créditée");
        verifier(!sync((java.util.function.Consumer<java.util.function.Consumer<Resultat<Long>>>) f -> s.vendre(alice, "Alice", "guts_freaks_classique", 5, prix, f)).reussi(), "vente au-delà du possédé refusée");
        verifier(!sync((java.util.function.Consumer<java.util.function.Consumer<Resultat<Long>>>) f -> s.vendre(alice, "Alice", "guts_freaks_classique", 1, prix + 1, f)).reussi(), "prix modifié détecté");
        verifier(s.stockParCarte().get("guts_freaks_classique") == 2, "librairie a 2 exemplaires");

        // --- achat par un autre joueur
        long pv = s.prixRevente(s.catalogue().get("guts_freaks_classique"));
        verifier(!sync((java.util.function.Consumer<java.util.function.Consumer<Resultat<Long>>>) f -> s.acheter(bob, "Bob", "guts_freaks_classique", 1, pv, f)).reussi(), "Bob sans argent ne peut acheter");
        s.adminBourse(bob, "Bob", 1000, "test");
        Resultat<Long> ach = sync(f -> s.acheter(bob, "Bob", "guts_freaks_classique", 2, pv, f));
        verifier(ach.reussi() && s.joueurSiExiste(bob).compter("guts_freaks_classique") == 2, "Bob achète les 2 exemplaires");
        verifier(s.soldeInterne(bob) == 1000 - 2 * pv, "Bob débité");
        verifier(s.stockParCarte().get("guts_freaks_classique") == 0, "stock vide");
        verifier(!sync((java.util.function.Consumer<java.util.function.Consumer<Resultat<Long>>>) f -> s.acheter(bob, "Bob", "guts_freaks_classique", 1, pv, f)).reussi(), "pas de vente sans stock");
        verifier(s.joueurSiExiste(bob).decouvertes.contains("guts_freaks_classique"), "découverte via achat");

        // --- stock illimité
        Reglages r3 = JsonStockage.GSON.fromJson(JsonStockage.GSON.toJson(s.reglages()), Reglages.class);
        r3.stockIllimite = true;
        s.adminReglages(r3, "test");
        verifier(sync((java.util.function.Consumer<java.util.function.Consumer<Resultat<Long>>>) f -> s.acheter(bob, "Bob", "rheos_yamato_epique", 1, s.prixRevente(s.catalogue().get("rheos_yamato_epique")), f)).reussi(), "stock illimité");
        r3.stockIllimite = false;
        s.adminReglages(r3, "test");

        // --- échange cartes + argent
        s.adminBourse(alice, "Alice", 500, "test");
        long cA = s.joueurSiExiste(alice).cartes.get(0).serie;
        long cB = s.joueurSiExiste(bob).cartes.get(0).serie;
        Resultat<Proposition> pr = s.proposer(alice, "Alice", bob, "Bob", List.of(cA), List.of(cB), 100, 0);
        verifier(pr.reussi(), "proposition envoyée");
        verifier(s.estReserve(cA), "carte proposée réservée");
        Exemplaire exA = s.joueurSiExiste(alice).trouver(cA);
        verifier(!sync((java.util.function.Consumer<java.util.function.Consumer<Resultat<Long>>>) f -> s.vendre(alice, "Alice", exA.carte, s.joueurSiExiste(alice).compter(exA.carte), s.prixRachat(s.catalogue().get(exA.carte)), f)).reussi(),
                "carte réservée non vendable");
        verifier(!s.proposer(alice, "Alice", bob, "Bob", List.of(cA), List.of(), 0, 0).reussi(), "pas de double engagement");
        verifier(!s.refuser(alice, pr.valeur().id).reussi(), "l'expéditeur ne peut pas accepter/refuser");
        long soldeA = s.soldeInterne(alice), soldeB = s.soldeInterne(bob);
        Resultat<Proposition> acc = sync(f -> s.accepter(bob, pr.valeur().id, f));
        verifier(acc.reussi(), "échange accepté : " + acc);
        verifier(s.joueurSiExiste(bob).trouver(cA) != null && s.joueurSiExiste(alice).trouver(cB) != null, "cartes échangées");
        verifier(s.joueurSiExiste(alice).trouver(cA) == null && s.joueurSiExiste(bob).trouver(cB) == null, "pas de duplication");
        verifier(s.soldeInterne(alice) == soldeA - 100 && s.soldeInterne(bob) == soldeB + 100, "argent transféré");
        verifier(!s.estReserve(cA) && !s.estReserve(cB), "réservations libérées");
        verifier(!sync((java.util.function.Consumer<java.util.function.Consumer<Resultat<Proposition>>>) f -> s.accepter(bob, pr.valeur().id, f)).reussi(), "pas de double acceptation");

        // --- échange refusé faute d'argent
        long cA2 = s.joueurSiExiste(alice).cartes.get(0).serie;
        Resultat<Proposition> pr2 = s.proposer(alice, "Alice", bob, "Bob", List.of(cA2), List.of(), 0, 999_999);
        Resultat<Proposition> acc2 = sync(f -> s.accepter(bob, pr2.valeur().id, f));
        verifier(!acc2.reussi() && s.joueurSiExiste(alice).trouver(cA2) != null && !s.estReserve(cA2), "fonds insuffisants -> rien ne bouge");

        // --- expiration
        long cA3 = s.joueurSiExiste(alice).cartes.get(0).serie;
        s.proposer(alice, "Alice", bob, "Bob", List.of(cA3), List.of(), 0, 0);
        temps += 400_000;
        s.tick();
        verifier(!s.estReserve(cA3) && s.propositionsRecues(bob).isEmpty(), "proposition expirée libérée");

        // --- persistance + redémarrage
        int nA = s.joueurSiExiste(alice).cartes.size(), nB = s.joueurSiExiste(bob).cartes.size();
        long bA = s.soldeInterne(alice);
        s.sauver();
        s.stockage().vider();
        CarteService s2 = service(dir, null);
        verifier(s2.joueurSiExiste(alice).cartes.size() == nA && s2.joueurSiExiste(bob).cartes.size() == nB, "collections rechargées");
        verifier(s2.soldeInterne(alice) == bA, "bourse rechargée");
        Exemplaire neuf = s2.adminDonner(alice, "Alice", "alistair_veyr_rare", 1, "t").valeur().get(0);
        verifier(neuf.serie > series.stream().mapToLong(x -> x).max().getAsLong(), "compteur de séries conservé");

        // --- booster en attente survit au redémarrage
        s2.ouvrirBooster(bob, "Bob");
        s2.stockage().vider();
        CarteService s3 = service(dir, null);
        verifier(s3.boosterEnAttente(bob) != null && s3.boosterEnAttente(bob).size() == 5, "booster en attente conservé");

        // --- résolution de doublon au chargement
        s3.sauver(); s3.stockage().vider();
        Path fa = dir.resolve("monde/joueurs/" + alice + ".json");
        JoueurData ja = JsonStockage.GSON.fromJson(Files.readString(fa), JoueurData.class);
        Exemplaire copie = ja.cartes.get(0);
        EtatGlobal g = JsonStockage.GSON.fromJson(Files.readString(dir.resolve("monde/global.json")), EtatGlobal.class);
        Exemplaire dup = JsonStockage.GSON.fromJson(JsonStockage.GSON.toJson(copie), Exemplaire.class);
        dup.version = copie.version + 1000;
        g.stock.add(dup);
        Files.writeString(dir.resolve("monde/global.json"), JsonStockage.GSON.toJson(g));
        CarteService s4 = service(dir, null);
        verifier(s4.joueurSiExiste(alice).trouver(copie.serie) == null && s4.stockParCarte().get(copie.carte) >= 1, "doublon résolu (version la plus récente)");

        // --- monnaie asynchrone avec échec au 2e mouvement : compensation
        Path dir2 = Files.createTempDirectory("cc2");
        List<String> appliques = new ArrayList<>();
        Set<UUID> deja = new HashSet<>();
        Map<UUID, Long> soldes = new HashMap<>();
        boolean[] panne = {false};
        Monnaie fausse = new Monnaie() {
            public CompletableFuture<Resultat<Void>> appliquer(Mouvement m) {
                if (panne[0]) return CompletableFuture.completedFuture(Resultat.indisponible("panne"));
                if (deja.contains(m.tx())) return CompletableFuture.completedFuture(Resultat.ok(null));
                if (m.de() != null && soldes.getOrDefault(m.de(), 0L) < m.montant())
                    return CompletableFuture.completedFuture(Resultat.echec("Fonds insuffisants"));
                deja.add(m.tx());
                if (m.de() != null) soldes.merge(m.de(), -m.montant(), Long::sum);
                if (m.vers() != null) soldes.merge(m.vers(), m.montant(), Long::sum);
                appliques.add(m.motif());
                return CompletableFuture.supplyAsync(() -> Resultat.ok(null));
            }
            public CompletableFuture<Long> solde(UUID j, String n) { return CompletableFuture.completedFuture(soldes.getOrDefault(j, 0L)); }
            public String nom() { return "fausse"; }
        };
        CarteService t = service(dir2, fausse);
        t.adminDonner(alice, "Alice", "guts_freaks_rare", 1, "t");
        t.adminDonner(bob, "Bob", "rheos_yamato_rare", 1, "t");
        soldes.put(alice, 50L); // Alice paie 50 -> ok ; Bob doit payer 80 mais n'a que 50 -> compensation
        long sa = t.joueurSiExiste(alice).cartes.get(0).serie, sb = t.joueurSiExiste(bob).cartes.get(0).serie;
        Resultat<Proposition> px = t.proposer(alice, "Alice", bob, "Bob", List.of(sa), List.of(sb), 50, 80);
        AtomicReference<Resultat<Proposition>> res = new AtomicReference<>();
        t.accepter(bob, px.valeur().id, res::set);
        Thread.sleep(300);
        verifier(res.get() != null && !res.get().reussi(), "échec du 2e mouvement");
        verifier(soldes.get(alice) == 50L && soldes.getOrDefault(bob, 0L) == 0L, "1er mouvement remboursé");
        verifier(t.joueurSiExiste(alice).trouver(sa) != null && t.joueurSiExiste(bob).trouver(sb) != null, "cartes inchangées");
        verifier(t.etat().operations.isEmpty() && !t.estReserve(sa) && !t.estReserve(sb), "opération close, cartes libérées");

        // --- banque en panne : l'opération reste journalisée et reprend après redémarrage
        soldes.put(bob, 1000L);
        panne[0] = true;
        long prixR = t.prixRevente(t.catalogue().get("guts_freaks_rare"));
        t.adminStock("guts_freaks_rare", 1, "t");
        AtomicReference<Resultat<Long>> r4 = new AtomicReference<>();
        t.acheter(bob, "Bob", "guts_freaks_rare", 1, prixR, r4::set);
        Thread.sleep(200);
        verifier(r4.get() != null && !r4.get().reussi() && t.etat().operations.size() == 1, "op en attente pendant la panne");
        verifier(t.stockParCarte().get("guts_freaks_rare") == 0, "exemplaire réservé (invisible en stock)");
        t.sauver(); t.stockage().vider();
        panne[0] = false;
        CarteService t2 = service(dir2, fausse);
        t2.reprendreOperations();
        Thread.sleep(300);
        verifier(t2.etat().operations.isEmpty() && t2.joueurSiExiste(bob).compter("guts_freaks_rare") == 1, "achat finalisé après reprise");
        verifier(soldes.get(bob) == 1000L - prixR, "débit unique");
        t2.reprendreOperations();
        Thread.sleep(200);
        verifier(soldes.get(bob) == 1000L - prixR, "rejouer ne débite pas deux fois");

        // --- nouvelle carte de base après mise à jour : ajoutée une fois, pas recréée si supprimée
        Path dir3 = Files.createTempDirectory("cc3");
        CarteService u = service(dir3, null);
        u.adminSupprimerCarte("gundam_devaureal_epique", "t");
        u.etat().defautsConnus.remove("harald_stormgard_rare");
        u.adminSupprimerCarte("harald_stormgard_rare", "t");
        u.sauver(); u.stockage().vider();
        CarteService u2 = service(dir3, null);
        verifier(u2.catalogue().get("gundam_devaureal_epique") == null, "carte supprimée non recréée");
        verifier(u2.catalogue().get("harald_stormgard_rare") != null, "nouvelle carte de base ajoutée");

        // --- catalogue en ligne : ajout à chaud, une seule fois
        CarteDef dist = u2.catalogue().get("saphira_rare").copie();
        dist.id = "carte_en_ligne_rare"; dist.personnage = "en_ligne"; dist.nom = "Carte en ligne";
        java.util.List<CarteDef> nv2 = u2.nouvellesCartesDistantes(java.util.List.of(dist, u2.catalogue().get("saphira_rare")));
        verifier(nv2.size() == 2, "cartes en ligne non encore connues");
        verifier(u2.ajouterCarteDistante(nv2.get(0)).reussi() && u2.catalogue().get("carte_en_ligne_rare") != null, "carte en ligne ajoutée à chaud");
        u2.ajouterCarteDistante(nv2.get(1));
        u2.adminSupprimerCarte("carte_en_ligne_rare", "t");
        verifier(u2.nouvellesCartesDistantes(java.util.List.of(dist)).isEmpty(), "carte en ligne supprimée non recréée");

        // --- catalogue en ligne : mise à jour d'une carte existante (version plus élevée)
        CarteDef maj = u2.catalogue().get("rheos_yamato_rare").copie();
        u2.adminCarte(withPoids(maj, 7), "t");
        CarteDef maj2 = u2.catalogue().get("rheos_yamato_rare").copie();
        maj2.titre = "Nouveau titre"; maj2.version = 5; maj2.poids = 1;
        verifier(u2.nouvellesCartesDistantes(java.util.List.of(maj2)).size() == 1, "mise à jour détectée");
        u2.ajouterCarteDistante(maj2);
        verifier("Nouveau titre".equals(u2.catalogue().get("rheos_yamato_rare").titre), "carte mise à jour");
        verifier(u2.catalogue().get("rheos_yamato_rare").poids == 7, "réglages admin conservés");
        verifier(u2.nouvellesCartesDistantes(java.util.List.of(maj2)).isEmpty(), "pas de mise à jour en double");

        // --- admin carte
        CarteDef nv = t2.catalogue().get("guts_freaks_rare").copie();
        nv.id = "nouvelle_carte_epique"; nv.personnage = "nouveau"; nv.rarete = Rarete.EPIQUE;
        verifier(t2.adminCarte(nv, "t").reussi() && t2.catalogue().get("nouvelle_carte_epique") != null, "ajout d'une carte");
        nv.id = "Bad Id";
        verifier(!t2.adminCarte(nv, "t").reussi(), "identifiant invalide refusé");
        verifier(t2.adminSupprimerCarte("guts_freaks_rare", "t").valeur().contains("désactivée"), "carte possédée -> désactivée");
        verifier(!t2.catalogue().get("guts_freaks_rare").active, "désactivée");

        // --- vues
        Vues.Catalogue vc = Vues.catalogue(t2, t2.joueurSiExiste(bob), false, img -> "h");
        long masques = vc.cartes.stream().filter(c -> c.masque).count();
        verifier(masques > 0 && vc.cartes.stream().filter(c -> c.masque).allMatch(c -> c.nom.equals("???") && c.lore.isEmpty()), "cartes non découvertes masquées");
        String json = JsonStockage.GSON.toJson(Vues.collection(t2, t2.joueurSiExiste(bob)));
        verifier(json.contains("guts_freaks_rare"), "vue collection sérialisée");

        System.out.println("\nRésultat : " + ok + " réussis, " + ko + " échoués");
        System.exit(ko == 0 ? 0 : 1);
    }
}
