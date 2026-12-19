package fr.citizen.carte.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.citizen.carte.core.Proposition;
import fr.citizen.carte.core.Rarete;
import fr.citizen.carte.core.Vues;
import fr.citizen.carte.reseau.Reseau;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Échanges entre joueurs : composer une proposition (cartes contre cartes, cartes contre Seigniorages, ou les deux),
 * consulter les propositions reçues (accepter / refuser) et envoyées (annuler). Chaque côté confirme.
 */
public class EchangeScreen extends EcranBase {
    private static final int W = 420, H = 250;

    private int onglet;
    private String cible, cibleNom;
    private final String carteInitiale;
    private final Map<String, Integer> donne = new LinkedHashMap<>();
    private final Map<String, Integer> demande = new LinkedHashMap<>();
    private int defG, defD, defListe;
    private EditBox argentDonne, argentDemande;

    public EchangeScreen(String carte) {
        super("Échanges de cartes", W, H);
        this.carteInitiale = carte;
        if (carte == null && !Donnees.recues.isEmpty()) onglet = 1;
        Reseau.action("joueurs", "{}");
    }

    @Override
    protected boolean reductible() {
        return false;
    }

    @Override
    protected void construire() {
        argentDonne = new EditBox(font, gauche + 92, haut + 200, 70, 14, Component.literal("0"));
        argentDemande = new EditBox(font, gauche + 300, haut + 200, 70, 14, Component.literal("0"));
        for (EditBox b : new EditBox[]{argentDonne, argentDemande}) {
            b.setMaxLength(9);
            b.setFilter(s -> s.matches("\\d{0,9}"));
            b.setValue("0");
            addRenderableWidget(b);
        }
    }

