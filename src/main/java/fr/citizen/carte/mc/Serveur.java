package fr.citizen.carte.mc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.citizen.carte.core.CarteDef;
import fr.citizen.carte.core.CarteService;
import fr.citizen.carte.core.Exemplaire;
import fr.citizen.carte.core.JoueurData;
import fr.citizen.carte.core.JsonStockage;
import fr.citizen.carte.core.Monnaie;
import fr.citizen.carte.core.Proposition;
import fr.citizen.carte.core.Rarete;
import fr.citizen.carte.core.Reglages;
import fr.citizen.carte.core.Resultat;
import fr.citizen.carte.core.Transaction;
import fr.citizen.carte.core.Vues;
import fr.citizen.carte.reseau.ImageS2C;
import fr.citizen.carte.reseau.Reseau;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.random.RandomGenerator;

/** Partie serveur : relie le cœur du système aux joueurs Minecraft. Tout s'exécute sur le thread du serveur. */
public final class Serveur {
    private Serveur() { }

    private static MinecraftServer server;
    private static CarteService service;
    private static IllustrationsServeur illustrations;
    private static Monnaie monnaieEconomy;
    private static int ticks;
    private static int versionCatalogue;
    private static final Set<UUID> aSynchroniser = new HashSet<>();
    private static final Map<UUID, String> signatureCatalogue = new HashMap<>();
    private static final Map<UUID, long[]> limites = new HashMap<>();
    private static final Map<UUID, Presentoir> presentoirs = new HashMap<>();
    private static final Map<UUID, Long> dernierBooster = new HashMap<>();

    private record Presentoir(ResourceKey<Level> dimension, BlockPos pos) { }

    public static CarteService service() { return service; }

    public static IllustrationsServeur illustrations() { return illustrations; }

    public static boolean actif() { return service != null; }

    // =================================================================== cycle de vie

    public static void demarrer(MinecraftServer s) {
        server = s;
        java.nio.file.Path config = FMLPaths.CONFIGDIR.get().resolve("citizencarte");
        java.nio.file.Path donnees = s.getWorldPath(LevelResource.ROOT).resolve("citizencarte");
        JsonStockage stockage = new JsonStockage(config, donnees, m -> CitizenCarte.LOGGER.warn(m));
        illustrations = new IllustrationsServeur(stockage.illustrations());
        illustrations.initialiser();
        Executor principal = r -> {
            if (server.isSameThread()) r.run();
            else server.execute(r);
        };
        RandomGenerator rnd = new SecureRandom();
        service = new CarteService(stockage, principal, rnd, System::currentTimeMillis, m -> CitizenCarte.LOGGER.info(m));
        service.charger();
        service.ecouter(new Ecouteur());
        monnaieEconomy = null;
        aSynchroniser.clear();
        signatureCatalogue.clear();
        presentoirs.clear();
    }

    /** Choisit la monnaie selon les réglages (Citizen Economy si présent en mode AUTO). */
    public static void choisirMonnaie() {
        if (service == null) return;
        String mode = service.reglages().modeMonnaie;
        boolean eco = ModList.get().isLoaded("citizeneconomy");
        if (mode.equals("INTERNE") || (mode.equals("AUTO") && !eco)) {
            service.utiliserMonnaie(null);
        } else {
            if (monnaieEconomy == null) {
                try {
                    monnaieEconomy = new MonnaieCitizenEconomy();
                } catch (Throwable t) {
                    CitizenCarte.LOGGER.warn("Citizen Carte : liaison avec Citizen Economy impossible, bourse interne utilisée", t);
                }
            }
            service.utiliserMonnaie(monnaieEconomy);
        }
        CitizenCarte.LOGGER.info("Citizen Carte : monnaie = {}", service.monnaie().nom());
    }

    public static void reprendre() {
        if (service != null) service.reprendreOperations();
    }

    public static void arreter() {
        if (service == null) return;
        service.sauver();
        service.stockage().fermer();
        service = null;
        server = null;
    }

