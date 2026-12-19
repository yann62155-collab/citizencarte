package fr.citizen.carte.client;

import fr.citizen.carte.core.Rarete;
import fr.citizen.carte.core.Vues;
import fr.citizen.carte.reseau.Reseau;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * Livre de Collection : page de présentation, grilles de cartes (une ligne par personnage, une colonne par rareté),
 * cartes verrouillées, progression et fiche détaillée. Se met à jour tout seul avec les données du serveur.
 */
public class LivreScreen extends EcranBase {
    private static final int W = 400, H = 250;
    private static final int PAGE_G = 17, PAGE_D = 204, PAGE_L = 179;
    private static final int CARTE_L = 48, CARTE_H = 64, ESPACE = 6;

    private int double_;
    private String detail;
    private int defilement;
    private long ouverture = System.currentTimeMillis();

    public LivreScreen() {
        super("Livre de Collection Citizen", W, H);
    }

    private int nombreDoubles() {
        int n = Donnees.lignes.size();
        return 1 + (int) Math.ceil(Math.max(0, n - 2) / 4.0);
    }

    @Override
    protected void dessiner(GuiGraphics g, int mx, int my, float pt) {
        float apparition = Math.min(1F, (System.currentTimeMillis() - ouverture) / 250F);
        g.pose().pushPose();
        g.pose().translate(W / 2F, H / 2F, 0);
        float e = 0.92F + 0.08F * apparition;
        g.pose().scale(e, e, 1);
        g.pose().translate(-W / 2F, -H / 2F, 0);
        Dessin.image(g, Dessin.LIVRE, 0, 0, W, H, 800, 500);
        if (detail != null) dessinerDetail(g, mx, my);
        else dessinerPages(g, mx, my);
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ pages

    private void dessinerPages(GuiGraphics g, int mx, int my) {
        double_ = Math.max(0, Math.min(double_, nombreDoubles() - 1));
        List<Vues.Carte[]> lignes = Donnees.lignes;
        if (double_ == 0) {
            presentation(g, mx, my);
            dessinerLignes(g, PAGE_D, 0, lignes, mx, my);
        } else {
            int debut = 2 + (double_ - 1) * 4;
            dessinerLignes(g, PAGE_G, debut, lignes, mx, my);
            dessinerLignes(g, PAGE_D, debut + 2, lignes, mx, my);
        }
        // numéros de page et navigation
        Dessin.centre(g, String.valueOf(double_ * 2 + 1), PAGE_G + PAGE_L / 2, 228, Dessin.ENCRE_PALE);
        Dessin.centre(g, String.valueOf(double_ * 2 + 2), PAGE_D + PAGE_L / 2, 228, Dessin.ENCRE_PALE);
        if (double_ > 0) fleche(g, 28, 224, "◀", mx, my, () -> tourner(-1));
        if (double_ < nombreDoubles() - 1) fleche(g, 356, 224, "▶", mx, my, () -> tourner(1));
    }

    private void fleche(GuiGraphics g, int x, int y, String s, int mx, int my, Runnable r) {
        boolean h = survol(mx, my, x, y, 16, 14);
        g.fill(x, y, x + 16, y + 14, h ? 0xFF4A2F4E : 0xC02A1A2C);
        Dessin.cadre(g, x, y, 16, 14, h ? Dessin.OR_CLAIR : Dessin.OR);
        Dessin.centre(g, s, x + 8, y + 3, h ? 0xFFFFF0C0 : Dessin.OR_CLAIR);
        zone(x, y, 16, 14, r);
    }

    private void tourner(int d) {
        int n = Math.max(0, Math.min(double_ + d, nombreDoubles() - 1));
        if (n != double_) {
            double_ = n;
            sonPage();
        }
    }

    private void presentation(GuiGraphics g, int mx, int my) {
        int cx = PAGE_G + PAGE_L / 2;
        Dessin.image(g, Dessin.COUVERTURE, cx - 26, 17, 52, 52, 256, 256);
        Dessin.echelle(g, "Livre de Collection", cx, 72, 1.25F, Dessin.ENCRE, true, false);
        Dessin.echelle(g, "— CITIZEN —", cx, 86, 1F, 0xFF8A5A1A, true, false);
        String nom = Minecraft.getInstance().player != null ? Minecraft.getInstance().player.getGameProfile().getName() : "";
        Dessin.centre(g, "Collection de " + nom, cx, 98, Dessin.ENCRE_PALE);

        int total = 0, possedees = 0;
        int[] tot = new int[3], pos = new int[3];
        for (Vues.Carte c : Donnees.cartes.values()) {
            if (!c.active && Donnees.possedes(c.id) == 0) continue;
            Rarete r = Donnees.rarete(c);
            total++;
            tot[r.ordinal()]++;
            if (Donnees.possedes(c.id) > 0) {
                possedees++;
                pos[r.ordinal()]++;
            }
        }
        int x0 = PAGE_G + 14, lw = PAGE_L - 28;
        Dessin.texte(g, "Progression", x0, 112, Dessin.ENCRE);
        String p = possedees + " / " + total;
        Dessin.texte(g, p, x0 + lw - Dessin.font().width(p), 112, Dessin.ENCRE);
        barre(g, x0, 122, lw, 6, total == 0 ? 0 : possedees / (float) total, Dessin.OR);
        int y = 133;
        for (Rarete r : Rarete.values()) {
            Dessin.image(g, Dessin.gemme(r), x0, y - 1, 9, 9, 32, 32);
            Dessin.texte(g, r.libelle, x0 + 12, y, Dessin.ENCRE);
            String s = pos[r.ordinal()] + "/" + tot[r.ordinal()];
            Dessin.texte(g, s, x0 + lw - Dessin.font().width(s), y, Dessin.ENCRE_PALE);
            barre(g, x0 + 62, y + 2, lw - 62 - 30, 4, tot[r.ordinal()] == 0 ? 0 : pos[r.ordinal()] / (float) tot[r.ordinal()], r.couleur);
            y += 12;
        }
        g.fill(x0, y + 1, x0 + lw, y + 2, 0x60603A1A);
        Dessin.texte(g, "Cartes possédées : " + Donnees.totalExemplaires(), x0, y + 6, Dessin.ENCRE);
        Dessin.texte(g, "Boosters ouverts : " + Donnees.collection.boostersOuverts, x0, y + 16, Dessin.ENCRE);
        Dessin.texte(g, Dessin.couper("Valeur : " + Donnees.argent(Donnees.collection.valeur), lw), x0, y + 26, Dessin.ENCRE);

        int by = 210, bw = (lw - 8) / 3;
        bouton(g, x0, by, bw, 13, "Deck", true, mx, my, () -> Minecraft.getInstance().setScreen(new DeckScreen(null)));
        int n = Donnees.recues.size();
        bouton(g, x0 + bw + 4, by, bw, 13, n > 0 ? "Échanges (" + n + ")" : "Échanges", true, mx, my,
                () -> Minecraft.getInstance().setScreen(new EchangeScreen(null)));
        bouton(g, x0 + 2 * (bw + 4), by, bw, 13, "Librairie", true, mx, my, () -> Reseau.action("ouvrir", "{\"ecran\":\"librairie\"}"));
        if (Donnees.catalogue.admin)
            bouton(g, PAGE_G + PAGE_L - 34, 18, 26, 11, "Adm", true, mx, my, () -> Reseau.action("ouvrir", "{\"ecran\":\"admin\"}"));
    }

    private static void barre(GuiGraphics g, int x, int y, int w, int h, float f, int couleur) {
        g.fill(x, y, x + w, y + h, 0x50402A10);
        g.fill(x, y, x + (int) (w * Math.max(0, Math.min(1, f))), y + h, couleur);
        Dessin.cadre(g, x, y, w, h, 0xA06B4A1C);
    }

    private String survolee;

    private void dessinerLignes(GuiGraphics g, int page, int debut, List<Vues.Carte[]> lignes, int mx, int my) {
        int x0 = page + (PAGE_L - (3 * CARTE_L + 2 * ESPACE)) / 2;
        for (int k = 0; k < 2; k++) {
            int i = debut + k;
            int y = 20 + k * 102;
            if (i >= lignes.size()) {
                if (i == lignes.size() && k == 0 && lignes.isEmpty())
                    Dessin.centre(g, "Aucune carte", page + PAGE_L / 2, 100, Dessin.ENCRE_PALE);
                continue;
            }
            Vues.Carte[] ligne = lignes.get(i);
            String nom = "???", titre = "";
            for (Vues.Carte c : ligne) {
                if (c != null && !c.masque) {
                    nom = c.nom;
                    titre = c.titre;
                    break;
                }
            }
            Dessin.centre(g, Dessin.couper(nom, PAGE_L - 20), page + PAGE_L / 2, y, Dessin.ENCRE);
            if (!titre.isEmpty()) Dessin.echelle(g, Dessin.couper(titre, (PAGE_L - 20) * 4 / 3), page + PAGE_L / 2F, y + 10, 0.75F, Dessin.ENCRE_PALE, true, false);
            for (int r = 0; r < 3; r++) {
                int x = x0 + r * (CARTE_L + ESPACE), yc = y + 19;
                Vues.Carte c = ligne[r];
                Rarete rar = Rarete.values()[r];
                if (c == null) {
                    Dessin.cadre(g, x, yc, CARTE_L, CARTE_H, 0x40603A1A);
                    continue;
                }
                int n = Donnees.possedes(c.id);
                boolean connue = !c.masque;
                Dessin.Etat etat = n > 0 ? Dessin.Etat.POSSEDEE : connue ? Dessin.Etat.DECOUVERTE : Dessin.Etat.INCONNUE;
                boolean h = connue && survol(mx, my, x, yc, CARTE_L, CARTE_H);
                int dy = h ? -2 : 0;
                if (n > 0 && rar != Rarete.CLASSIQUE) Dessin.halo(g, x, yc + dy, CARTE_L, CARTE_H, rar.couleur, h ? 0.9F : 0.45F);
                g.fill(x + 2, yc + 2, x + CARTE_L + 2, yc + CARTE_H + 2, 0x40000000);
                Dessin.carte(g, c, x, yc + dy, CARTE_L, CARTE_H, etat);
                if (h) Dessin.cadre(g, x - 1, yc + dy - 1, CARTE_L + 2, CARTE_H + 2, Dessin.OR_CLAIR);
                if (n > 0) Dessin.badge(g, "x" + n, x + CARTE_L + 2, yc + CARTE_H + dy + 2, 0xE0201420, 0xFFFFE9A8);
                Dessin.echelle(g, rar.libelle, x + CARTE_L / 2F, yc + CARTE_H + 4, 0.7F, (rar.couleurSombre & 0xFFFFFF) | 0xFF000000, true, false);
                if (h) {
                    survolee = c.id;
                    String id = c.id;
                    zone(x, yc, CARTE_L, CARTE_H, () -> ouvrirDetail(id));
                }
            }
        }
    }

    private void ouvrirDetail(String id) {
        detail = id;
        defilement = 0;
        sonPage();
    }

    // ------------------------------------------------------------------ fiche détaillée

    private void dessinerDetail(GuiGraphics g, int mx, int my) {
        Vues.Carte c = Donnees.fiche(detail);
        if (c == null || c.masque) {
            detail = null;
            return;
        }
        Rarete r = Donnees.rarete(c);
        int n = Donnees.possedes(c.id);
        int cl = 132, chh = 176, cx = PAGE_G + (PAGE_L - cl) / 2, cy = 20;
        float t = (System.currentTimeMillis() % 3000) / 3000F;
        float pulse = 0.55F + 0.35F * (float) Math.sin(t * Math.PI * 2);
        if (r != Rarete.CLASSIQUE) Dessin.halo(g, cx, cy, cl, chh, r.couleur, pulse);
        Dessin.carte(g, c, cx, cy, cl, chh, n > 0 ? Dessin.Etat.POSSEDEE : Dessin.Etat.DECOUVERTE);
        List<Long> series = Donnees.collection.cartes.get(c.id);
        if (series != null && !series.isEmpty()) {
            StringBuilder sb = new StringBuilder("N° ");
            for (int i = 0; i < series.size() && i < 12; i++) sb.append(i > 0 ? ", #" : "#").append(series.get(i));
            if (series.size() > 12) sb.append("…");
            Dessin.paragraphe(g, sb.toString(), PAGE_G + 12, 202, PAGE_L - 24, Dessin.ENCRE_PALE, 0, 2);
        }

        int x0 = PAGE_D + 12, lw = PAGE_L - 24;
        Dessin.echelle(g, Dessin.couper(c.nom, (int) (lw / 1.4F)), x0, 20, 1.4F, Dessin.ENCRE, false, false);
        Dessin.texte(g, Dessin.couper(c.titre, lw), x0, 35, Dessin.ENCRE_PALE);
        Dessin.image(g, Dessin.gemme(r), x0, 46, 9, 9, 32, 32);
        Dessin.texte(g, r.libelle, x0 + 12, 47, (r.couleurSombre & 0xFFFFFF) | 0xFF000000);
        if (c.faction != null && !c.faction.isEmpty()) {
            String f = Dessin.couper(c.faction, lw - 60);
            Dessin.texte(g, f, x0 + lw - Dessin.font().width(f), 47, Dessin.ENCRE_PALE);
        }
        Dessin.texte(g, n > 0 ? "Exemplaires possédés : " + n : "Vous ne possédez plus cette carte.", x0, 59, n > 0 ? 0xFF2E5A1E : 0xFF8A2A1A);
        g.fill(x0, 70, x0 + lw, 71, 0x60603A1A);
        int hd = Dessin.paragraphe(g, c.description, x0, 75, lw, Dessin.ENCRE, 0, 6);
        int yl = 75 + hd + 5;
        Dessin.texte(g, "Histoire", x0, yl, 0xFF8A5A1A);
        g.fill(x0, yl + 9, x0 + lw, yl + 10, 0x40603A1A);
        int dispo = Math.max(1, (214 - (yl + 13)) / 10);
        int total = Dessin.lignes(c.lore, lw);
        defilement = Math.max(0, Math.min(defilement, Math.max(0, total - dispo)));
        Dessin.paragraphe(g, c.lore, x0, yl + 13, lw, 0xFF4A3220, defilement, dispo);
        if (total > dispo) {
            int bh = 214 - (yl + 13);
            int curseur = Math.max(8, bh * dispo / total);
            int pos = (bh - curseur) * defilement / Math.max(1, total - dispo);
            g.fill(x0 + lw + 3, yl + 13, x0 + lw + 5, yl + 13 + bh, 0x30603A1A);
            g.fill(x0 + lw + 3, yl + 13 + pos, x0 + lw + 5, yl + 13 + pos + curseur, 0xA06B4A1C);
        }
        bouton(g, x0, 220, 60, 13, "◀ Retour", true, mx, my, () -> {
            detail = null;
            sonPage();
        });
        if (n > 0) {
            String id = c.id;
            bouton(g, x0 + lw - 70, 220, 70, 13, "Voir au deck", true, mx, my, () -> Minecraft.getInstance().setScreen(new DeckScreen(id)));
        }
    }

    @Override
    protected void dessinerDessus(GuiGraphics g, int mx, int my, float pt) {
        if (detail == null && survolee != null) {
            Vues.Carte c = Donnees.fiche(survolee);
            if (c != null && !c.masque) {
                int n = Donnees.possedes(c.id);
                List<net.minecraft.network.chat.Component> l = List.of(
                        net.minecraft.network.chat.Component.literal(c.nom).withColor(Donnees.rarete(c).couleur & 0xFFFFFF),
                        net.minecraft.network.chat.Component.literal(Donnees.rarete(c).libelle + (n > 0 ? " · x" + n : " · non possédée")).withColor(0xAAAAAA),
                        net.minecraft.network.chat.Component.literal("Clic : fiche détaillée").withColor(0x777777));
                g.renderComponentTooltip(Dessin.font(), l, mx, my);
            }
        }
        survolee = null;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (detail != null) defilement -= (int) Math.signum(dy) * 2;
        else tourner(dy > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 263) { if (detail == null) tourner(-1); return true; }
        if (key == 262) { if (detail == null) tourner(1); return true; }
        if (key == 256 && detail != null) {
            detail = null;
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
