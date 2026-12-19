package fr.citizen.carte.client;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.citizen.carte.core.Rarete;
import fr.citizen.carte.core.Vues;
import fr.citizen.carte.mc.CitizenCarte;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Outils de dessin communs (style médiéval : cuir sombre, or, parchemin). */
public final class Dessin {
    private Dessin() { }

    public static ResourceLocation tex(String nom) {
        return ResourceLocation.fromNamespaceAndPath(CitizenCarte.MODID, "textures/gui/" + nom + ".png");
    }

    public static final ResourceLocation LIVRE = tex("livre");
    public static final ResourceLocation BOOSTER = tex("booster");
    public static final ResourceLocation DOS = tex("dos_carte");
    public static final ResourceLocation PARCHEMIN = tex("parchemin");
    public static final ResourceLocation COUVERTURE = tex("couverture");
    public static final ResourceLocation CADENAS = tex("cadenas");
    public static final ResourceLocation SILHOUETTE = tex("silhouette");

    public static ResourceLocation gemme(Rarete r) {
        return tex("gemme_" + r.id());
    }

    public static final int OR = 0xFFC9A24A;
    public static final int OR_CLAIR = 0xFFF2D27A;
    public static final int OR_SOMBRE = 0xFF6B4A1C;
    public static final int CUIR = 0xF0201420;
    public static final int CUIR_CLAIR = 0xFF2E1D30;
    public static final int ENCRE = 0xFF3A2414;
    public static final int ENCRE_PALE = 0xFF6E5236;
    public static final int TEXTE = 0xFFEADBB4;
    public static final int TEXTE_PALE = 0xFFB3A27E;
    public static final int ROUGE = 0xFFE05A4A;
    public static final int VERT = 0xFF7CCB6A;

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    // ------------------------------------------------------------------ formes

    public static void cadre(GuiGraphics g, int x, int y, int w, int h, int couleur) {
        g.fill(x, y, x + w, y + 1, couleur);
        g.fill(x, y + h - 1, x + w, y + h, couleur);
        g.fill(x, y, x + 1, y + h, couleur);
        g.fill(x + w - 1, y, x + w, y + h, couleur);
    }

