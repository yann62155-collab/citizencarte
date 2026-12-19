package fr.citizen.carte.client;

import com.google.gson.JsonObject;
import fr.citizen.carte.core.Rarete;
import fr.citizen.carte.core.Transaction;
import fr.citizen.carte.core.Vues;
import fr.citizen.carte.reseau.Reseau;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Librairie officielle des cartes : stock partagé entre tous les joueurs, achat, rachat et historique. */
public class LibrairieScreen extends EcranBase {
    private static final int W = 420, H = 250;
    private static final String BOOSTER = "#booster";

    private int onglet;
    private int defilement;
    private String choisie;
    private int quantite = 1;

    public LibrairieScreen() {
        super("Librairie de cartes Citizen", W, H);
    }

    @Override
    protected void dessiner(GuiGraphics g, int mx, int my, float pt) {
        Dessin.panneau(g, 0, 0, W, H);
        Dessin.echelle(g, "Librairie de Cartes", 10, 8, 1.4F, Dessin.OR_CLAIR, false, true);
        Dessin.texte(g, "Marché officiel de Citizen", 10, 21, Dessin.TEXTE_PALE);
        String solde = Donnees.solde >= 0 ? "Solde : " + Donnees.argent(Donnees.solde) : "Solde : —";
        Dessin.texte(g, solde, W - 10 - Dessin.font().width(solde), 8, Dessin.OR);
        String[] noms = {"Acheter", "Vendre", "Mon historique"};
        for (int i = 0; i < noms.length; i++) {
            int k = i;
            onglet(g, 230 + i * 60, 22, 58, noms[i], onglet == i, mx, my, () -> changerOnglet(k));
        }
        switch (onglet) {
            case 0 -> acheter(g, mx, my);
            case 1 -> vendre(g, mx, my);
            default -> historique(g);
        }
        bouton(g, 10, 222, 70, 18, "Mon deck", true, mx, my, () -> Minecraft.getInstance().setScreen(new DeckScreen(null)));
        bouton(g, 86, 222, 70, 18, "Livre", true, mx, my, () -> Minecraft.getInstance().setScreen(new LivreScreen()));
    }

    private void changerOnglet(int k) {
        onglet = k;
        defilement = 0;
        choisie = null;
        quantite = 1;
        if (k == 2) Reseau.action("transactions", "{}");
    }

    // ------------------------------------------------------------------ liste commune

    private interface Ligne { void dessiner(GuiGraphics g, String id, int x, int y, int w); }

    private void liste(GuiGraphics g, List<String> ids, int mx, int my, Ligne ligne, String vide) {
        int lx = 10, ly = 40, lw = 226, lh = 176, rh = 24;
        g.fill(lx, ly, lx + lw, ly + lh, 0x60000000);
        Dessin.cadre(g, lx, ly, lw, lh, Dessin.OR_SOMBRE);
        int visibles = lh / rh;
        defilement = Math.max(0, Math.min(defilement, Math.max(0, ids.size() - visibles)));
        if (choisie == null && !ids.isEmpty()) choisie = ids.get(0);
        if (choisie != null && !ids.contains(choisie)) choisie = ids.isEmpty() ? null : ids.get(0);
        if (ids.isEmpty()) Dessin.centre(g, vide, lx + lw / 2, ly + 80, Dessin.TEXTE_PALE);
        for (int i = 0; i < visibles && i + defilement < ids.size(); i++) {
            String id = ids.get(i + defilement);
            int y = ly + 1 + i * rh;
            boolean sel = id.equals(choisie), h = survol(mx, my, lx + 1, y, lw - 2, rh - 1);
            if (sel || h) g.fill(lx + 1, y, lx + lw - 1, y + rh - 1, sel ? 0x704A2F4E : 0x40FFFFFF);
            ligne.dessiner(g, id, lx + 4, y + 1, lw - 8);
            zone(lx + 1, y, lw - 2, rh - 1, () -> { choisie = id; quantite = 1; });
        }
    }

    private static void ligneCarte(GuiGraphics g, Vues.Carte c, int x, int y, int w, String droite1, String droite2, boolean connue) {
        Rarete r = Donnees.rarete(c);
        Dessin.carte(g, c, x, y, 16, 21, connue ? Dessin.Etat.POSSEDEE : Dessin.Etat.INCONNUE);
        Dessin.texte(g, Dessin.couper(connue ? c.nom : "Carte inconnue", w - 110), x + 21, y + 2, Dessin.TEXTE);
        Dessin.texte(g, r.libelle, x + 21, y + 12, r.couleur);
        Dessin.texte(g, droite1, x + w - Dessin.font().width(droite1), y + 2, Dessin.OR_CLAIR);
        Dessin.texte(g, droite2, x + w - Dessin.font().width(droite2), y + 12, Dessin.TEXTE_PALE);
    }

