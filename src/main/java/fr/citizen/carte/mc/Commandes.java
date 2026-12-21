package fr.citizen.carte.mc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import fr.citizen.carte.core.CarteDef;
import fr.citizen.carte.core.EtatGlobal;
import fr.citizen.carte.core.Exemplaire;
import fr.citizen.carte.core.JoueurData;
import fr.citizen.carte.core.JsonStockage;
import fr.citizen.carte.core.Rarete;
import fr.citizen.carte.core.Reglages;
import fr.citizen.carte.core.Resultat;
import fr.citizen.carte.core.Transaction;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Commandes /cartes (joueurs) et /cartes admin (administrateurs). */
public final class Commandes {
    private Commandes() { }

    private static final SuggestionProvider<CommandSourceStack> CARTES = (c, b) ->
            SharedSuggestionProvider.suggest(Serveur.actif() ? Serveur.service().catalogue().toutes().stream().map(d -> d.id).toList() : List.of(), b);

    private static final SuggestionProvider<CommandSourceStack> JOUEURS = (c, b) ->
            SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(), b);

    private static final SuggestionProvider<CommandSourceStack> RARETES = (c, b) ->
            SharedSuggestionProvider.suggest(List.of("classique", "rare", "epique"), b);

    private static boolean admin(CommandSourceStack s) {
        if (s.hasPermission(2)) return true;
        ServerPlayer p = s.getPlayer();
        return p != null && Serveur.actif() && Serveur.estAdmin(p);
    }

    public static void enregistrer(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("cartes")
                .executes(c -> ecran(c, "deck"))
                .then(Commands.literal("deck").executes(c -> ecran(c, "deck")))
                .then(Commands.literal("collection").executes(c -> ecran(c, "livre")))
                .then(Commands.literal("librairie").executes(c -> ecran(c, "librairie")))
                .then(Commands.literal("echanges").executes(c -> ecran(c, "echanges")))
                .then(Commands.literal("livre").executes(Commandes::livre))
                .then(Commands.literal("admin").requires(Commandes::admin)
                        .executes(c -> ecran(c, "admin"))
                        .then(Commands.literal("donner")
                                .then(Commands.argument("joueur", StringArgumentType.word()).suggests(JOUEURS)
                                        .then(Commands.argument("carte", StringArgumentType.word()).suggests(CARTES)
                                                .executes(c -> donner(c, 1))
                                                .then(Commands.argument("quantite", IntegerArgumentType.integer(1, 1000))
                                                        .executes(c -> donner(c, IntegerArgumentType.getInteger(c, "quantite")))))))
                        .then(Commands.literal("retirer")
                                .then(Commands.argument("joueur", StringArgumentType.word()).suggests(JOUEURS)
                                        .then(Commands.argument("carte", StringArgumentType.word()).suggests(CARTES)
                                                .executes(c -> retirer(c, 1))
                                                .then(Commands.argument("quantite", IntegerArgumentType.integer(1, 1000))
                                                        .executes(c -> retirer(c, IntegerArgumentType.getInteger(c, "quantite")))))))
                        .then(Commands.literal("booster")
                                .then(Commands.argument("joueur", StringArgumentType.word()).suggests(JOUEURS)
                                        .executes(c -> booster(c, 1))
                                        .then(Commands.argument("quantite", IntegerArgumentType.integer(1, 64))
                                                .executes(c -> booster(c, IntegerArgumentType.getInteger(c, "quantite"))))))
                        .then(Commands.literal("livre")
                                .then(Commands.argument("joueur", StringArgumentType.word()).suggests(JOUEURS).executes(Commandes::livreA)))
                        .then(Commands.literal("stock")
                                .then(Commands.argument("carte", StringArgumentType.word()).suggests(CARTES)
                                        .then(Commands.argument("variation", IntegerArgumentType.integer(-10000, 10000)).executes(Commandes::stock))))
                        .then(Commands.literal("illimite")
                                .then(Commands.argument("actif", BoolArgumentType.bool()).executes(c -> reglage(c, r -> r.stockIllimite = BoolArgumentType.getBool(c, "actif")))))
                        .then(Commands.literal("taux")
                                .then(Commands.argument("epique", DoubleArgumentType.doubleArg(0, 100))
                                        .then(Commands.argument("rare", DoubleArgumentType.doubleArg(0, 100))
                                                .then(Commands.argument("classique", DoubleArgumentType.doubleArg(0, 100))
                                                        .then(Commands.argument("reste", DoubleArgumentType.doubleArg(0, 100))
                                                                .then(Commands.argument("attribution", StringArgumentType.word())
                                                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(List.of("classique", "rare", "epique", "aucune"), b))
                                                                        .executes(c -> reglage(c, r -> {
                                                                            r.tauxEpique = DoubleArgumentType.getDouble(c, "epique");
                                                                            r.tauxRare = DoubleArgumentType.getDouble(c, "rare");
                                                                            r.tauxClassique = DoubleArgumentType.getDouble(c, "classique");
                                                                            r.tauxReste = DoubleArgumentType.getDouble(c, "reste");
                                                                            r.resteAttribueA = StringArgumentType.getString(c, "attribution");
                                                                        }))))))))
                        .then(Commands.literal("prix")
                                .then(Commands.literal("rarete")
                                        .then(Commands.argument("rarete", StringArgumentType.word()).suggests(RARETES)
                                                .then(Commands.argument("rachat", LongArgumentType.longArg(0))
                                                        .then(Commands.argument("revente", LongArgumentType.longArg(0)).executes(Commandes::prixRarete)))))
                                .then(Commands.literal("carte")
                                        .then(Commands.argument("carte", StringArgumentType.word()).suggests(CARTES)
                                                .then(Commands.argument("rachat", LongArgumentType.longArg(-1))
                                                        .then(Commands.argument("revente", LongArgumentType.longArg(-1)).executes(Commandes::prixCarte)))))
                                .then(Commands.literal("booster")
                                        .then(Commands.argument("prix", LongArgumentType.longArg(0))
                                                .executes(c -> reglage(c, r -> r.prixBooster = LongArgumentType.getLong(c, "prix"))))))
                        .then(Commands.literal("bourse")
                                .then(Commands.argument("joueur", StringArgumentType.word()).suggests(JOUEURS)
                                        .then(Commands.argument("variation", LongArgumentType.longArg(-1_000_000_000L, 1_000_000_000L)).executes(Commandes::bourse))))
                        .then(Commands.literal("illustration")
                                .then(Commands.argument("fichier", StringArgumentType.word())
                                        .then(Commands.argument("lien", StringArgumentType.greedyString()).executes(Commandes::illustration))))
                        .then(Commands.literal("recharger").executes(Commandes::recharger))
                        .then(Commands.literal("catalogue").executes(Commandes::catalogue))
                        .then(Commands.literal("stats").executes(Commandes::stats))
                        .then(Commands.literal("voir")
                                .then(Commands.argument("joueur", StringArgumentType.word()).suggests(JOUEURS).executes(Commandes::voir)))
                        .then(Commands.literal("transactions")
                                .executes(c -> transactions(c, null))
                                .then(Commands.argument("joueur", StringArgumentType.word()).suggests(JOUEURS)
                                        .executes(c -> transactions(c, StringArgumentType.getString(c, "joueur")))))));
    }

    // ------------------------------------------------------------------ joueurs

    private static int ecran(CommandContext<CommandSourceStack> c, String ecran) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null || !Serveur.actif()) return 0;
        Serveur.ouvrirEcran(p, ecran);
        return 1;
    }

    private static int livre(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null) return 0;
        for (ItemStack s : p.getInventory().items) {
            if (s.is(Registre.LIVRE.get())) {
                c.getSource().sendFailure(Component.literal("Vous avez déjà votre Livre de Collection dans l'inventaire."));
                return 0;
            }
        }
        if (p.getOffhandItem().is(Registre.LIVRE.get())) return 0;
        ItemStack livre = new ItemStack(Registre.LIVRE.get());
        if (!p.getInventory().add(livre)) p.drop(livre, false);
        ok(c, "Voici votre Livre de Collection Citizen.");
        return 1;
    }

    // ------------------------------------------------------------------ administration

    private static UUID cible(CommandContext<CommandSourceStack> c) {
        String nom = StringArgumentType.getString(c, "joueur");
        UUID u = Serveur.trouverJoueur(nom);
        if (u == null) c.getSource().sendFailure(Component.literal("Joueur inconnu : " + nom));
        return u;
    }

    private static String auteur(CommandContext<CommandSourceStack> c) {
        return c.getSource().getTextName();
    }

    private static int donner(CommandContext<CommandSourceStack> c, int n) {
        UUID u = cible(c);
        if (u == null) return 0;
        String nom = Serveur.nomDe(u, StringArgumentType.getString(c, "joueur"));
        Resultat<List<Exemplaire>> r = Serveur.service().adminDonner(u, nom, StringArgumentType.getString(c, "carte"), n, auteur(c));
        return fin(c, r, n + " carte(s) donnée(s) à " + nom + ".");
    }

    private static int retirer(CommandContext<CommandSourceStack> c, int n) {
        UUID u = cible(c);
        if (u == null) return 0;
        Resultat<Integer> r = Serveur.service().adminRetirer(u, StringArgumentType.getString(c, "carte"), n, auteur(c));
        return fin(c, r, (r.reussi() ? r.valeur() : 0) + " carte(s) retirée(s).");
    }

    private static int booster(CommandContext<CommandSourceStack> c, int n) {
        String nom = StringArgumentType.getString(c, "joueur");
        ServerPlayer p = c.getSource().getServer().getPlayerList().getPlayerByName(nom);
        if (p == null) {
            c.getSource().sendFailure(Component.literal(nom + " n'est pas connecté."));
            return 0;
        }
        ItemStack s = new ItemStack(Registre.BOOSTER.get(), n);
        if (!p.getInventory().add(s) && !s.isEmpty()) p.drop(s, false);
        ok(c, n + " booster(s) donné(s) à " + nom + ".");
        return 1;
    }

    private static int livreA(CommandContext<CommandSourceStack> c) {
        String nom = StringArgumentType.getString(c, "joueur");
        ServerPlayer p = c.getSource().getServer().getPlayerList().getPlayerByName(nom);
        if (p == null) {
            c.getSource().sendFailure(Component.literal(nom + " n'est pas connecté."));
            return 0;
        }
        ItemStack s = new ItemStack(Registre.LIVRE.get());
        if (!p.getInventory().add(s)) p.drop(s, false);
        ok(c, "Livre de collection donné à " + nom + ".");
        return 1;
    }

    private static int stock(CommandContext<CommandSourceStack> c) {
        Resultat<Integer> r = Serveur.service().adminStock(StringArgumentType.getString(c, "carte"),
                IntegerArgumentType.getInteger(c, "variation"), auteur(c));
        return fin(c, r, "Stock de la librairie modifié (" + (r.reussi() ? r.valeur() : 0) + " exemplaire(s)).");
    }

    private static int bourse(CommandContext<CommandSourceStack> c) {
        UUID u = cible(c);
        if (u == null) return 0;
        String nom = Serveur.nomDe(u, StringArgumentType.getString(c, "joueur"));
        Resultat<Long> r = Serveur.service().adminBourse(u, nom, LongArgumentType.getLong(c, "variation"), auteur(c));
        return fin(c, r, "Bourse interne de " + nom + " : " + (r.reussi() ? r.valeur() : 0) + ".");
    }

    private interface Modif { void appliquer(Reglages r); }

    private static int reglage(CommandContext<CommandSourceStack> c, Modif m) {
        Reglages r = JsonStockage.GSON.fromJson(JsonStockage.GSON.toJson(Serveur.service().reglages()), Reglages.class);
        m.appliquer(r);
        Resultat<Reglages> res = Serveur.service().adminReglages(r, auteur(c));
        if (res.reussi()) Serveur.choisirMonnaie();
        StringBuilder sb = new StringBuilder("Réglages enregistrés. Probabilités finales : ");
        if (res.reussi()) res.valeur().probabilitesFinales().forEach((k, v) -> sb.append(k.libelle).append(' ').append(String.format("%.2f %%  ", v)));
        return fin(c, res, sb.toString());
    }

    private static int prixRarete(CommandContext<CommandSourceStack> c) {
        Rarete rar = Rarete.depuis(StringArgumentType.getString(c, "rarete"));
        if (rar == null) {
            c.getSource().sendFailure(Component.literal("Rareté inconnue (classique, rare, epique)."));
            return 0;
        }
        long rachat = LongArgumentType.getLong(c, "rachat"), revente = LongArgumentType.getLong(c, "revente");
        return reglage(c, r -> {
            switch (rar) {
                case CLASSIQUE -> { r.rachatClassique = rachat; r.reventeClassique = revente; }
                case RARE -> { r.rachatRare = rachat; r.reventeRare = revente; }
                case EPIQUE -> { r.rachatEpique = rachat; r.reventeEpique = revente; }
            }
        });
    }

    private static int prixCarte(CommandContext<CommandSourceStack> c) {
        CarteDef d = Serveur.service().catalogue().get(StringArgumentType.getString(c, "carte"));
        if (d == null) {
            c.getSource().sendFailure(Component.literal("Carte inconnue."));
            return 0;
        }
        CarteDef n = d.copie();
        n.prixRachat = LongArgumentType.getLong(c, "rachat");
        n.prixRevente = LongArgumentType.getLong(c, "revente");
        return fin(c, Serveur.service().adminCarte(n, auteur(c)), "Prix de " + d.nom + " (" + d.rarete.libelle + ") modifiés (-1 = prix de la rareté).");
    }

    private static int illustration(CommandContext<CommandSourceStack> c) {
        String fichier = StringArgumentType.getString(c, "fichier");
        String lien = StringArgumentType.getString(c, "lien");
        CommandSourceStack src = c.getSource();
        ok(c, "Téléchargement de l'illustration…");
        Serveur.illustrations().telecharger(fichier, lien).whenComplete((f, ex) -> src.getServer().execute(() -> {
            if (ex != null) {
                Throwable t = ex.getCause() != null ? ex.getCause() : ex;
                src.sendFailure(Component.literal("Échec : " + t.getMessage()));
            } else {
                src.sendSuccess(() -> Component.literal("Illustration « " + f + " » enregistrée. Choisissez-la dans l'interface admin (onglet Cartes).")
                        .withStyle(ChatFormatting.GREEN), true);
                Serveur.service().adminRecharger();
            }
        }));
        return 1;
    }

    private static int recharger(CommandContext<CommandSourceStack> c) {
        Serveur.illustrations().rescanner();
        String m = Serveur.service().adminRecharger();
        Serveur.choisirMonnaie();
        ok(c, "Configuration rechargée : " + m);
        return 1;
    }

    private static int catalogue(CommandContext<CommandSourceStack> c) {
        CommandSourceStack src = c.getSource();
        ok(c, "Vérification du catalogue en ligne…");
        CatalogueDistant.verifier(m -> src.sendSuccess(() -> Component.literal(m), false));
        return 1;
    }

    private static int stats(CommandContext<CommandSourceStack> c) {
        EtatGlobal.Stats s = Serveur.service().etat().stats;
        ok(c, "— Statistiques des cartes Citizen —");
        ok(c, "Boosters ouverts : " + s.boostersOuverts + " (" + s.boostersOuverts * 5 + " cartes tirées)");
        long total = Math.max(1, s.parRarete.values().stream().mapToLong(Long::longValue).sum());
        for (Rarete r : Rarete.values()) {
            long n = s.parRarete.getOrDefault(r.name(), 0L);
            ok(c, "  " + r.libelle + " : " + n + String.format(" (%.2f %% observé, %.2f %% configuré)", n * 100.0 / total,
                    Serveur.service().reglages().probabilitesFinales().get(r)));
        }
        ok(c, "Rachats librairie : " + s.ventesLibrairie + " carte(s) pour " + s.montantRachats);
        ok(c, "Ventes librairie : " + s.achatsLibrairie + " carte(s), " + s.boostersVendus + " booster(s), pour " + s.montantVentes);
        ok(c, "Échanges entre joueurs : " + s.echanges);
        ok(c, "Monnaie : " + Serveur.service().monnaie().nom());
        return 1;
    }

    private static int voir(CommandContext<CommandSourceStack> c) {
        UUID u = cible(c);
        if (u == null) return 0;
        JoueurData j = Serveur.service().joueurSiExiste(u);
        if (j == null) {
            c.getSource().sendFailure(Component.literal("Aucune collection pour ce joueur."));
            return 0;
        }
        ok(c, "— Collection de " + j.nom + " : " + j.cartes.size() + " carte(s), valeur " + Serveur.service().valeur(j) + " —");
        Map<String, List<Long>> parCarte = new java.util.TreeMap<>();
        for (Exemplaire e : j.cartes) parCarte.computeIfAbsent(e.carte, k -> new ArrayList<>()).add(e.serie);
        parCarte.forEach((k, v) -> ok(c, "  " + k + " x" + v.size() + "  " + v));
        return 1;
    }

    private static int transactions(CommandContext<CommandSourceStack> c, String joueur) {
        SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm");
        List<Transaction> l = Serveur.transactions(joueur);
        ok(c, "— " + l.size() + " dernière(s) transaction(s) —");
        for (Transaction t : l) {
            ok(c, "#" + t.id + " " + f.format(new Date(t.date)) + " " + t.type + " " + (t.joueurNom == null ? "" : t.joueurNom)
                    + (t.autreNom == null ? "" : " ↔ " + t.autreNom) + " " + t.cartes + (t.cartesRetour.isEmpty() ? "" : " ↔ " + t.cartesRetour)
                    + (t.montant != 0 ? " " + t.montant : "") + (t.details == null || t.details.isEmpty() ? "" : " (" + t.details + ")"));
        }
        return 1;
    }

    // ------------------------------------------------------------------ utilitaires

    private static void ok(CommandContext<CommandSourceStack> c, String m) {
        c.getSource().sendSuccess(() -> Component.literal(m), false);
    }

    private static int fin(CommandContext<CommandSourceStack> c, Resultat<?> r, String succes) {
        if (r.reussi()) {
            ok(c, succes);
            return 1;
        }
        c.getSource().sendFailure(Component.literal(r.erreur()));
        return 0;
    }
}
