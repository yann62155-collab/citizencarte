package fr.citizen.carte.mc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Illustrations des cartes : fichiers PNG de config/citizencarte/illustrations/.
 * Les illustrations de base sont copiées depuis le mod au premier démarrage ; l'administrateur peut en ajouter
 * (dépôt FTP ou téléchargement par commande). Les clients les reçoivent à la demande, identifiées par leur SHA-1.
 */
public final class IllustrationsServeur {
    private static final int MAX_OCTETS = 8 * 1024 * 1024;

    private final Path dossier;
    private final Map<String, String> empreintes = new HashMap<>();
    private final Map<String, Long> modifie = new HashMap<>();
    private final Map<String, Path> parEmpreinte = new HashMap<>();

    public IllustrationsServeur(Path dossier) {
        this.dossier = dossier;
    }

    public void initialiser() {
        try (InputStream in = IllustrationsServeur.class.getResourceAsStream("/assets/citizencarte/illustrations/index.json")) {
            if (in != null) {
                JsonObject idx = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                Files.createDirectories(dossier);
                for (String nom : idx.keySet()) {
                    Path cible = dossier.resolve(nom);
                    if (Files.exists(cible)) continue;
                    try (InputStream png = IllustrationsServeur.class.getResourceAsStream("/assets/citizencarte/illustrations/" + nom)) {
                        if (png != null) Files.copy(png, cible);
                    }
                }
            }
        } catch (Exception e) {
            CitizenCarte.LOGGER.warn("Citizen Carte : copie des illustrations de base impossible", e);
        }
        rescanner();
    }

    public synchronized void rescanner() {
        Map<String, String> vus = new HashMap<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dossier, "*.png")) {
            for (Path p : ds) {
                String nom = p.getFileName().toString();
                long m = Files.getLastModifiedTime(p).toMillis() ^ Files.size(p);
                String e = empreintes.get(nom);
                if (e == null || modifie.getOrDefault(nom, -1L) != m) {
                    e = sha1(Files.readAllBytes(p));
                    modifie.put(nom, m);
                }
                vus.put(nom, e);
            }
        } catch (IOException e) {
            CitizenCarte.LOGGER.warn("Citizen Carte : lecture des illustrations impossible", e);
        }
        empreintes.clear();
        empreintes.putAll(vus);
        parEmpreinte.clear();
        vus.forEach((nom, e) -> parEmpreinte.put(e, dossier.resolve(nom)));
    }

    public synchronized String empreinte(String fichier) {
        return fichier == null ? "" : empreintes.getOrDefault(fichier, "");
    }

    public synchronized List<String> fichiers() {
        List<String> l = new ArrayList<>(empreintes.keySet());
        l.sort(null);
        return l;
    }

    public synchronized byte[] lire(String empreinte) {
        Path p = parEmpreinte.get(empreinte);
        if (p == null) return null;
        try {
            return Files.readAllBytes(p);
        } catch (IOException e) {
            return null;
        }
    }

    /** Télécharge une image (PNG ou JPEG), la redimensionne au format carte et l'enregistre en PNG. */
    public CompletableFuture<String> telecharger(String fichier, String url) {
        if (!fichier.matches("[A-Za-z0-9_\\-]{1,80}\\.png")) return CompletableFuture.failedFuture(new IllegalArgumentException("Nom de fichier invalide (ex. ma_carte.png)."));
        if (!url.startsWith("https://") && !url.startsWith("http://")) return CompletableFuture.failedFuture(new IllegalArgumentException("Lien http(s) attendu."));
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).header("User-Agent", "CitizenCarte").build();
        return http.sendAsync(req, HttpResponse.BodyHandlers.ofInputStream()).thenApply(rep -> {
            try (InputStream in = rep.body()) {
                if (rep.statusCode() != 200) throw new IllegalStateException("Le serveur a répondu " + rep.statusCode());
                byte[] b = in.readNBytes(MAX_OCTETS + 1);
                if (b.length > MAX_OCTETS) throw new IllegalStateException("Image trop lourde (8 Mo maximum).");
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(b));
                if (img == null) throw new IllegalStateException("Ce lien ne contient pas une image PNG ou JPEG.");
                BufferedImage out = redimensionner(img, 384, 512);
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                ImageIO.write(out, "png", bo);
                Files.write(dossier.resolve(fichier), bo.toByteArray());
                rescanner();
                return fichier;
            } catch (IOException e) {
                throw new IllegalStateException("Téléchargement impossible : " + e.getMessage());
            }
        });
    }

    private static BufferedImage redimensionner(BufferedImage src, int lmax, int hmax) {
        double k = Math.min(1.0, Math.min(lmax / (double) src.getWidth(), hmax / (double) src.getHeight()));
        int l = Math.max(1, (int) Math.round(src.getWidth() * k)), h = Math.max(1, (int) Math.round(src.getHeight() * k));
        BufferedImage out = new BufferedImage(l, h, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, l, h, null);
        g.dispose();
        return out;
    }

    public static String sha1(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(b));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
