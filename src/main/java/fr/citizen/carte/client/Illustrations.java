package fr.citizen.carte.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import fr.citizen.carte.mc.CitizenCarte;
import fr.citizen.carte.reseau.Reseau;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Illustrations des cartes côté client, identifiées par l'empreinte SHA-1 du PNG.
 * Ordre de recherche : mémoire → cache disque → illustrations incluses dans le mod → demande au serveur.
 * Chaque illustration existe en deux tailles : complète (fiche, booster) et réduite (grilles), filtrées en douceur.
 */
public final class Illustrations {
    private Illustrations() { }

    public record Tex(ResourceLocation complet, ResourceLocation mini, int largeur, int hauteur, int miniLargeur, int miniHauteur) { }

    private static final Map<String, Tex> CHARGEES = new HashMap<>();
    /** Demandes en cours (clé → date) : redemandée au bout de 8 s sans réponse. */
    private static final Map<String, Long> DEMANDEES = new HashMap<>();
    private static final Set<String> ECHECS = new HashSet<>();
    private static final Map<String, byte[][]> MORCEAUX = new HashMap<>();
    private static Map<String, String> embarquees;

    public static Tex get(String cle) {
        if (cle == null || cle.isEmpty()) return null;
        Tex t = CHARGEES.get(cle);
        if (t != null || ECHECS.contains(cle)) return t;
        Long demande = DEMANDEES.get(cle);
        if (demande != null && System.currentTimeMillis() - demande < 8000) return null;
        if (demande != null) {
            MORCEAUX.remove(cle);
            demander(cle);
            return null;
        }
        byte[] b = lireCache(cle);
        if (b == null) b = lireEmbarquee(cle);
        if (b != null && empreinte(b).equals(cle)) {
            t = creer(cle, b);
            if (t != null) return t;
        }
        demander(cle);
        return null;
    }

    private static void demander(String cle) {
        DEMANDEES.put(cle, System.currentTimeMillis());
        JsonObject o = new JsonObject();
        o.addProperty("cle", cle);
        Reseau.action("image", o.toString());
    }

    public static void recevoir(String cle, int partie, int total, byte[] donnees) {
        if (total <= 0 || total > 64 || partie < 0 || partie >= total) return;
        byte[][] m = MORCEAUX.computeIfAbsent(cle, k -> new byte[total][]);
        if (m.length != total) return;
        m[partie] = donnees;
        for (byte[] x : m) if (x == null) return;
        MORCEAUX.remove(cle);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] x : m) out.writeBytes(x);
        byte[] b = out.toByteArray();
        DEMANDEES.remove(cle);
        if (!empreinte(b).equals(cle)) {
            ECHECS.add(cle);
            return;
        }
        try {
            Path p = dossierCache().resolve(cle + ".png");
            Files.createDirectories(p.getParent());
            Files.write(p, b);
        } catch (Exception e) {
            CitizenCarte.LOGGER.debug("Cache d'illustration non écrit", e);
        }
        creer(cle, b);
    }

    private static Tex creer(String cle, byte[] b) {
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(b));
            int f = Math.max(1, Math.round(img.getWidth() / 96F));
            NativeImage mini = reduire(img, f);
            int l = img.getWidth(), h = img.getHeight(), ml = mini.getWidth(), mh = mini.getHeight();
            DynamicTexture tc = new DynamicTexture(img);
            tc.setFilter(true, false);
            DynamicTexture tm = new DynamicTexture(mini);
            tm.setFilter(true, false);
            ResourceLocation rc = ResourceLocation.fromNamespaceAndPath(CitizenCarte.MODID, "illustration/" + cle);
            ResourceLocation rm = ResourceLocation.fromNamespaceAndPath(CitizenCarte.MODID, "illustration/" + cle + "_mini");
            Minecraft.getInstance().getTextureManager().register(rc, tc);
            Minecraft.getInstance().getTextureManager().register(rm, tm);
            Tex t = new Tex(rc, rm, l, h, ml, mh);
            CHARGEES.put(cle, t);
            return t;
        } catch (Exception e) {
            CitizenCarte.LOGGER.warn("Citizen Carte : illustration {} illisible", cle, e);
            ECHECS.add(cle);
            return null;
        }
    }

    /** Réduction par moyenne de blocs f×f (canal par canal). */
    private static NativeImage reduire(NativeImage src, int f) {
        int l = Math.max(1, src.getWidth() / f), h = Math.max(1, src.getHeight() / f);
        NativeImage out = new NativeImage(l, h, false);
        int n = f * f;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < l; x++) {
                long c0 = 0, c1 = 0, c2 = 0, c3 = 0;
                for (int dy = 0; dy < f; dy++) {
                    for (int dx = 0; dx < f; dx++) {
                        int p = src.getPixelRGBA(Math.min(src.getWidth() - 1, x * f + dx), Math.min(src.getHeight() - 1, y * f + dy));
                        c0 += p & 0xFF;
                        c1 += (p >>> 8) & 0xFF;
                        c2 += (p >>> 16) & 0xFF;
                        c3 += (p >>> 24) & 0xFF;
                    }
                }
                int r = (int) (c0 / n) | ((int) (c1 / n) << 8) | ((int) (c2 / n) << 16) | ((int) (c3 / n) << 24);
                out.setPixelRGBA(x, y, r);
            }
        }
        return out;
    }

    private static Path dossierCache() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("citizencarte_cache");
    }

    private static byte[] lireCache(String cle) {
        try {
            Path p = dossierCache().resolve(cle + ".png");
            return Files.exists(p) ? Files.readAllBytes(p) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] lireEmbarquee(String cle) {
        if (embarquees == null) {
            embarquees = new HashMap<>();
            try (InputStream in = Illustrations.class.getResourceAsStream("/assets/citizencarte/illustrations/index.json")) {
                if (in != null) {
                    JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    for (String k : o.keySet()) embarquees.put(o.get(k).getAsString(), k);
                }
            } catch (Exception e) {
                CitizenCarte.LOGGER.debug("Index des illustrations illisible", e);
            }
        }
        String fichier = embarquees.get(cle);
        if (fichier == null) return null;
        try (InputStream in = Illustrations.class.getResourceAsStream("/assets/citizencarte/illustrations/" + fichier)) {
            return in == null ? null : in.readAllBytes();
        } catch (Exception e) {
            return null;
        }
    }

    private static String empreinte(byte[] b) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-1").digest(b));
        } catch (Exception e) {
            return "";
        }
    }

    /** Déconnexion : libère les textures. */
    public static void vider() {
        var tm = Minecraft.getInstance().getTextureManager();
        for (Tex t : CHARGEES.values()) {
            tm.release(t.complet());
            tm.release(t.mini());
        }
        CHARGEES.clear();
        DEMANDEES.clear();
        ECHECS.clear();
        MORCEAUX.clear();
    }
}
