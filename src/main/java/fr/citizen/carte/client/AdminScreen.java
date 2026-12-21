package fr.citizen.carte.client;

import com.google.gson.JsonObject;
import fr.citizen.carte.core.CarteDef;
import fr.citizen.carte.core.JsonStockage;
import fr.citizen.carte.core.Rarete;
import fr.citizen.carte.core.Reglages;
import fr.citizen.carte.core.Transaction;
import fr.citizen.carte.core.Vues;
import fr.citizen.carte.reseau.Reseau;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Administration des cartes (réservée aux administrateurs, chaque action est revérifiée par le serveur) :
 * cartes, illustrations, raretés, probabilités, prix, stock de la librairie, statistiques, transactions, joueurs.
 */
public class AdminScreen extends EcranBase {
    private static final int W = 440, H = 260;
    private static final String[] ONGLETS = {"Cartes", "Réglages", "Librairie", "Statistiques", "Transactions", "Joueurs"};

    private int onglet;
    private int defilement;
    private final Map<String, EditBox> champs = new HashMap<>();
    private final Map<String, Integer> ongletDe = new HashMap<>();
    private MultiLineEditBox description, lore;

    // formulaire carte
    private String carteChoisie;
    private boolean nouvelle;
    private Rarete rarete = Rarete.CLASSIQUE;
    private boolean active = true;
    // réglages
    private Reglages reglages;
    // joueurs
    private int carteJoueurs;

    public AdminScreen() {
        super("Administration des cartes", W, H);
        Reseau.action("admin_vue", "{}");
    }

    @Override
    protected boolean reductible() {
        return false;
    }

    private EditBox champ(String cle, int onglet, int x, int y, int w, int max, String filtre) {
        EditBox b = new EditBox(font, gauche + x, haut + y, w, 12, Component.literal(cle));
        b.setMaxLength(max);
        if (filtre != null) b.setFilter(s -> s.matches(filtre));
        champs.put(cle, b);
        ongletDe.put(cle, onglet);
        addRenderableWidget(b);
        return b;
    }

    private static final String NOMBRE = "-?\\d{0,10}";
    private static final String DECIMAL = "\\d{0,3}([.,]\\d{0,3})?";

    @Override
    protected void construire() {
        champs.clear();
        ongletDe.clear();
        // Cartes
        champ("id", 0, 160, 38, 130, 64, "[a-z0-9_]*");
        champ("personnage", 0, 298, 38, 132, 64, "[a-z0-9_]*");
        champ("nom", 0, 160, 60, 130, 48, null);
        champ("titre", 0, 298, 60, 132, 64, null);
        champ("faction", 0, 160, 82, 130, 64, null);
        champ("image", 0, 298, 82, 104, 80, null);
        champ("poids", 0, 298, 104, 40, 7, "\\d{0,7}");
        champ("ordre", 0, 346, 104, 40, 6, "\\d{0,6}");
        champ("prixRachat", 0, 160, 126, 60, 10, NOMBRE);
        champ("prixRevente", 0, 228, 126, 60, 10, NOMBRE);
        description = new MultiLineEditBox(font, gauche + 160, haut + 150, 270, 30, Component.literal("Description"), Component.literal("Description"));
        description.setCharacterLimit(600);
        lore = new MultiLineEditBox(font, gauche + 160, haut + 190, 270, 36, Component.literal("Histoire / lore"), Component.literal("Lore"));
        lore.setCharacterLimit(3000);
        addRenderableWidget(description);
        addRenderableWidget(lore);
        // Réglages
        champ("tauxEpique", 1, 14, 44, 46, 7, DECIMAL);
        champ("tauxRare", 1, 66, 44, 46, 7, DECIMAL);
        champ("tauxClassique", 1, 118, 44, 46, 7, DECIMAL);
        champ("tauxReste", 1, 170, 44, 46, 7, DECIMAL);
        champ("rachatClassique", 1, 14, 92, 60, 10, "\\d{0,10}");
        champ("rachatRare", 1, 80, 92, 60, 10, "\\d{0,10}");
        champ("rachatEpique", 1, 146, 92, 60, 10, "\\d{0,10}");
        champ("reventeClassique", 1, 14, 120, 60, 10, "\\d{0,10}");
        champ("reventeRare", 1, 80, 120, 60, 10, "\\d{0,10}");
        champ("reventeEpique", 1, 146, 120, 60, 10, "\\d{0,10}");
        champ("prixBooster", 1, 14, 148, 60, 10, "\\d{0,10}");
        champ("dureeEchange", 1, 80, 148, 60, 6, "\\d{0,6}");
        champ("nomMonnaie", 1, 240, 44, 90, 32, null);
        champ("nomMonnaiePluriel", 1, 336, 44, 90, 32, null);
        // Transactions
        champ("filtre", 4, 60, 30, 100, 36, null);
        // Joueurs
        champ("joueur", 5, 80, 40, 120, 36, null);
        champ("quantite", 5, 80, 84, 50, 4, "\\d{0,4}");
        champ("montant", 5, 80, 150, 90, 11, NOMBRE);
        champs.get("quantite").setValue("1");
        if (reglages != null) remplirReglages();
        if (carteChoisie != null) remplirCarte(trouver(carteChoisie));
    }