    private static long valeur(EditBox b) {
        try {
            return b == null || b.getValue().isEmpty() ? 0 : Long.parseLong(b.getValue());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    protected void dessiner(GuiGraphics g, int mx, int my, float pt) {
        Dessin.panneau(g, 0, 0, W, H);
        Dessin.echelle(g, "Échanges de cartes", 10, 8, 1.4F, Dessin.OR_CLAIR, false, true);
        String[] noms = {"Proposer", "Reçues (" + Donnees.recues.size() + ")", "Envoyées (" + Donnees.envoyees.size() + ")"};
        for (int i = 0; i < 3; i++) {
            int k = i;
            onglet(g, 200 + i * 70, 8, 68, noms[i], onglet == i, mx, my, () -> { onglet = k; defListe = 0; });
        }
        boolean champs = onglet == 0 && cible != null && confirmation == null;
        argentDonne.visible = champs;
        argentDemande.visible = champs;
        switch (onglet) {
            case 0 -> { if (cible == null) choisirJoueur(g, mx, my); else composer(g, mx, my); }
            case 1 -> propositions(g, mx, my, Donnees.recues, true);
            default -> propositions(g, mx, my, Donnees.envoyees, false);
        }
    }

    // ------------------------------------------------------------------ choix du joueur

    private void choisirJoueur(GuiGraphics g, int mx, int my) {
        Dessin.texte(g, "Avec quel joueur voulez-vous échanger ?", 14, 32, Dessin.TEXTE);
        List<Vues.JoueurEnLigne> l = Donnees.joueurs;
        if (l.isEmpty()) Dessin.centre(g, "Aucun autre joueur connecté.", W / 2, 110, Dessin.TEXTE_PALE);
        for (int i = 0; i < l.size() && i < 36; i++) {
            Vues.JoueurEnLigne j = l.get(i);
            int x = 14 + (i % 4) * 100, y = 48 + (i / 4) * 20;
            bouton(g, x, y, 94, 16, j.nom, true, mx, my, () -> choisir(j));
        }
        bouton(g, 14, 222, 70, 18, "Actualiser", true, mx, my, () -> Reseau.action("joueurs", "{}"));
        bouton(g, 90, 222, 70, 18, "Mon deck", true, mx, my, () -> Minecraft.getInstance().setScreen(new DeckScreen(null)));
    }

    private void choisir(Vues.JoueurEnLigne j) {
        cible = j.uuid;
        cibleNom = j.nom;
        Donnees.deckAutre = null;
        donne.clear();
        demande.clear();
        if (carteInitiale != null && Donnees.libres(carteInitiale) > 0) donne.put(carteInitiale, 1);
        JsonObject o = new JsonObject();
        o.addProperty("uuid", j.uuid);
        Reseau.action("deck_autre", o.toString());
    }

    // ------------------------------------------------------------------ composition

    private void composer(GuiGraphics g, int mx, int my) {
        Dessin.texte(g, "Échange avec " + cibleNom, 14, 30, Dessin.TEXTE);
        bouton(g, 330, 26, 76, 14, "Changer", true, mx, my, () -> { cible = null; Reseau.action("joueurs", "{}"); });

        // mes cartes
        Map<String, Integer> mes = new LinkedHashMap<>();
        for (Vues.Carte c : Donnees.cartes.values()) if (Donnees.libres(c.id) > 0) mes.put(c.id, Donnees.libres(c.id));
        defG = colonne(g, 10, "Je donne (clic : +1, clic droit : -1)", mes, donne, defG, mx, my);

        // ses cartes
        Map<String, Integer> siennes = new LinkedHashMap<>();
        Vues.DeckAutre d = Donnees.deckAutre;
        if (d != null && d.uuid.equals(cible)) d.cartes.forEach((k, v) -> siennes.put(k, v.size()));
        defD = colonne(g, 214, "Je demande à " + cibleNom, siennes, demande, defD, mx, my);
        if (d == null) Dessin.centre(g, "Chargement…", 214 + 98, 110, Dessin.TEXTE_PALE);

        Dessin.texte(g, "+ Seigniorages :", 14, 203, Dessin.TEXTE_PALE);
        Dessin.texte(g, "+ Seigniorages :", 218, 203, Dessin.TEXTE_PALE);
        int nDonne = donne.values().stream().mapToInt(Integer::intValue).sum();
        int nDemande = demande.values().stream().mapToInt(Integer::intValue).sum();
        long a = valeur(argentDonne), b = valeur(argentDemande);
        boolean ok = nDonne + nDemande > 0;
        String resume = "Vous donnez " + nDonne + " carte(s)" + (a > 0 ? " + " + Donnees.argent(a) : "")
                + " contre " + nDemande + " carte(s)" + (b > 0 ? " + " + Donnees.argent(b) : "") + ".";
        bouton(g, 110, 222, 200, 18, "Envoyer la proposition", ok, mx, my, () -> confirmer(
                "Proposer à " + cibleNom + " : " + resume + " Vos cartes proposées seront réservées jusqu'à sa réponse.", this::envoyer));
        if (!ok) Dessin.centre(g, "Ajoutez au moins une carte.", W / 2, 244 - 2, Dessin.TEXTE_PALE);
    }

    private int colonne(GuiGraphics g, int x, String titre, Map<String, Integer> dispo, Map<String, Integer> choix, int def, int mx, int my) {
        int w = 196, y0 = 52, rh = 18, h = 144;
        Dessin.texte(g, Dessin.couper(titre, w), x + 2, 42, Dessin.OR);
        g.fill(x, y0, x + w, y0 + h, 0x60000000);
        Dessin.cadre(g, x, y0, w, h, Dessin.OR_SOMBRE);
        List<String> ids = new ArrayList<>(dispo.keySet());
        int visibles = h / rh;
        def = Math.max(0, Math.min(def, Math.max(0, ids.size() - visibles)));
        if (ids.isEmpty()) Dessin.centre(g, "Aucune carte disponible", x + w / 2, y0 + 60, Dessin.TEXTE_PALE);
        for (int i = 0; i < visibles && i + def < ids.size(); i++) {
            String id = ids.get(i + def);
            int y = y0 + 1 + i * rh, max = dispo.get(id), pris = choix.getOrDefault(id, 0);
            if (pris > max) { pris = max; choix.put(id, max); }
            if (pris > 0) g.fill(x + 1, y, x + w - 1, y + rh - 1, 0x704A2F4E);
            else if (survol(mx, my, x + 1, y, w - 2, rh - 1)) g.fill(x + 1, y, x + w - 1, y + rh - 1, 0x30FFFFFF);
            Vues.Carte c = Donnees.fiche(id);
            boolean connue = c != null && !c.masque;
            Dessin.carte(g, c, x + 3, y + 1, 12, 16, connue ? Dessin.Etat.POSSEDEE : Dessin.Etat.INCONNUE);
            Rarete r = Donnees.rarete(c);
            Dessin.texte(g, Dessin.couper(connue ? c.nom : "Carte inconnue", w - 80), x + 19, y + 5, r.couleur);
            String q = pris + " / " + max;
            Dessin.texte(g, q, x + w - 6 - Dessin.font().width(q), y + 5, pris > 0 ? Dessin.OR_CLAIR : Dessin.TEXTE_PALE);
            int m = max;
            zone(x + 1, y, w - 2, rh - 1, () -> choix.merge(id, 1, (o, n) -> Math.min(m, o + n)));
        }
        return def;
    }

    @Override
    protected boolean clicDroit(int x, int y) {
        if (onglet != 0 || cible == null) return false;
        Map<String, Integer> choix = x < 210 ? donne : demande;
        int def = x < 210 ? defG : defD;
        int i = (y - 53) / 18;
        if (y < 52 || y > 196 || i < 0) return false;
        List<String> ids = new ArrayList<>();
        if (x < 210) { for (Vues.Carte c : Donnees.cartes.values()) if (Donnees.libres(c.id) > 0) ids.add(c.id); }
        else if (Donnees.deckAutre != null) ids.addAll(Donnees.deckAutre.cartes.keySet());
        if (i + def >= ids.size()) return false;
        String id = ids.get(i + def);
        choix.computeIfPresent(id, (k, v) -> v > 1 ? v - 1 : null);
        clic();
        return true;
    }

    private void envoyer() {
        JsonArray offre = new JsonArray(), dem = new JsonArray();
        for (Map.Entry<String, Integer> e : donne.entrySet()) {
            List<Long> s = new ArrayList<>(Donnees.collection.cartes.getOrDefault(e.getKey(), List.of()));
            s.removeIf(Donnees.collection.reserves::contains);
            s.sort(Comparator.reverseOrder());
            for (int i = 0; i < e.getValue() && i < s.size(); i++) offre.add(s.get(i));
        }
        if (Donnees.deckAutre != null) {
            for (Map.Entry<String, Integer> e : demande.entrySet()) {
                List<Long> s = new ArrayList<>(Donnees.deckAutre.cartes.getOrDefault(e.getKey(), List.of()));
                s.sort(Comparator.reverseOrder());
                for (int i = 0; i < e.getValue() && i < s.size(); i++) dem.add(s.get(i));
            }
        }
        JsonObject o = new JsonObject();
        o.addProperty("vers", cible);
        o.add("offre", offre);
        o.add("demande", dem);
        o.addProperty("argentDe", valeur(argentDonne));
        o.addProperty("argentVers", valeur(argentDemande));
        Reseau.action("proposer", o.toString());
        donne.clear();
        demande.clear();
        argentDonne.setValue("0");
        argentDemande.setValue("0");
        onglet = 2;
    }

    // ------------------------------------------------------------------ propositions

    private void propositions(GuiGraphics g, int mx, int my, List<Proposition> l, boolean recues) {
        if (l.isEmpty()) {
            Dessin.centre(g, recues ? "Aucune proposition reçue." : "Aucune proposition en attente.", W / 2, 110, Dessin.TEXTE_PALE);
            return;
        }
        int h = 58;
        defListe = Math.max(0, Math.min(defListe, Math.max(0, l.size() - 3)));
        for (int i = 0; i < 3 && i + defListe < l.size(); i++) {
            Proposition p = l.get(i + defListe);
            int y = 30 + i * (h + 4);
            Dessin.parchemin(g, 10, y, W - 20, h);
            long reste = Math.max(0, (p.expire - System.currentTimeMillis()) / 1000);
            Dessin.texte(g, (recues ? "De " + p.deNom : "À " + p.versNom) + " — expire dans " + reste / 60 + " min " + reste % 60 + " s", 16, y + 5, Dessin.ENCRE);
            String donneTxt = (p.offre.isEmpty() ? "aucune carte" : Historique.cartes(p.offreCartes)) + (p.argentDe > 0 ? " + " + Donnees.argent(p.argentDe) : "");
            String recoitTxt = (p.demande.isEmpty() ? "aucune carte" : Historique.cartes(p.demandeCartes)) + (p.argentVers > 0 ? " + " + Donnees.argent(p.argentVers) : "");
            String a = recues ? p.deNom + " donne : " : "Vous donnez : ";
            String b = recues ? "Vous donnez : " : p.versNom + " donne : ";
            Dessin.texte(g, Dessin.couper(a + donneTxt, W - 140), 16, y + 18, 0xFF2E5A1E);
            Dessin.texte(g, Dessin.couper(b + recoitTxt, W - 140), 16, y + 30, 0xFF8A2A1A);
            long id = p.id;
            String resume = a + donneTxt + ". " + b + recoitTxt + ".";
            if (recues) {
                bouton(g, W - 118, y + 14, 50, 16, "Accepter", true, mx, my, () -> confirmer(
                        "Accepter l'échange avec " + p.deNom + " ? " + resume, () -> repondre("accepter", id)));
                bouton(g, W - 64, y + 14, 50, 16, "Refuser", true, mx, my, () -> repondre("refuser", id));
            } else {
                bouton(g, W - 80, y + 14, 66, 16, "Annuler", true, mx, my, () -> repondre("annuler", id));
            }
        }
        if (l.size() > 3) Dessin.centre(g, "Molette : autres propositions (" + l.size() + ")", W / 2, 218, Dessin.TEXTE_PALE);
        bouton(g, 10, 228, 70, 16, "Mon deck", true, mx, my, () -> Minecraft.getInstance().setScreen(new DeckScreen(null)));
    }

    private static void repondre(String action, long id) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        Reseau.action(action, o.toString());
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int d = -(int) Math.signum(dy);
        if (onglet == 0) {
            int cx = (int) ((x - gauche) / echelle);
            if (cx < 210) defG += d; else defD += d;
        } else defListe += d;
        return true;
    }
}
