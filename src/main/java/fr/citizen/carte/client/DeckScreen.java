package fr.citizen.carte.client;

import com.google.gson.JsonObject;
import fr.citizen.carte.core.Rarete;
import fr.citizen.carte.core.Vues;
import fr.citizen.carte.reseau.Reseau;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * Deck du joueur : toutes ses cartes, filtres par rareté / doublons / uniques, valeur, et vente d'exemplaires
 * à l'unité à la librairie (chaque vente ne retire que les exemplaires choisis).
 */
public class DeckScreen extends EcranBase {
    private static final int W = 420, H = 250;
    private static final String[] FILTRES = {"Toutes", "Classique", "Rare", "Épique", "Doublons", "Uniques"};

    private int filtre;
    private int defilement;
    private String choisie;
    private int quantite = 1;

    public DeckScreen(String carte) {
        super("Mon deck de cartes", W, H);
        this.choisie = carte;
    }

    private List<String> liste() {
        List<String> l = new ArrayList<>();
        for (Vues.Carte c : Donnees.cartes.values()) {
            int n = Donnees.possedes(c.id);
            if (n <= 0) continue;
            Rarete r = Donnees.rarete(c);
            boolean ok = switch (filtre) {
                case 1 -> r == Rarete.CLASSIQUE;
                case 2 -> r == Rarete.RARE;
                case 3 -> r == Rarete.EPIQUE;
                case 4 -> n > 1;
                case 5 -> n == 1;
                default -> true;
            };
            if (ok) l.add(c.id);
        }
        // cartes possédées absentes du catalogue (cas rare) : affichées quand même
        if (filtre == 0) for (String id : Donnees.collection.cartes.keySet()) if (!Donnees.cartes.containsKey(id)) l.add(id);
        return l;
    }