    public static void tick() {
        if (service == null) return;
        if (++ticks % 20 == 0) {
            service.tick();
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) livrerBoosters(sp);
            CatalogueDistant.tick();
        }
        if (!aSynchroniser.isEmpty()) {
            List<UUID> l = new ArrayList<>(aSynchroniser);
            aSynchroniser.clear();
            for (UUID id : l) {
                ServerPlayer sp = server.getPlayerList().getPlayer(id);
                if (sp != null) synchroniser(sp, false);
            }
        }
    }

    public static void connexion(ServerPlayer sp) {
        if (service == null) return;
        String nom = sp.getGameProfile().getName();
        JoueurData j = service.joueur(sp.getUUID(), nom);
        signatureCatalogue.remove(sp.getUUID());
        if (j.boosterEnAttente != null) {
            Resultat<List<Exemplaire>> r = service.recupererBooster(sp.getUUID());
            if (r.reussi()) sp.sendSystemMessage(Component.literal("Les 5 cartes de votre dernier booster ont été ajoutées à votre collection.")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (service.reglages().donnerLivreConnexion && !j.livreRecu) {
            donner(sp, new ItemStack(Registre.LIVRE.get()));
            service.marquerLivreRecu(sp.getUUID(), nom);
            sp.sendSystemMessage(Component.literal("Vous avez reçu votre Livre de Collection Citizen : clic droit pour l'ouvrir.")
                    .withStyle(ChatFormatting.GOLD));
        }
        synchroniser(sp, true);
        livrerBoosters(sp);
        service.sauver();
    }

    public static void deconnexion(ServerPlayer sp) {
        if (service == null) return;
        service.deconnexion(sp.getUUID());
        limites.remove(sp.getUUID());
        presentoirs.remove(sp.getUUID());
        signatureCatalogue.remove(sp.getUUID());
        dernierBooster.remove(sp.getUUID());
    }

    private static void donner(ServerPlayer sp, ItemStack stack) {
        if (!sp.getInventory().add(stack) && !stack.isEmpty()) sp.drop(stack, false);
    }

    private static void livrerBoosters(ServerPlayer sp) {
        int n = service.boostersALivrer(sp.getUUID());
        if (n <= 0) return;
        donner(sp, new ItemStack(Registre.BOOSTER.get(), n));
        service.confirmerLivraisonBoosters(sp.getUUID(), n);
        sp.sendSystemMessage(Component.literal(n + " booster(s) Citizen ajouté(s) à votre inventaire.").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    // =================================================================== permissions et accès

    public static boolean estAdmin(ServerPlayer sp) {
        if (sp.hasPermissions(2)) return true;
        if (service == null) return false;
        for (String a : service.reglages().administrateurs) {
            if (a.equalsIgnoreCase(sp.getGameProfile().getName()) || a.equalsIgnoreCase(sp.getUUID().toString())) return true;
        }
        return false;
    }

    private static boolean accesLibrairie(ServerPlayer sp) {
        if (service.reglages().librairieAccesLibre || estAdmin(sp)) return true;
        Presentoir p = presentoirs.get(sp.getUUID());
        if (p == null || !sp.level().dimension().equals(p.dimension())) return false;
        if (sp.blockPosition().distSqr(p.pos()) > 64) return false;
        return sp.level().getBlockState(p.pos()).is(Registre.PRESENTOIR.get());
    }

    private static boolean limiter(ServerPlayer sp) {
        long now = System.currentTimeMillis();
        long[] l = limites.computeIfAbsent(sp.getUUID(), k -> new long[]{now, 0});
        if (now - l[0] > 1000) {
            l[0] = now;
            l[1] = 0;
        }
        return ++l[1] > 25;
    }

    // =================================================================== synchronisation

    private static String empreinte(String fichier) {
        return illustrations.empreinte(fichier);
    }

    public static void synchroniser(ServerPlayer sp, boolean tout) {
        JoueurData j = service.joueur(sp.getUUID(), sp.getGameProfile().getName());
        String sig = versionCatalogue + ":" + j.decouvertes.size() + ":" + estAdmin(sp);
        if (tout || !sig.equals(signatureCatalogue.get(sp.getUUID()))) {
            Reseau.envoyer(sp, "catalogue", Vues.catalogue(service, j, estAdmin(sp), Serveur::empreinte));
            signatureCatalogue.put(sp.getUUID(), sig);
        }
        Reseau.envoyer(sp, "collection", Vues.collection(service, j));
        envoyerPropositions(sp);
        envoyerSolde(sp);
        if (tout) Reseau.envoyer(sp, "librairie", Vues.librairie(service));
    }

    private static void envoyerSolde(ServerPlayer sp) {
        UUID id = sp.getUUID();
        service.monnaie().solde(id, sp.getGameProfile().getName()).whenComplete((v, ex) -> server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) return;
            JsonObject o = new JsonObject();
            o.addProperty("solde", ex != null || v == null ? -1 : v);
            Reseau.envoyer(p, "solde", o.toString());
        }));
    }

    private static void envoyerPropositions(ServerPlayer sp) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("recues", service.propositionsRecues(sp.getUUID()));
        m.put("envoyees", service.propositionsEnvoyees(sp.getUUID()));
        Reseau.envoyer(sp, "propositions", m);
    }

    public static void ouvrirEcran(ServerPlayer sp, String ecran) {
        if (service == null) return;
        if (ecran.equals("admin") && !estAdmin(sp)) {
            refus(sp, "Réservé aux administrateurs.");
            return;
        }
        if (ecran.equals("librairie") && !accesLibrairie(sp)) {
            refus(sp, "La librairie de cartes se trouve au présentoir de la librairie.");
            return;
        }
        synchroniser(sp, true);
        if (ecran.equals("admin")) envoyerAdmin(sp);
        JsonObject o = new JsonObject();
        o.addProperty("ecran", ecran);
        Reseau.envoyer(sp, "ouvrir", o.toString());
    }

    public static void ouvrirPresentoir(ServerPlayer sp, BlockPos pos) {
        presentoirs.put(sp.getUUID(), new Presentoir(sp.level().dimension(), pos.immutable()));
        sp.level().playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1F, 1F);
        ouvrirEcran(sp, "librairie");
    }

    private static void envoyerAdmin(ServerPlayer sp) {
        Reseau.envoyer(sp, "admin", Vues.admin(service, illustrations.fichiers()));
    }

    private static void refus(ServerPlayer sp, String message) {
        JsonObject o = new JsonObject();
        o.addProperty("texte", message);
        o.addProperty("erreur", true);
        Reseau.envoyer(sp, "notif", o.toString());
        sp.displayClientMessage(Component.literal(message).withStyle(ChatFormatting.RED), true);
    }

    private static void info(ServerPlayer sp, String message) {
        JsonObject o = new JsonObject();
        o.addProperty("texte", message);
        o.addProperty("erreur", false);
        Reseau.envoyer(sp, "notif", o.toString());
    }

    // =================================================================== boosters

    /** Ouverture d'un booster tenu en main. Renvoie true si le booster a été consommé. */
    public static boolean ouvrirBooster(ServerPlayer sp, InteractionHand main) {
        if (service == null) return false;
        long now = System.currentTimeMillis();
        Long dernier = dernierBooster.get(sp.getUUID());
        if (dernier != null && now - dernier < 500) return false;
        dernierBooster.put(sp.getUUID(), now);
        String err = service.verifierBooster(sp.getUUID());
        if (err != null) {
            refus(sp, err);
            List<Exemplaire> attente = service.boosterEnAttente(sp.getUUID());
            if (attente != null) envoyerBooster(sp, attente);
            return false;
        }
        ItemStack stack = sp.getItemInHand(main);
        if (!stack.is(Registre.BOOSTER.get()) || stack.isEmpty()) return false;
        stack.shrink(1);
        Resultat<List<Exemplaire>> r = service.ouvrirBooster(sp.getUUID(), sp.getGameProfile().getName());
        if (!r.reussi()) {
            donner(sp, new ItemStack(Registre.BOOSTER.get()));
            refus(sp, r.erreur());
            return false;
        }
        envoyerBooster(sp, r.valeur());
        boolean epique = false;
        for (Exemplaire e : r.valeur()) {
            CarteDef d = service.catalogue().get(e.carte);
            if (d != null && d.rarete == Rarete.EPIQUE) epique = true;
        }
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1F, 0.7F);
        if (epique) {
            sp.serverLevel().sendParticles(ParticleTypes.WITCH, sp.getX(), sp.getY() + 1.2, sp.getZ(), 40, 0.6, 0.8, 0.6, 0.05);
            sp.serverLevel().sendParticles(ParticleTypes.ENCHANT, sp.getX(), sp.getY() + 1.5, sp.getZ(), 60, 0.8, 0.8, 0.8, 0.6);
        }
        return true;
    }

    private static void envoyerBooster(ServerPlayer sp, List<Exemplaire> cartes) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("cartes", Vues.booster(cartes).cartes);
        List<Vues.Carte> fiches = new ArrayList<>();
        Set<String> vus = new HashSet<>();
        for (Exemplaire e : cartes) {
            CarteDef d = service.catalogue().get(e.carte);
            if (d != null && vus.add(d.id)) fiches.add(Vues.carte(service, d, Serveur::empreinte));
        }
        m.put("fiches", fiches);
        Reseau.envoyer(sp, "booster", m);
    }

    // =================================================================== actions des joueurs

    public static void action(ServerPlayer sp, String type, String json) {
        if (service == null) return;
        if (limiter(sp)) return;
        JsonObject o;
        try {
            JsonElement e = JsonParser.parseString(json == null || json.isEmpty() ? "{}" : json);
            o = e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
        } catch (RuntimeException e) {
            return;
        }
        UUID id = sp.getUUID();
        String nom = sp.getGameProfile().getName();
        try {
            if (type.startsWith("admin_")) {
                if (!estAdmin(sp)) {
                    refus(sp, "Réservé aux administrateurs.");
                    return;
                }
                actionAdmin(sp, type, o, json);
                return;
            }
            switch (type) {
                case "ouvrir" -> ouvrirEcran(sp, str(o, "ecran"));
                case "synchroniser" -> synchroniser(sp, true);
                case "booster_recuperer" -> {
                    Resultat<List<Exemplaire>> r = service.recupererBooster(id);
                    if (r.reussi()) {
                        sp.level().playSound(null, sp.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
                        info(sp, "5 cartes ajoutées à votre deck et à votre livre de collection.");
                    }
                }
                case "image" -> envoyerImage(sp, str(o, "cle"));
                case "vendre" -> {
                    if (!accesLibrairie(sp)) { refus(sp, "Vendez vos cartes au présentoir de la librairie."); return; }
                    service.vendre(id, nom, str(o, "carte"), entier(o, "quantite"), nombre(o, "prix"), r -> resultat(id, r, null));
                }
                case "acheter" -> {
                    if (!accesLibrairie(sp)) { refus(sp, "Achetez vos cartes au présentoir de la librairie."); return; }
                    service.acheter(id, nom, str(o, "carte"), entier(o, "quantite"), nombre(o, "prix"), r -> resultat(id, r, null));
                }
                case "acheter_booster" -> {
                    if (!accesLibrairie(sp)) { refus(sp, "Achetez vos boosters au présentoir de la librairie."); return; }
                    service.acheterBoosters(id, nom, entier(o, "quantite"), nombre(o, "prix"), r -> resultat(id, r, null));
                }
                case "joueurs" -> {
                    List<Vues.JoueurEnLigne> l = new ArrayList<>();
                    for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                        if (p == sp) continue;
                        Vues.JoueurEnLigne v = new Vues.JoueurEnLigne();
                        v.uuid = p.getUUID().toString();
                        v.nom = p.getGameProfile().getName();
                        l.add(v);
                    }
                    Reseau.envoyer(sp, "joueurs", l);
                }
                case "deck_autre" -> {
                    UUID autre = uuid(str(o, "uuid"));
                    ServerPlayer p = autre == null ? null : server.getPlayerList().getPlayer(autre);
                    if (p == null) { refus(sp, "Ce joueur n'est plus connecté."); return; }
                    Reseau.envoyer(sp, "deck_autre", Vues.deckAutre(service, autre, service.joueur(autre, p.getGameProfile().getName())));
                }
                case "proposer" -> {
                    UUID autre = uuid(str(o, "vers"));
                    ServerPlayer p = autre == null ? null : server.getPlayerList().getPlayer(autre);
                    if (p == null) { refus(sp, "Ce joueur n'est plus connecté."); return; }
                    Resultat<Proposition> r = service.proposer(id, nom, autre, p.getGameProfile().getName(),
                            series(o, "offre"), series(o, "demande"), nombre(o, "argentDe"), nombre(o, "argentVers"));
                    if (r.reussi()) info(sp, "Proposition envoyée à " + p.getGameProfile().getName() + ".");
                    else refus(sp, r.erreur());
                }
                case "accepter" -> service.accepter(id, nombre(o, "id"), r -> {
                    if (!r.reussi()) {
                        ServerPlayer p = server.getPlayerList().getPlayer(id);
                        if (p != null) refus(p, r.erreur());
                    }
                });
                case "refuser" -> { Resultat<Proposition> r = service.refuser(id, nombre(o, "id")); if (!r.reussi()) refus(sp, r.erreur()); }
                case "annuler" -> { Resultat<Proposition> r = service.annuler(id, nombre(o, "id")); if (!r.reussi()) refus(sp, r.erreur()); }
                case "transactions" -> Reseau.envoyer(sp, "transactions", service.transactions(id.toString(), 60));
                default -> { }
            }
        } catch (RuntimeException e) {
            CitizenCarte.LOGGER.warn("Citizen Carte : action {} de {} refusée", type, nom, e);
            refus(sp, "Action impossible.");
        }
    }

    private static <T> void resultat(UUID id, Resultat<T> r, String succes) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p == null) return;
        if (!r.reussi()) refus(p, r.erreur());
        else {
            if (succes != null) info(p, succes);
            p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.2F);
        }
        aSynchroniser.add(id);
    }

    private static void envoyerImage(ServerPlayer sp, String cle) {
        if (cle == null || !cle.matches("[0-9a-f]{40}")) return;
        byte[] b = illustrations.lire(cle);
        if (b == null) return;
        int total = (b.length + ImageS2C.TAILLE_PARTIE - 1) / ImageS2C.TAILLE_PARTIE;
        for (int i = 0; i < total; i++) {
            int debut = i * ImageS2C.TAILLE_PARTIE;
            byte[] part = java.util.Arrays.copyOfRange(b, debut, Math.min(b.length, debut + ImageS2C.TAILLE_PARTIE));
            PacketDistributor.sendToPlayer(sp, new ImageS2C(cle, i, total, part));
        }
    }

    // =================================================================== administration (interface)

    private static void actionAdmin(ServerPlayer sp, String type, JsonObject o, String json) {
        String admin = sp.getGameProfile().getName();
        switch (type) {
            case "admin_vue" -> envoyerAdmin(sp);
            case "admin_transactions" -> {
                String filtre = str(o, "joueur");
                UUID u = filtre == null || filtre.isEmpty() ? null : trouverJoueur(filtre);
                Reseau.envoyer(sp, "transactions_admin", service.transactions(u == null ? null : u.toString(), 150));
            }
            case "admin_carte" -> {
                CarteDef d = JsonStockage.GSON.fromJson(o.get("carte"), CarteDef.class);
                Resultat<CarteDef> r = service.adminCarte(d, admin);
                if (r.reussi()) info(sp, "Carte « " + r.valeur().nom + " » enregistrée.");
                else refus(sp, r.erreur());
                envoyerAdmin(sp);
            }
            case "admin_supprimer" -> {
                Resultat<String> r = service.adminSupprimerCarte(str(o, "id"), admin);
                if (r.reussi()) info(sp, r.valeur()); else refus(sp, r.erreur());
                envoyerAdmin(sp);
            }
            case "admin_reglages" -> {
                Reglages r = JsonStockage.GSON.fromJson(o.get("reglages"), Reglages.class);
                Resultat<Reglages> res = service.adminReglages(r, admin);
                if (res.reussi()) {
                    choisirMonnaie();
                    info(sp, "Réglages enregistrés.");
                } else refus(sp, res.erreur());
                envoyerAdmin(sp);
            }
            case "admin_stock" -> {
                Resultat<Integer> r = service.adminStock(str(o, "carte"), entier(o, "delta"), admin);
                if (!r.reussi()) refus(sp, r.erreur());
                envoyerAdmin(sp);
            }
            case "admin_donner", "admin_retirer", "admin_bourse", "admin_booster" -> {
                String cible = str(o, "joueur");
                UUID u = trouverJoueur(cible);
                if (u == null) { refus(sp, "Joueur inconnu : " + cible); return; }
                String nomCible = nomDe(u, cible);
                switch (type) {
                    case "admin_donner" -> {
                        Resultat<List<Exemplaire>> r = service.adminDonner(u, nomCible, str(o, "carte"), entier(o, "quantite"), admin);
                        if (r.reussi()) info(sp, r.valeur().size() + " carte(s) donnée(s) à " + nomCible + "."); else refus(sp, r.erreur());
                    }
                    case "admin_retirer" -> {
                        Resultat<Integer> r = service.adminRetirer(u, str(o, "carte"), entier(o, "quantite"), admin);
                        if (r.reussi()) info(sp, r.valeur() + " carte(s) retirée(s) à " + nomCible + "."); else refus(sp, r.erreur());
                    }
                    case "admin_bourse" -> {
                        Resultat<Long> r = service.adminBourse(u, nomCible, nombre(o, "montant"), admin);
                        if (r.reussi()) info(sp, "Bourse interne de " + nomCible + " : " + r.valeur()); else refus(sp, r.erreur());
                    }
                    case "admin_booster" -> {
                        ServerPlayer p = server.getPlayerList().getPlayer(u);
                        int n = Math.max(1, Math.min(64, entier(o, "quantite")));
                        if (p == null) { refus(sp, nomCible + " n'est pas connecté."); return; }
                        donner(p, new ItemStack(Registre.BOOSTER.get(), n));
                        info(sp, n + " booster(s) donné(s) à " + nomCible + ".");
                    }
                    default -> { }
                }
                envoyerAdmin(sp);
            }
            case "admin_catalogue" -> {
                UUID id = sp.getUUID();
                CatalogueDistant.verifier(m -> {
                    ServerPlayer p = server.getPlayerList().getPlayer(id);
                    if (p != null) info(p, m);
                });
            }
            case "admin_recharger" -> {
                illustrations.rescanner();
                info(sp, service.adminRecharger());
                choisirMonnaie();
                envoyerAdmin(sp);
            }
            default -> { }
        }
    }

    public static UUID trouverJoueur(String nom) {
        if (nom == null || nom.isBlank()) return null;
        ServerPlayer p = server.getPlayerList().getPlayerByName(nom);
        if (p != null) return p.getUUID();
        UUID u = uuid(nom);
        if (u != null) return u;
        return service.chercherJoueur(nom);
    }

    public static String nomDe(UUID u, String defaut) {
        ServerPlayer p = server.getPlayerList().getPlayer(u);
        if (p != null) return p.getGameProfile().getName();
        JoueurData j = service.joueurSiExiste(u);
        return j != null && !j.nom.isEmpty() ? j.nom : defaut;
    }

    public static MinecraftServer server() { return server; }

    // =================================================================== JSON

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
    }

    private static long nombre(JsonObject o, String k) {
        try {
            return o.has(k) ? o.get(k).getAsLong() : 0;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static int entier(JsonObject o, String k) {
        long v = nombre(o, k);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, v));
    }

    private static List<Long> series(JsonObject o, String k) {
        List<Long> l = new ArrayList<>();
        if (o.has(k) && o.get(k).isJsonArray()) {
            JsonArray a = o.getAsJsonArray(k);
            for (int i = 0; i < Math.min(a.size(), 500); i++) l.add(a.get(i).getAsLong());
        }
        return l;
    }

    private static UUID uuid(String s) {
        try {
            return s == null || s.isEmpty() ? null : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // =================================================================== écouteur du service

    private static final class Ecouteur implements CarteService.Ecouteur {
        @Override
        public void collectionModifiee(UUID joueur) {
            aSynchroniser.add(joueur);
        }

        @Override
        public void catalogueModifie() {
            versionCatalogue++;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) aSynchroniser.add(p.getUUID());
        }

        @Override
        public void librairieModifiee() {
            Vues.Librairie l = Vues.librairie(service);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) Reseau.envoyer(p, "librairie", l);
        }

        @Override
        public void propositionRecue(Proposition p) {
            ServerPlayer vers = server.getPlayerList().getPlayer(p.vers);
            ServerPlayer de = server.getPlayerList().getPlayer(p.de);
            if (de != null) envoyerPropositions(de);
            if (vers == null) return;
            envoyerPropositions(vers);
            MutableComponent voir = Component.literal("[Voir la proposition]").withStyle(s -> s
                    .withColor(ChatFormatting.LIGHT_PURPLE).withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/cartes echanges"))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Ouvrir les échanges de cartes"))));
            vers.sendSystemMessage(Component.literal(p.deNom + " vous propose un échange de cartes. ").withStyle(ChatFormatting.GOLD).append(voir));
            vers.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 0.8F);
            JsonObject o = new JsonObject();
            o.addProperty("texte", p.deNom + " vous propose un échange de cartes.");
            o.addProperty("erreur", false);
            Reseau.envoyer(vers, "notif", o.toString());
        }

        @Override
        public void propositionTerminee(Proposition p) {
            for (UUID u : new UUID[]{p.de, p.vers}) {
                ServerPlayer sp = server.getPlayerList().getPlayer(u);
                if (sp == null) continue;
                envoyerPropositions(sp);
                aSynchroniser.add(u);
                if (p.etat != Proposition.Etat.ACCEPTEE && p.raison != null && !p.raison.isEmpty())
                    sp.sendSystemMessage(Component.literal("Échange de cartes : " + p.raison).withStyle(ChatFormatting.GRAY));
            }
        }

        @Override
        public void boostersALivrer(UUID joueur) {
            ServerPlayer sp = server.getPlayerList().getPlayer(joueur);
            if (sp != null) livrerBoosters(sp);
        }

        @Override
        public void message(UUID joueur, String message, boolean erreur) {
            ServerPlayer sp = server.getPlayerList().getPlayer(joueur);
            if (sp == null) return;
            sp.sendSystemMessage(Component.literal(message).withStyle(erreur ? ChatFormatting.RED : ChatFormatting.GREEN));
            aSynchroniser.add(joueur);
        }
    }

    /** Pour les commandes. */
    public static List<Transaction> transactions(String joueur) {
        UUID u = joueur == null ? null : trouverJoueur(joueur);
        return service.transactions(u == null ? null : u.toString(), 15);
    }
}
