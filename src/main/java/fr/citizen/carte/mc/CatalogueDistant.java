package fr.citizen.carte.mc;

import com.google.gson.reflect.TypeToken;
import fr.citizen.carte.core.CarteDef;
import fr.citizen.carte.core.JsonStockage;
import fr.citizen.carte.core.Reglages;
import fr.citizen.carte.core.Resultat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Catalogue en ligne : le serveur consulte régulièrement un fichier cartes.json publié en ligne (par défaut dans le
 * dossier catalogue/ du dépôt GitHub du mod). Chaque nouvelle carte est ajoutée à chaud, avec son illustration,
 * sans redémarrer le serveur ; les joueurs la reçoivent immédiatement.
 */
public final class CatalogueDistant {
    private CatalogueDistant() { }

    private static final AtomicBoolean EN_COURS = new AtomicBoolean();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private static long dernier;

    /** Appelé à chaque seconde par le serveur : vérifie le catalogue quand l'intervalle est écoulé. */
    public static void tick() {
        Reglages r = Serveur.service().reglages();
        if (!r.catalogueEnLigne) return;
        long now = System.currentTimeMillis();
        if (now - dernier < r.catalogueEnLigneMinutes * 60_000L) return;
        dernier = now;
        verifier(null);
    }

    /** Vérifie maintenant ; rapport facultatif (commande admin). */
    public static void verifier(Consumer<String> rapport) {
        if (!Serveur.actif()) return;
        Reglages r = Serveur.service().reglages();
        String url = r.catalogueEnLigneUrl;
        if (url == null || !url.startsWith("https://")) {
            if (rapport != null) rapport.accept("Aucune adresse de catalogue en ligne configurée.");
            return;
        }
        if (!EN_COURS.compareAndSet(false, true)) {
            if (rapport != null) rapport.accept("Une vérification est déjà en cours.");
            return;
        }
        MinecraftServer server = Serveur.server();
        String adresse = url + (url.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis();
        HttpRequest req = HttpRequest.newBuilder(URI.create(adresse)).timeout(Duration.ofSeconds(30))
                .header("User-Agent", "CitizenCarte").header("Cache-Control", "no-cache").build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((rep, ex) -> server.execute(() -> {
            try {
                if (!Serveur.actif()) return;
                if (ex != null || rep.statusCode() != 200) {
                    String m = "Catalogue en ligne injoignable (" + (ex != null ? ex.getClass().getSimpleName() : "code " + rep.statusCode()) + ").";
                    if (rapport != null) rapport.accept(m);
                    else CitizenCarte.LOGGER.debug(m);
                    EN_COURS.set(false);
                    return;
                }
                List<CarteDef> distantes = JsonStockage.GSON.fromJson(rep.body(), new TypeToken<List<CarteDef>>() { }.getType());
                List<CarteDef> nouvelles = Serveur.service().nouvellesCartesDistantes(distantes);
                if (nouvelles.isEmpty()) {
                    if (rapport != null) rapport.accept("Catalogue en ligne à jour (" + (distantes == null ? 0 : distantes.size()) + " carte(s) publiée(s)).");
                    EN_COURS.set(false);
                    return;
                }
                String base = url.contains("?") ? url.substring(0, url.indexOf('?')) : url;
                base = base.substring(0, base.lastIndexOf('/') + 1) + "illustrations/";
                ajouter(nouvelles, 0, base, rapport, 0);
            } catch (RuntimeException e) {
                CitizenCarte.LOGGER.warn("Citizen Carte : catalogue en ligne illisible", e);
                if (rapport != null) rapport.accept("Catalogue en ligne illisible : " + e.getMessage());
                EN_COURS.set(false);
            }
        }));
    }

    /** Ajoute les cartes une par une (téléchargement de l'illustration d'abord, si elle manque). */
    private static void ajouter(List<CarteDef> l, int i, String base, Consumer<String> rapport, int ajoutees) {
        MinecraftServer server = Serveur.server();
        if (i >= l.size() || !Serveur.actif()) {
            EN_COURS.set(false);
            if (ajoutees > 0) annoncer(ajoutees);
            if (rapport != null) rapport.accept(ajoutees + " nouvelle(s) carte(s) ajoutée(s), " + (l.size() - ajoutees) + " carte(s) mise(s) à jour depuis le catalogue en ligne.");
            return;
        }
        CarteDef d = l.get(i);
        boolean manque = !d.image.isEmpty() && Serveur.illustrations().empreinte(d.image).isEmpty();
        CompletableFuture<String> image = manque
                ? Serveur.illustrations().telecharger(d.image, base + d.image)
                : CompletableFuture.completedFuture(d.image);
        image.whenComplete((f, ex) -> server.execute(() -> {
            int n = ajoutees;
            if (ex != null) {
                Throwable t = ex.getCause() != null ? ex.getCause() : ex;
                CitizenCarte.LOGGER.warn("Citizen Carte : illustration de {} non téléchargée ({}), nouvel essai plus tard", d.id, t.getMessage());
                if (rapport != null) rapport.accept("Illustration de " + d.id + " non téléchargée : " + t.getMessage());
            } else {
                boolean existait = Serveur.service().catalogue().get(d.id) != null;
                Resultat<CarteDef> r = Serveur.service().ajouterCarteDistante(d);
                if (r.reussi() && !existait) n++;
                else if (r.reussi()) CitizenCarte.LOGGER.info("Citizen Carte : carte {} mise à jour depuis le catalogue en ligne", d.id);
                else CitizenCarte.LOGGER.warn("Citizen Carte : carte en ligne {} refusée : {}", d.id, r.erreur());
            }
            ajouter(l, i + 1, base, rapport, n);
        }));
    }

    private static void annoncer(int n) {
        Component m = Component.literal(n > 1
                ? "✦ " + n + " nouvelles cartes rejoignent la collection Citizen ! Elles peuvent sortir des boosters dès maintenant."
                : "✦ Une nouvelle carte rejoint la collection Citizen ! Elle peut sortir des boosters dès maintenant.").withStyle(ChatFormatting.LIGHT_PURPLE);
        for (ServerPlayer p : Serveur.server().getPlayerList().getPlayers()) p.sendSystemMessage(m);
    }
}