    // ------------------------------------------------------------------ achat

    private void acheter(GuiGraphics g, int mx, int my) {
        List<String> ids = new ArrayList<>();
        if (Donnees.librairie.prixBooster > 0) ids.add(BOOSTER);
        for (Vues.LigneStock l : Donnees.librairie.lignes) ids.add(l.carte);
        liste(g, ids, mx, my, (gg, id, x, y, w) -> {
            if (id.equals(BOOSTER)) {
                Dessin.image(gg, Dessin.BOOSTER, x + 2, y, 14, 21, 256, 384);
                Dessin.texte(gg, "Booster Citizen", x + 21, y + 2, Dessin.TEXTE);
                Dessin.texte(gg, "5 cartes aléatoires", x + 21, y + 12, 0xFFB45CFF);
                String p = Donnees.argent(Donnees.librairie.prixBooster);
                Dessin.texte(gg, p, x + w - Dessin.font().width(p), y + 2, Dessin.OR_CLAIR);
                return;
            }
            Vues.LigneStock l = ligne(id);
            Vues.Carte c = Donnees.fiche(id);
            String stock = Donnees.librairie.illimite && l.quantite == 0 ? "Stock : ∞" : "Stock : " + l.quantite;
            ligneCarte(gg, c, x, y, w, Donnees.argent(l.prix), stock, c != null && !c.masque);
        }, "La librairie n'a aucune carte en stock.");

        int px = 244, pw = 166;
        Dessin.parchemin(g, px, 40, pw, 176);
        if (choisie == null) return;
        boolean booster = choisie.equals(BOOSTER);
        Vues.LigneStock l = booster ? null : ligne(choisie);
        if (!booster && l == null) return;
        Vues.Carte c = booster ? null : Donnees.fiche(choisie);
        boolean connue = c != null && !c.masque;
        if (booster) Dessin.image(g, Dessin.BOOSTER, px + pw / 2 - 30, 48, 60, 90, 256, 384);
        else {
            Rarete r = Donnees.rarete(c);
            if (r != Rarete.CLASSIQUE && connue) Dessin.halo(g, px + pw / 2 - 34, 48, 68, 90, r.couleur, 0.6F);
            Dessin.carte(g, c, px + pw / 2 - 34, 48, 68, 90, connue ? Dessin.Etat.POSSEDEE : Dessin.Etat.INCONNUE);
        }
        String nom = booster ? "Booster Citizen" : connue ? c.nom : "Carte inconnue (" + Donnees.rarete(c).libelle + ")";
        Dessin.centre(g, Dessin.couper(nom, pw - 10), px + pw / 2, 144, Dessin.ENCRE);
        long prix = booster ? Donnees.librairie.prixBooster : l.prix;
        int max = booster ? 16 : Donnees.librairie.illimite && l.quantite == 0 ? 16 : Math.min(64, l.quantite);
        quantite = Math.max(1, Math.min(quantite, Math.max(1, max)));
        int y = 158;
        bouton(g, px + 30, y, 14, 13, "-", quantite > 1, mx, my, () -> quantite--);
        Dessin.centre(g, String.valueOf(quantite), px + pw / 2, y + 3, Dessin.ENCRE);
        bouton(g, px + pw - 44, y, 14, 13, "+", quantite < max, mx, my, () -> quantite++);
        long total = prix * quantite;
        Dessin.centre(g, Dessin.couper("Total : " + Donnees.argent(total), pw - 10), px + pw / 2, y + 18, 0xFF2E5A1E);
        int q = quantite;
        String id = choisie;
        bouton(g, px + 10, y + 32, pw - 20, 16, "Acheter", max > 0, mx, my, () -> confirmer(
                "Acheter " + q + " × " + nom + " pour " + Donnees.argent(total) + " ?", () -> {
                    JsonObject o = new JsonObject();
                    o.addProperty("quantite", q);
                    o.addProperty("prix", prix);
                    if (booster) Reseau.action("acheter_booster", o.toString());
                    else {
                        o.addProperty("carte", id);
                        Reseau.action("acheter", o.toString());
                    }
                    quantite = 1;
                }));
    }