    private String v(String cle) {
        EditBox b = champs.get(cle);
        return b == null ? "" : b.getValue().trim();
    }

    private void set(String cle, Object valeur) {
        EditBox b = champs.get(cle);
        if (b != null) b.setValue(String.valueOf(valeur));
    }

    private long nombre(String cle, long defaut) {
        try {
            return Long.parseLong(v(cle));
        } catch (NumberFormatException e) {
            return defaut;
        }
    }

    private double decimal(String cle) {
        try {
            return Double.parseDouble(v(cle).replace(',', '.'));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ dessin

    @Override
    protected void dessiner(GuiGraphics g, int mx, int my, float pt) {
        for (Map.Entry<String, EditBox> e : champs.entrySet()) e.getValue().visible = ongletDe.get(e.getKey()) == onglet && confirmation == null;
        boolean formulaire = onglet == 0 && (carteChoisie != null || nouvelle) && confirmation == null;
        description.visible = formulaire;
        lore.visible = formulaire;
        if (onglet == 0 && !formulaire) for (String k : List.of("id", "personnage", "nom", "titre", "faction", "image", "poids", "ordre", "prixRachat", "prixRevente"))
            champs.get(k).visible = false;

        Dessin.panneau(g, 0, 0, W, H);
        Dessin.echelle(g, "Administration des cartes", 8, 6, 1.1F, Dessin.OR_CLAIR, false, true);
        for (int i = 0; i < ONGLETS.length; i++) {
            int k = i;
            onglet(g, 180 + i * 43, 4, 42, ONGLETS[i], onglet == i, mx, my, () -> changerOnglet(k));
        }
        Vues.Admin a = Donnees.admin;
        if (a == null) {
            Dessin.centre(g, "Chargement…", W / 2, 120, Dessin.TEXTE_PALE);
            return;
        }
        if (reglages == null && a.reglages != null) {
            reglages = copie(a.reglages);
            remplirReglages();
        }
        switch (onglet) {
            case 0 -> cartes(g, a, mx, my);
            case 1 -> reglages(g, a, mx, my);
            case 2 -> librairie(g, a, mx, my);
            case 3 -> statistiques(g, a);
            case 4 -> transactions(g, mx, my);
            default -> joueurs(g, a, mx, my);
        }
    }

    private void changerOnglet(int k) {
        onglet = k;
        defilement = 0;
        if (k == 4) demanderTransactions();
        if (k == 1 && Donnees.admin != null) {
            reglages = copie(Donnees.admin.reglages);
            remplirReglages();
        }
    }

    private static void etiquette(GuiGraphics g, String s, int x, int y) {
        Dessin.echelle(g, s, x, y, 0.75F, Dessin.TEXTE_PALE, false, false);
    }

    // ------------------------------------------------------------------ cartes

    private CarteDef trouver(String id) {
        if (Donnees.admin == null || id == null) return null;
        for (CarteDef d : Donnees.admin.cartes) if (d.id.equals(id)) return d;
        return null;
    }

    private void remplirCarte(CarteDef d) {
        if (d == null) return;
        set("id", d.id);
        set("personnage", d.personnage);
        set("nom", d.nom);
        set("titre", d.titre);
        set("faction", d.faction);
        set("image", d.image);
        set("poids", d.poids);
        set("ordre", d.ordre);
        set("prixRachat", d.prixRachat);
        set("prixRevente", d.prixRevente);
        description.setValue(d.description == null ? "" : d.description);
        lore.setValue(d.lore == null ? "" : d.lore);
        rarete = d.rarete;
        active = d.active;
    }

    private void cartes(GuiGraphics g, Vues.Admin a, int mx, int my) {
        int lx = 8, ly = 24, lw = 144, lh = 210, rh = 13;
        g.fill(lx, ly, lx + lw, ly + lh, 0x60000000);
        Dessin.cadre(g, lx, ly, lw, lh, Dessin.OR_SOMBRE);
        int visibles = lh / rh;
        defilement = Math.max(0, Math.min(defilement, Math.max(0, a.cartes.size() - visibles)));
        for (int i = 0; i < visibles && i + defilement < a.cartes.size(); i++) {
            CarteDef d = a.cartes.get(i + defilement);
            int y = ly + 1 + i * rh;
            boolean sel = d.id.equals(carteChoisie) && !nouvelle;
            if (sel || survol(mx, my, lx + 1, y, lw - 2, rh)) g.fill(lx + 1, y, lx + lw - 1, y + rh, sel ? 0x704A2F4E : 0x30FFFFFF);
            String s = d.nom + " · " + d.rarete.libelle + (d.active ? "" : " (off)");
            Dessin.texte(g, Dessin.couper(s, lw - 6), lx + 3, y + 2, d.active ? d.rarete.couleur : 0xFF777777);
            zone(lx + 1, y, lw - 2, rh, () -> {
                carteChoisie = d.id;
                nouvelle = false;
                remplirCarte(d);
            });
        }
        bouton(g, 8, 238, 70, 16, "Nouvelle", true, mx, my, this::nouvelleCarte);
        bouton(g, 82, 238, 70, 16, "Recharger", true, mx, my, () -> Reseau.action("admin_recharger", "{}"));

        if (carteChoisie == null && !nouvelle) {
            Dessin.centre(g, "Choisissez une carte ou créez-en une.", 295, 110, Dessin.TEXTE_PALE);
            Dessin.paragraphe(g, "Illustrations : déposez des PNG dans config/citizencarte/illustrations/ (puis « Recharger ») "
                    + "ou utilisez /cartes admin illustration <fichier.png> <lien>.", 162, 140, 266, Dessin.TEXTE_PALE, 0, 5);
            return;
        }
        etiquette(g, "Identifiant (définitif)", 160, 31);
        etiquette(g, "Personnage (ligne du livre)", 298, 31);
        etiquette(g, "Nom", 160, 53);
        etiquette(g, "Titre", 298, 53);
        etiquette(g, "Faction", 160, 75);
        etiquette(g, "Illustration (" + a.illustrations.size() + " fichiers)", 298, 75);
        if (!nouvelle) champs.get("id").setEditable(false);
        else champs.get("id").setEditable(true);
        bouton(g, 404, 81, 13, 14, "◀", !a.illustrations.isEmpty(), mx, my, () -> illustrationSuivante(a, -1));
        bouton(g, 418, 81, 13, 14, "▶", !a.illustrations.isEmpty(), mx, my, () -> illustrationSuivante(a, 1));
        etiquette(g, "Rareté", 160, 97);
        bouton(g, 160, 103, 66, 14, rarete.libelle, true, mx, my, () -> rarete = Rarete.values()[(rarete.ordinal() + 1) % 3]);
        etiquette(g, "État", 230, 97);
        bouton(g, 230, 103, 62, 14, active ? "Active" : "Désactivée", true, mx, my, () -> active = !active);
        etiquette(g, "Poids tirage", 298, 97);
        etiquette(g, "Ordre", 346, 97);
        etiquette(g, "Prix rachat (-1 = rareté)", 160, 119);
        etiquette(g, "Prix revente (-1 = rareté)", 228, 119);
        if (!nouvelle) {
            Integer circ = a.enCirculation.get(carteChoisie);
            Integer st = a.stock.get(carteChoisie);
            Dessin.texte(g, "Joueurs : " + (circ == null ? 0 : circ), 298, 124, Dessin.TEXTE_PALE);
            Dessin.texte(g, "Librairie : " + (st == null ? 0 : st), 298, 134, Dessin.TEXTE_PALE);
            Vues.Carte vc = Donnees.cartes.get(carteChoisie);
            if (vc != null) Dessin.carte(g, vc, 400, 104, 30, 40, Dessin.Etat.POSSEDEE);
        }
        etiquette(g, "Description", 160, 143);
        etiquette(g, "Histoire / lore", 160, 183);
        bouton(g, 160, 236, 100, 18, "Enregistrer", true, mx, my, this::enregistrerCarte);
        if (!nouvelle) {
            String id = carteChoisie;
            bouton(g, 330, 236, 100, 18, "Supprimer", true, mx, my, () -> confirmer(
                    "Supprimer la carte " + id + " ? Si des exemplaires existent, elle sera seulement désactivée.", () -> {
                        JsonObject o = new JsonObject();
                        o.addProperty("id", id);
                        Reseau.action("admin_supprimer", o.toString());
                    }));
        }
    }

    private void illustrationSuivante(Vues.Admin a, int d) {
        List<String> l = a.illustrations;
        int i = l.indexOf(v("image"));
        i = Math.floorMod(i + d, l.size());
        set("image", l.get(i));
    }

    private void nouvelleCarte() {
        nouvelle = true;
        carteChoisie = null;
        for (String k : List.of("id", "personnage", "nom", "titre", "faction", "image")) set(k, "");
        set("poids", 1);
        set("ordre", 100);
        set("prixRachat", -1);
        set("prixRevente", -1);
        description.setValue("");
        lore.setValue("");
        rarete = Rarete.CLASSIQUE;
        active = true;
    }

    private void enregistrerCarte() {
        CarteDef d = new CarteDef();
        d.id = v("id");
        d.personnage = v("personnage");
        d.nom = v("nom");
        d.titre = v("titre");
        d.faction = v("faction");
        d.image = v("image");
        d.poids = (int) nombre("poids", 1);
        d.ordre = (int) nombre("ordre", 100);
        d.prixRachat = nombre("prixRachat", -1);
        d.prixRevente = nombre("prixRevente", -1);
        d.description = description.getValue();
        d.lore = lore.getValue();
        d.rarete = rarete;
        d.active = active;
        String err = d.valider();
        if (err != null) {
            Donnees.notifier(err, true);
            return;
        }
        JsonObject o = new JsonObject();
        o.add("carte", JsonStockage.GSON.toJsonTree(d));
        Reseau.action("admin_carte", o.toString());
        carteChoisie = d.id;
        nouvelle = false;
    }

    // ------------------------------------------------------------------ réglages

    private void remplirReglages() {
        Reglages r = reglages;
        if (r == null) return;
        set("tauxEpique", r.tauxEpique);
        set("tauxRare", r.tauxRare);
        set("tauxClassique", r.tauxClassique);
        set("tauxReste", r.tauxReste);
        set("rachatClassique", r.rachatClassique);
        set("rachatRare", r.rachatRare);
        set("rachatEpique", r.rachatEpique);
        set("reventeClassique", r.reventeClassique);
        set("reventeRare", r.reventeRare);
        set("reventeEpique", r.reventeEpique);
        set("prixBooster", r.prixBooster);
        set("dureeEchange", r.dureeEchangeSecondes);
        set("nomMonnaie", r.nomMonnaie);
        set("nomMonnaiePluriel", r.nomMonnaiePluriel);
    }

    private static Reglages copie(Reglages r) {
        return JsonStockage.GSON.fromJson(JsonStockage.GSON.toJson(r), Reglages.class);
    }

    private Reglages lireReglages() {
        Reglages r = JsonStockage.GSON.fromJson(JsonStockage.GSON.toJson(reglages), Reglages.class);
        r.tauxEpique = decimal("tauxEpique");
        r.tauxRare = decimal("tauxRare");
        r.tauxClassique = decimal("tauxClassique");
        r.tauxReste = decimal("tauxReste");
        r.rachatClassique = nombre("rachatClassique", r.rachatClassique);
        r.rachatRare = nombre("rachatRare", r.rachatRare);
        r.rachatEpique = nombre("rachatEpique", r.rachatEpique);
        r.reventeClassique = nombre("reventeClassique", r.reventeClassique);
        r.reventeRare = nombre("reventeRare", r.reventeRare);
        r.reventeEpique = nombre("reventeEpique", r.reventeEpique);
        r.prixBooster = nombre("prixBooster", r.prixBooster);
        r.dureeEchangeSecondes = (int) nombre("dureeEchange", r.dureeEchangeSecondes);
        r.nomMonnaie = v("nomMonnaie");
        r.nomMonnaiePluriel = v("nomMonnaiePluriel");
        return r;
    }

    private void reglages(GuiGraphics g, Vues.Admin a, int mx, int my) {
        if (reglages == null) return;
        Dessin.texte(g, "Probabilités des boosters (%)", 14, 26, Dessin.OR);
        etiquette(g, "Épique", 14, 37);
        etiquette(g, "Rare", 66, 37);
        etiquette(g, "Classique", 118, 37);
        etiquette(g, "Taux restant", 170, 37);
        Reglages r = lireReglages();
        etiquette(g, "Taux restant attribué à :", 14, 61);
        String[] choix = {"CLASSIQUE", "RARE", "EPIQUE", "AUCUNE"};
        for (int i = 0; i < 4; i++) {
            String c = choix[i];
            bouton(g, 14 + i * 52, 67, 50, 12, c.equals("AUCUNE") ? "Aucune" : Rarete.depuis(c).libelle, true, mx, my, () -> reglages.resteAttribueA = c);
            if (c.equals(reglages.resteAttribueA)) Dessin.cadre(g, 13 + i * 52, 66, 52, 14, Dessin.OR_CLAIR);
        }
        Dessin.texte(g, "Prix de rachat (la librairie achète)", 14, 82, Dessin.OR);
        Dessin.texte(g, "Prix de revente (la librairie vend)", 14, 110, Dessin.OR);
        etiquette(g, "Prix d'un booster (0 = non vendu)", 14, 141);
        etiquette(g, "Durée d'un échange (s)", 80, 141);
        Dessin.texte(g, "Monnaie", 240, 26, Dessin.OR);
        etiquette(g, "Nom", 240, 37);
        etiquette(g, "Pluriel", 336, 37);
        String err = r.valider();
        Dessin.texte(g, "Probabilités finales :", 240, 66, Dessin.TEXTE);
        int y = 78;
        if (err == null) {
            for (Rarete rr : Rarete.values()) {
                Dessin.texte(g, String.format("%s : %.2f %%", rr.libelle, r.probabilitesFinales().get(rr)), 250, y, rr.couleur);
                y += 10;
            }
        } else Dessin.paragraphe(g, err, 250, y, 180, Dessin.ROUGE, 0, 3);
        Dessin.texte(g, "Monnaie utilisée : " + a.monnaie, 240, 116, Dessin.TEXTE_PALE);
        String[] modes = {"AUTO", "CITIZEN_ECONOMY", "INTERNE"};
        for (int i = 0; i < 3; i++) {
            String m = modes[i];
            bouton(g, 240 + i * 64, 128, 62, 12, m.equals("CITIZEN_ECONOMY") ? "Economy" : m.equals("AUTO") ? "Auto" : "Interne", true, mx, my,
                    () -> reglages.modeMonnaie = m);
            if (m.equals(reglages.modeMonnaie)) Dessin.cadre(g, 239 + i * 64, 127, 64, 14, Dessin.OR_CLAIR);
        }
        int ty = 168;
        bascule(g, 14, ty, "Stock illimité", reglages.stockIllimite, mx, my, () -> reglages.stockIllimite = !reglages.stockIllimite);
        bascule(g, 14, ty + 18, "Rachat actif", reglages.rachatActif, mx, my, () -> reglages.rachatActif = !reglages.rachatActif);
        bascule(g, 220, ty, "Librairie accessible partout", reglages.librairieAccesLibre, mx, my,
                () -> reglages.librairieAccesLibre = !reglages.librairieAccesLibre);
        bascule(g, 220, ty + 18, "Livre offert à la connexion", reglages.donnerLivreConnexion, mx, my,
                () -> reglages.donnerLivreConnexion = !reglages.donnerLivreConnexion);
        bascule(g, 220, ty + 36, "Catalogue en ligne (cartes ajoutées à chaud)", reglages.catalogueEnLigne, mx, my,
                () -> reglages.catalogueEnLigne = !reglages.catalogueEnLigne);
        bouton(g, 270, 232, 160, 18, "Vérifier le catalogue", true, mx, my, () -> Reseau.action("admin_catalogue", "{}"));
        bouton(g, 14, 232, 120, 18, "Enregistrer", err == null, mx, my, () -> {
            Reglages nr = lireReglages();
            JsonObject o = new JsonObject();
            o.add("reglages", JsonStockage.GSON.toJsonTree(nr));
            Reseau.action("admin_reglages", o.toString());
            reglages = nr;
        });
        bouton(g, 140, 232, 120, 18, "Annuler les modifs", true, mx, my, () -> {
            reglages = copie(Donnees.admin.reglages);
            remplirReglages();
        });
    }

    private void bascule(GuiGraphics g, int x, int y, String libelle, boolean v, int mx, int my, Runnable r) {
        bouton(g, x, y, 14, 14, v ? "✔" : "", true, mx, my, r);
        Dessin.texte(g, libelle, x + 20, y + 3, v ? Dessin.TEXTE : Dessin.TEXTE_PALE);
    }

    // ------------------------------------------------------------------ librairie

    private void librairie(GuiGraphics g, Vues.Admin a, int mx, int my) {
        Dessin.texte(g, "Stock de la librairie" + (a.reglages != null && a.reglages.stockIllimite ? " (stock illimité activé)" : ""), 10, 26, Dessin.OR);
        int ly = 40, rh = 16, visibles = 12;
        defilement = Math.max(0, Math.min(defilement, Math.max(0, a.cartes.size() - visibles)));
        for (int i = 0; i < visibles && i + defilement < a.cartes.size(); i++) {
            CarteDef d = a.cartes.get(i + defilement);
            int y = ly + i * rh;
            if (i % 2 == 0) g.fill(8, y, W - 8, y + rh, 0x20FFFFFF);
            Dessin.texte(g, Dessin.couper(d.nom + " · " + d.rarete.libelle, 170), 12, y + 4, d.rarete.couleur);
            Dessin.texte(g, "Stock : " + a.stock.getOrDefault(d.id, 0), 190, y + 4, Dessin.TEXTE);
            Dessin.texte(g, "Joueurs : " + a.enCirculation.getOrDefault(d.id, 0), 255, y + 4, Dessin.TEXTE_PALE);
            String id = d.id;
            bouton(g, 330, y + 1, 22, 13, "-1", true, mx, my, () -> stock(id, -1));
            bouton(g, 356, y + 1, 22, 13, "+1", true, mx, my, () -> stock(id, 1));
            bouton(g, 382, y + 1, 28, 13, "+10", true, mx, my, () -> stock(id, 10));
        }
        Dessin.texte(g, "Molette pour faire défiler. Prix et options : onglet Réglages.", 10, 240, Dessin.TEXTE_PALE);
    }

    private static void stock(String id, int delta) {
        JsonObject o = new JsonObject();
        o.addProperty("carte", id);
        o.addProperty("delta", delta);
        Reseau.action("admin_stock", o.toString());
    }

    // ------------------------------------------------------------------ statistiques

    private void statistiques(GuiGraphics g, Vues.Admin a) {
        var s = a.stats;
        if (s == null) return;
        int y = 28;
        Dessin.texte(g, "Boosters ouverts : " + s.boostersOuverts + " (" + s.boostersOuverts * 5 + " cartes)", 12, y, Dessin.TEXTE);
        y += 14;
        long total = Math.max(1, s.parRarete.values().stream().mapToLong(Long::longValue).sum());
        for (Rarete r : Rarete.values()) {
            long n = s.parRarete.getOrDefault(r.name(), 0L);
            double conf = a.probabilites.getOrDefault(r.name(), 0.0);
            Dessin.texte(g, String.format("%s : %d tirées · %.2f %% observé · %.2f %% configuré", r.libelle, n, n * 100.0 / total, conf), 20, y, r.couleur);
            y += 12;
        }
        y += 6;
        Dessin.texte(g, "Librairie : " + s.ventesLibrairie + " carte(s) rachetée(s) pour " + s.montantRachats
                + " · " + s.achatsLibrairie + " vendue(s) et " + s.boostersVendus + " booster(s) pour " + s.montantVentes, 12, y, Dessin.TEXTE);
        y += 12;
        Dessin.texte(g, "Échanges entre joueurs : " + s.echanges + " · Collections : " + a.joueurs
                + " · Opérations en cours : " + a.operationsEnCours, 12, y, Dessin.TEXTE);
        y += 16;
        Dessin.texte(g, "Tirages par carte :", 12, y, Dessin.OR);
        y += 12;
        int col = 0;
        for (CarteDef d : a.cartes) {
            long n = s.parCarte.getOrDefault(d.id, 0L);
            Dessin.texte(g, Dessin.couper(d.nom + " " + d.rarete.libelle + " : " + n, 135), 12 + col * 140, y, d.rarete.couleur);
            if (++col == 3) {
                col = 0;
                y += 10;
                if (y > 245) break;
            }
        }
    }

    // ------------------------------------------------------------------ transactions

    private void demanderTransactions() {
        JsonObject o = new JsonObject();
        o.addProperty("joueur", v("filtre"));
        Reseau.action("admin_transactions", o.toString());
    }

    private void transactions(GuiGraphics g, int mx, int my) {
        etiquette(g, "Joueur", 14, 33);
        bouton(g, 166, 29, 60, 14, "Filtrer", true, mx, my, this::demanderTransactions);
        List<Transaction> l = Donnees.transactionsAdmin;
        SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm");
        int visibles = 19;
        defilement = Math.max(0, Math.min(defilement, Math.max(0, l.size() - visibles)));
        for (int i = 0; i < visibles && i + defilement < l.size(); i++) {
            Transaction t = l.get(i + defilement);
            Dessin.texte(g, Dessin.couper("#" + t.id + " " + f.format(new Date(t.date)) + " " + Historique.decrire(t), W - 20), 10, 48 + i * 11, Dessin.TEXTE);
        }
        if (l.isEmpty()) Dessin.centre(g, "Aucune transaction.", W / 2, 120, Dessin.TEXTE_PALE);
    }

    // ------------------------------------------------------------------ joueurs

    private void joueurs(GuiGraphics g, Vues.Admin a, int mx, int my) {
        Dessin.texte(g, "Joueur :", 14, 43, Dessin.TEXTE);
        if (a.cartes.isEmpty()) return;
        carteJoueurs = Math.floorMod(carteJoueurs, a.cartes.size());
        CarteDef d = a.cartes.get(carteJoueurs);
        Dessin.texte(g, "Carte :", 14, 65, Dessin.TEXTE);
        bouton(g, 80, 61, 14, 14, "◀", true, mx, my, () -> carteJoueurs--);
        Dessin.texte(g, Dessin.couper(d.nom + " · " + d.rarete.libelle + " (" + d.id + ")", 220), 100, 65, d.rarete.couleur);
        bouton(g, 330, 61, 14, 14, "▶", true, mx, my, () -> carteJoueurs++);
        Dessin.texte(g, "Quantité :", 14, 87, Dessin.TEXTE);
        String id = d.id;
        bouton(g, 14, 108, 100, 16, "Donner la carte", true, mx, my, () -> adminJoueur("admin_donner", id));
        bouton(g, 120, 108, 100, 16, "Retirer la carte", true, mx, my, () -> adminJoueur("admin_retirer", id));
        bouton(g, 226, 108, 110, 16, "Donner des boosters", true, mx, my, () -> adminJoueur("admin_booster", id));
        Dessin.texte(g, "Bourse interne (si la monnaie n'est pas Citizen Economy) :", 14, 136, Dessin.OR);
        Dessin.texte(g, "Variation :", 14, 153, Dessin.TEXTE);
        bouton(g, 180, 149, 90, 16, "Appliquer", true, mx, my, () -> {
            JsonObject o = new JsonObject();
            o.addProperty("joueur", v("joueur"));
            o.addProperty("montant", nombre("montant", 0));
            Reseau.action("admin_bourse", o.toString());
        });
        Dessin.paragraphe(g, "Toutes ces actions sont enregistrées dans le journal des transactions. Les cartes engagées dans un "
                + "échange ou une vente en cours ne peuvent pas être retirées.", 14, 190, W - 28, Dessin.TEXTE_PALE, 0, 4);
    }

    private void adminJoueur(String type, String carte) {
        JsonObject o = new JsonObject();
        o.addProperty("joueur", v("joueur"));
        o.addProperty("carte", carte);
        o.addProperty("quantite", nombre("quantite", 1));
        Reseau.action(type, o.toString());
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        for (var c : children()) if (c instanceof AbstractWidget w && w.visible && w.isMouseOver(x, y)) return super.mouseScrolled(x, y, dx, dy);
        defilement -= (int) Math.signum(dy) * 2;
        return true;
    }
}