    /** Panneau de cuir sombre à double filet doré. */
    public static void panneau(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, CUIR);
        cadre(g, x, y, w, h, OR);
        cadre(g, x + 2, y + 2, w - 4, h - 4, OR_SOMBRE);
    }

    public static void parchemin(GuiGraphics g, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        g.blit(PARCHEMIN, x, y, w, h, 0, 0, 256, 256, 256, 256);
        cadre(g, x, y, w, h, 0xFF7A5A2E);
    }

    public static void image(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int tl, int th) {
        RenderSystem.enableBlend();
        g.blit(t, x, y, w, h, 0, 0, tl, th, tl, th);
    }

    public static void couleur(float r, float v, float b, float a) {
        RenderSystem.setShaderColor(r, v, b, a);
    }

    public static void couleurNormale() {
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
    }

    /** Halo coloré autour d'un rectangle (plusieurs couches translucides). */
    public static void halo(GuiGraphics g, int x, int y, int w, int h, int rgb, float force) {
        for (int i = 6; i >= 1; i--) {
            int a = (int) (Math.max(0, Math.min(1, force)) * 28 * (7 - i) / 6);
            int c = (a << 24) | (rgb & 0xFFFFFF);
            g.fill(x - i, y - i, x + w + i, y + h + i, c);
        }
    }

    // ------------------------------------------------------------------ texte

    public static void texte(GuiGraphics g, String s, int x, int y, int c) {
        g.drawString(font(), s, x, y, c, false);
    }

    public static void texteOmbre(GuiGraphics g, String s, int x, int y, int c) {
        g.drawString(font(), s, x, y, c, true);
    }

    public static void centre(GuiGraphics g, String s, int cx, int y, int c) {
        g.drawString(font(), s, cx - font().width(s) / 2, y, c, false);
    }

    public static void centreOmbre(GuiGraphics g, String s, int cx, int y, int c) {
        g.drawString(font(), s, cx - font().width(s) / 2, y, c, true);
    }

    public static void echelle(GuiGraphics g, String s, float x, float y, float e, int c, boolean centre, boolean ombre) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(e, e, 1);
        int dx = centre ? -font().width(s) / 2 : 0;
        g.drawString(font(), s, dx, 0, c, ombre);
        g.pose().popPose();
    }

    /** Coupe un texte trop long avec « … ». */
    public static String couper(String s, int largeur) {
        if (s == null) return "";
        if (font().width(s) <= largeur) return s;
        String r = font().plainSubstrByWidth(s, Math.max(0, largeur - font().width("…")));
        return r + "…";
    }

    /** Paragraphe avec retours à la ligne ; renvoie la hauteur dessinée. Les lignes avant « depuis » sont sautées. */
    public static int paragraphe(GuiGraphics g, String s, int x, int y, int largeur, int c, int depuis, int maxLignes) {
        if (s == null || s.isEmpty()) return 0;
        List<FormattedCharSequence> lignes = font().split(Component.literal(s), largeur);
        int n = 0;
        for (int i = Math.max(0, depuis); i < lignes.size() && n < maxLignes; i++, n++) {
            g.drawString(font(), lignes.get(i), x, y + n * 10, c, false);
        }
        return n * 10;
    }

    public static int lignes(String s, int largeur) {
        if (s == null || s.isEmpty()) return 0;
        return font().split(Component.literal(s), largeur).size();
    }

    // ------------------------------------------------------------------ cartes

    public enum Etat { POSSEDEE, DECOUVERTE, INCONNUE, DOS }

    /** Dessine une carte (illustration complète ou réduite selon la taille). */
    public static void carte(GuiGraphics g, Vues.Carte c, int x, int y, int w, int h, Etat etat) {
        RenderSystem.enableBlend();
        Rarete r = Donnees.rarete(c);
        if (etat == Etat.DOS) {
            image(g, DOS, x, y, w, h, 384, 512);
            return;
        }
        if (etat == Etat.INCONNUE || c == null || c.masque || c.image == null || c.image.isEmpty()) {
            image(g, SILHOUETTE, x, y, w, h, 192, 256);
            cadre(g, x, y, w, h, r.couleurSombre);
            cadre(g, x + 1, y + 1, w - 2, h - 2, (r.couleur & 0x00FFFFFF) | 0x90000000);
            int t = Math.min(w, h) / 3;
            couleur(0.85F, 0.85F, 0.9F, 0.85F);
            image(g, CADENAS, x + (w - t) / 2, y + (h - t) / 2 - 2, t, t, 64, 64);
            couleurNormale();
            if (w >= 36) centreOmbre(g, "???", x + w / 2, y + h - 12, 0xFFB8B0C8);
            return;
        }
        Illustrations.Tex t = Illustrations.get(c.image);
        if (t == null) {
            image(g, DOS, x, y, w, h, 384, 512);
            return;
        }
        // illustration ajustée sans déformation (une image 2:3 garde ses proportions dans une case 3:4)
        int dx = x, dy = y, dw = w, dh = h;
        float ratio = t.largeur() / (float) t.hauteur(), case_ = w / (float) h;
        if (Math.abs(ratio - case_) > 0.02F) {
            g.fill(x, y, x + w, y + h, 0xFF0E0A12);
            if (ratio < case_) { dw = Math.round(h * ratio); dx = x + (w - dw) / 2; }
            else { dh = Math.round(w / ratio); dy = y + (h - dh) / 2; }
        }
        boolean mini = dw <= t.miniLargeur() * 1.25F;
        if (etat == Etat.DECOUVERTE) couleur(0.42F, 0.40F, 0.40F, 1F);
        if (mini) g.blit(t.mini(), dx, dy, dw, dh, 0, 0, t.miniLargeur(), t.miniHauteur(), t.miniLargeur(), t.miniHauteur());
        else g.blit(t.complet(), dx, dy, dw, dh, 0, 0, t.largeur(), t.hauteur(), t.largeur(), t.hauteur());
        couleurNormale();
    }

    /** Petite pastille « x3 ». */
    public static void badge(GuiGraphics g, String s, int xDroite, int yBas, int fond, int texte) {
        int w = font().width(s) + 6;
        g.fill(xDroite - w, yBas - 11, xDroite, yBas, fond);
        cadre(g, xDroite - w, yBas - 11, w, 11, OR);
        g.drawString(font(), s, xDroite - w + 3, yBas - 9, texte, false);
    }
}