    private static Vues.LigneStock ligne(String id) {
        for (Vues.LigneStock l : Donnees.librairie.lignes) if (l.carte.equals(id)) return l;
        return null;
    }

    // ------------------------------------------------------------------ rachat

    private void vendre(GuiGraphics g, int mx, int my) {
        List<String> ids = new ArrayList<>();
        for (Vues.Carte c : Donnees.cartes.values()) if (Donnees.possedes(c.id) > 0) ids.add(c.id);
        liste(g, ids, mx, my, (gg, id, x, y, w) -> {
            Vues.Carte c = Donnees.fiche(id);
            ligneCarte(gg, c, x, y, w, Donnees.argent(c.prixRachat), "x" + Donnees.possedes(id), true);
        }, "Vous n'avez aucune carte à vendre.");
        int px = 244, pw = 166;
        Dessin.parchemin(g, px, 40, pw, 176);
        if (!Donnees.librairie.rachatActif) {
            Dessin.centre(g, "La librairie ne rachète pas", px + pw / 2, 120, 0xFF8A2A1A);
            Dessin.centre(g, "de cartes en ce moment.", px + pw / 2, 130, 0xFF8A2A1A);
            return;
        }
        if (choisie == null) return;
        Vues.Carte c = Donnees.fiche(choisie);
        if (c == null) return;
        int libres = Donnees.libres(choisie), n = Donnees.possedes(choisie);
        Rarete r = Donnees.rarete(c);
        if (r != Rarete.CLASSIQUE) Dessin.halo(g, px + pw / 2 - 34, 48, 68, 90, r.couleur, 0.6F);
        Dessin.carte(g, c, px + pw / 2 - 34, 48, 68, 90, Dessin.Etat.POSSEDEE);
        Dessin.centre(g, Dessin.couper(c.nom + " · " + r.libelle, pw - 10), px + pw / 2, 142, Dessin.ENCRE);
        Dessin.centre(g, "Possédés : " + n + (libres < n ? " (" + libres + " libres)" : ""), px + pw / 2, 152, Dessin.ENCRE_PALE);
        quantite = Math.max(1, Math.min(quantite, Math.max(1, libres)));
        int y = 164;
        bouton(g, px + 30, y, 14, 13, "-", quantite > 1, mx, my, () -> quantite--);
        Dessin.centre(g, String.valueOf(quantite), px + pw / 2, y + 3, Dessin.ENCRE);
        bouton(g, px + pw - 44, y, 14, 13, "+", quantite < libres, mx, my, () -> quantite++);
        long total = c.prixRachat * quantite;
        Dessin.centre(g, Dessin.couper("Vous recevez : " + Donnees.argent(total), pw - 10), px + pw / 2, y + 17, 0xFF2E5A1E);
        int q = quantite;
        String id = choisie;
        long prix = c.prixRachat;
        bouton(g, px + 10, y + 30, pw - 20, 16, "Vendre à la librairie", libres > 0, mx, my, () -> confirmer(
                "Vendre " + q + " × " + c.nom + " (" + r.libelle + ") pour " + Donnees.argent(total) + " ?", () -> {
                    JsonObject o = new JsonObject();
                    o.addProperty("carte", id);
                    o.addProperty("quantite", q);
                    o.addProperty("prix", prix);
                    Reseau.action("vendre", o.toString());
                    quantite = 1;
                }));
    }

    // ------------------------------------------------------------------ historique

    private void historique(GuiGraphics g) {
        int lx = 10, ly = 40, lw = 400, lh = 176;
        g.fill(lx, ly, lx + lw, ly + lh, 0x60000000);
        Dessin.cadre(g, lx, ly, lw, lh, Dessin.OR_SOMBRE);
        List<Transaction> l = Donnees.transactions;
        if (l.isEmpty()) {
            Dessin.centre(g, "Aucune transaction récente.", lx + lw / 2, ly + 80, Dessin.TEXTE_PALE);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm");
        int visibles = (lh - 4) / 11;
        defilement = Math.max(0, Math.min(defilement, Math.max(0, l.size() - visibles)));
        for (int i = 0; i < visibles && i + defilement < l.size(); i++) {
            Transaction t = l.get(i + defilement);
            String s = f.format(new Date(t.date)) + "  " + Historique.decrire(t);
            Dessin.texte(g, Dessin.couper(s, lw - 10), lx + 5, ly + 4 + i * 11, Dessin.TEXTE);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        defilement -= (int) Math.signum(dy);
        return true;
    }
}