    @Override
    protected void dessiner(GuiGraphics g, int mx, int my, float pt) {
        Dessin.panneau(g, 0, 0, W, H);
        Dessin.echelle(g, "Mon deck", 10, 8, 1.4F, Dessin.OR_CLAIR, false, true);
        int uniques = 0;
        for (List<Long> v : Donnees.collection.cartes.values()) if (!v.isEmpty()) uniques++;
        String stats = Donnees.totalExemplaires() + " cartes · " + uniques + " uniques · valeur " + Donnees.argent(Donnees.collection.valeur);
        Dessin.texte(g, Dessin.couper(stats, 300), W - 10 - Math.min(300, Dessin.font().width(stats)), 7, Dessin.TEXTE);
        String solde = Donnees.solde >= 0 ? "Solde : " + Donnees.argent(Donnees.solde) : "Solde : —";
        Dessin.texte(g, solde, W - 10 - Dessin.font().width(solde), 17, Dessin.OR);

        for (int i = 0; i < FILTRES.length; i++) {
            int f = i;
            onglet(g, 10 + i * 38, 30, 37, FILTRES[i], filtre == i, mx, my, () -> { filtre = f; defilement = 0; });
        }

        // liste
        int lx = 10, ly = 48, lw = 226, lh = 166, rh = 24;
        g.fill(lx, ly, lx + lw, ly + lh, 0x60000000);
        Dessin.cadre(g, lx, ly, lw, lh, Dessin.OR_SOMBRE);
        List<String> l = liste();
        int visibles = lh / rh;
        defilement = Math.max(0, Math.min(defilement, Math.max(0, l.size() - visibles)));
        if (choisie == null && !l.isEmpty()) choisie = l.get(0);
        if (l.isEmpty()) Dessin.centre(g, filtre == 0 ? "Aucune carte : ouvrez un booster !" : "Aucune carte dans ce filtre", lx + lw / 2, ly + 70, Dessin.TEXTE_PALE);
        for (int i = 0; i < visibles && i + defilement < l.size(); i++) {
            String id = l.get(i + defilement);
            Vues.Carte c = Donnees.fiche(id);
            int y = ly + 1 + i * rh;
            boolean sel = id.equals(choisie), h = survol(mx, my, lx + 1, y, lw - 2, rh - 1);
            if (sel || h) g.fill(lx + 1, y, lx + lw - 1, y + rh - 1, sel ? 0x704A2F4E : 0x40FFFFFF);
            Dessin.carte(g, c, lx + 4, y + 1, 16, 21, Dessin.Etat.POSSEDEE);
            Rarete r = Donnees.rarete(c);
            int n = Donnees.possedes(id), libres = Donnees.libres(id);
            Dessin.texte(g, Dessin.couper(c == null ? id : c.nom, 120), lx + 25, y + 3, Dessin.TEXTE);
            Dessin.texte(g, r.libelle + (libres < n ? " · " + (n - libres) + " engagée(s)" : ""), lx + 25, y + 13, r.couleur);
            String q = "x" + n;
            Dessin.texteOmbre(g, q, lx + lw - 8 - Dessin.font().width(q), y + 3, n > 1 ? Dessin.OR_CLAIR : Dessin.TEXTE);
            if (c != null) {
                String v = String.valueOf(c.prixRachat * n);
                Dessin.texte(g, v, lx + lw - 8 - Dessin.font().width(v), y + 13, Dessin.TEXTE_PALE);
            }
            zone(lx + 1, y, lw - 2, rh - 1, () -> { choisie = id; quantite = 1; });
        }
        if (l.size() > visibles) {
            int bh = lh - 4, cur = Math.max(10, bh * visibles / l.size());
            int pos = (bh - cur) * defilement / Math.max(1, l.size() - visibles);
            g.fill(lx + lw - 4, ly + 2 + pos, lx + lw - 2, ly + 2 + pos + cur, Dessin.OR_SOMBRE);
        }

        // panneau de droite : carte choisie
        int px = 244, pw = 166;
        Dessin.parchemin(g, px, 48, pw, 192);
        if (choisie != null && Donnees.possedes(choisie) > 0) {
            Vues.Carte c = Donnees.fiche(choisie);
            Rarete r = Donnees.rarete(c);
            int n = Donnees.possedes(choisie), libres = Donnees.libres(choisie);
            if (r != Rarete.CLASSIQUE) Dessin.halo(g, px + 8, 54, 60, 80, r.couleur, 0.6F);
            Dessin.carte(g, c, px + 8, 54, 60, 80, Dessin.Etat.POSSEDEE);
            int tx = px + 74, tw = pw - 80;
            Dessin.texte(g, Dessin.couper(c == null ? choisie : c.nom, tw), tx, 56, Dessin.ENCRE);
            Dessin.texte(g, r.libelle, tx, 67, (r.couleurSombre & 0xFFFFFF) | 0xFF000000);
            Dessin.texte(g, "Possédés : " + n, tx, 80, Dessin.ENCRE);
            Dessin.texte(g, "Disponibles : " + libres, tx, 90, libres < n ? 0xFF8A2A1A : Dessin.ENCRE_PALE);
            long rachat = c == null ? 0 : c.prixRachat;
            Dessin.texte(g, Dessin.couper("Rachat : " + Donnees.argent(rachat), tw), tx, 103, Dessin.ENCRE_PALE);
            List<Long> series = Donnees.collection.cartes.get(choisie);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; series != null && i < Math.min(series.size(), 8); i++) sb.append(i > 0 ? " #" : "#").append(series.get(i));
            if (series != null && series.size() > 8) sb.append(" …");
            Dessin.paragraphe(g, sb.toString(), tx, 115, tw, Dessin.ENCRE_PALE, 0, 2);

            // vente
            int vy = 142;
            g.fill(px + 6, vy - 3, px + pw - 6, vy - 2, 0x60603A1A);
            Dessin.texte(g, "Vendre à la librairie", px + 8, vy, Dessin.ENCRE);
            quantite = Math.max(1, Math.min(quantite, Math.max(1, libres)));
            boolean peutVendre = Donnees.catalogue.rachatActif && libres > 0;
            bouton(g, px + 8, vy + 12, 14, 13, "-", peutVendre && quantite > 1, mx, my, () -> quantite--);
            Dessin.centre(g, String.valueOf(quantite), px + 33, vy + 15, Dessin.ENCRE);
            bouton(g, px + 44, vy + 12, 14, 13, "+", peutVendre && quantite < libres, mx, my, () -> quantite++);
            bouton(g, px + 62, vy + 12, 28, 13, "Tout", peutVendre && libres > 1, mx, my, () -> quantite = libres);
            long total = rachat * quantite;
            Dessin.texte(g, Dessin.couper("= " + Donnees.argent(total), pw - 100), px + 94, vy + 15, 0xFF2E5A1E);
            String id = choisie;
            String nom = c == null ? choisie : c.nom;
            int q = quantite;
            bouton(g, px + 8, vy + 30, pw - 16, 15, Donnees.catalogue.rachatActif ? "Vendre " + q + " exemplaire(s)" : "Rachat fermé",
                    peutVendre, mx, my, () -> confirmer("Vendre " + q + " × " + nom + " (" + r.libelle + ") à la librairie pour "
                            + Donnees.argent(total) + " ? Les autres exemplaires restent dans votre deck.", () -> vendre(id, q, rachat)));
            if (!Donnees.catalogue.accesLibre)
                Dessin.echelle(g, "La vente se fait au présentoir de la librairie.", px + pw / 2F, vy + 48, 0.7F, Dessin.ENCRE_PALE, true, false);
            bouton(g, px + 8, vy + 58, (pw - 20) / 2, 14, "Échanger", libres > 0, mx, my,
                    () -> Minecraft.getInstance().setScreen(new EchangeScreen(id)));
            bouton(g, px + 12 + (pw - 20) / 2, vy + 58, (pw - 20) / 2, 14, "Fiche", true, mx, my,
                    () -> Minecraft.getInstance().setScreen(new LivreScreen()));
        } else {
            Dessin.centre(g, "Choisissez une carte", px + pw / 2, 130, Dessin.ENCRE_PALE);
        }

        bouton(g, 10, 222, 70, 18, "Livre", true, mx, my, () -> Minecraft.getInstance().setScreen(new LivreScreen()));
        bouton(g, 86, 222, 70, 18, "Librairie", true, mx, my, () -> Reseau.action("ouvrir", "{\"ecran\":\"librairie\"}"));
        int n = Donnees.recues.size();
        bouton(g, 162, 222, 74, 18, n > 0 ? "Échanges (" + n + ")" : "Échanges", true, mx, my,
                () -> Minecraft.getInstance().setScreen(new EchangeScreen(null)));
    }

    private void vendre(String carte, int q, long prix) {
        JsonObject o = new JsonObject();
        o.addProperty("carte", carte);
        o.addProperty("quantite", q);
        o.addProperty("prix", prix);
        Reseau.action("vendre", o.toString());
        quantite = 1;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        defilement -= (int) Math.signum(dy);
        return true;
    }
}
