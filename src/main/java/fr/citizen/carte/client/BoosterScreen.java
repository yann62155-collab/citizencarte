package fr.citizen.carte.client;

import com.mojang.math.Axis;
import fr.citizen.carte.core.Rarete;
import fr.citizen.carte.core.Vues;
import fr.citizen.carte.reseau.Reseau;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Ouverture d'un booster : le paquet apparaît, se déchire, les 5 cartes en sortent puis se retournent une à une.
 * Effets selon la rareté : simple (Classique), lueur bleue (Rare), lueur violette, éclair et particules (Épique).
 * Les cartes ont déjà été tirées et sauvegardées par le serveur ; « Récupérer mes cartes » les range dans le deck.
 */
public class BoosterScreen extends EcranBase {
    private static final int W = 420, H = 260;
    private static final int CL = 66, CH = 88, GAP = 12, CY = 70;
    private static final long T_SORTIE = 700, T_REVELATION = 1700, T_PAR_CARTE = 650, T_FLIP = 380;

    private final List<Vues.CarteTiree> cartes;
    private final long ouverture = System.currentTimeMillis();
    private long dechirure = -1;
    private final boolean[] revelee = new boolean[5];
    private boolean saute;
    private boolean recupere;
    private int zoom = -1;
    private long flash;
    private int flashCouleur;
    private final List<Particule> particules = new ArrayList<>();
    private final Random rnd = new Random();
    private long derniereImage = System.currentTimeMillis();

    private static final class Particule {
        float x, y, vx, vy, vie, max, taille;
        int couleur;
    }

    public BoosterScreen(List<Vues.CarteTiree> tirees) {
        super("Booster Citizen", W, H);
        List<Vues.CarteTiree> l = new ArrayList<>(tirees);
        // suspense : la carte la plus rare est révélée en dernier
        l.sort(Comparator.comparingInt(c -> Donnees.rarete(Donnees.fiche(c.carte)).ordinal()));
        this.cartes = l.size() > 5 ? l.subList(0, 5) : l;
        jouer(SoundEvents.BOOK_PUT, 0.8F);
    }

    private static void jouer(SoundEvent s, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch));
    }

    private long ecoule() {
        return System.currentTimeMillis() - ouverture;
    }

    private long depuisDechirure() {
        return dechirure < 0 ? -1 : System.currentTimeMillis() - dechirure;
    }

    private void dechirer() {
        if (dechirure >= 0) return;
        dechirure = System.currentTimeMillis();
        jouer(SoundEvents.BOOK_PAGE_TURN, 0.6F);
        jouer(SoundEvents.ITEM_PICKUP, 0.5F);
        for (int i = 0; i < 30; i++) particule(W / 2F + rnd.nextFloat() * 90 - 45, 70, (rnd.nextFloat() - 0.5F) * 80, -rnd.nextFloat() * 70,
                0xFFE8C870, 1.2F + rnd.nextFloat());
    }

    private boolean termine() {
        for (int i = 0; i < cartes.size(); i++) if (!revelee[i]) return false;
        return dechirure >= 0;
    }

    @Override
    protected void dessiner(GuiGraphics g, int mx, int my, float pt) {
        long maintenant = System.currentTimeMillis();
        float dt = Math.min(0.1F, (maintenant - derniereImage) / 1000F);
        derniereImage = maintenant;
        if (dechirure < 0 && ecoule() > 2600) dechirer();
        long td = depuisDechirure();

        // fond : lueur centrale
        int lueur = dechirure < 0 ? 0x302A0A40 : 0x403A1A60;
        for (int i = 0; i < 8; i++) {
            int m = i * 14;
            g.fill(W / 2 - 200 + m, 20 + m / 2, W / 2 + 200 - m, H - 20 - m / 2, lueur);
        }

        // révélations au fil du temps
        if (td >= 0) {
            for (int i = 0; i < cartes.size(); i++) {
                long debut = T_REVELATION + i * T_PAR_CARTE;
                if (!revelee[i] && (saute || td >= debut + T_FLIP / 2)) {
                    revelee[i] = true;
                    if (!saute) effetRevelation(i);
                }
            }
        }

        // paquet
        if (td < T_SORTIE + 600) dessinerPaquet(g, td);

        // cartes
        for (int i = 0; i < cartes.size(); i++) dessinerCarte(g, i, td, mx, my);

        // particules
        for (Iterator<Particule> it = particules.iterator(); it.hasNext(); ) {
            Particule p = it.next();
            p.vie += dt;
            if (p.vie >= p.max) {
                it.remove();
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vy += 40 * dt;
            float a = 1 - p.vie / p.max;
            int c = ((int) (a * ((p.couleur >>> 24) & 0xFF)) << 24) | (p.couleur & 0xFFFFFF);
            float s = p.taille;
            g.fill((int) p.x, (int) p.y, (int) (p.x + s + 1), (int) (p.y + s + 1), c);
        }

        // éclair des épiques
        long f = maintenant - flash;
        if (f < 450) {
            int a = (int) ((1 - f / 450F) * 120);
            g.fill(-gauche, -haut, W + gauche * 2 + 10, H + haut * 2 + 10, (a << 24) | (flashCouleur & 0xFFFFFF));
        }

        // textes et bouton
        if (dechirure < 0) {
            float b = 0.6F + 0.4F * (float) Math.sin(ecoule() / 300.0);
            int a = (int) (b * 255);
            Dessin.centreOmbre(g, "Cliquez sur le paquet pour l'ouvrir", W / 2, 228, (a << 24) | 0xF2D27A);
        } else if (termine()) {
            Dessin.centreOmbre(g, "Vos 5 nouvelles cartes", W / 2, 14, Dessin.OR_CLAIR);
            bouton(g, W / 2 - 80, 226, 160, 20, "Récupérer mes cartes", true, mx, my, this::recuperer);
        }
        if (zoom >= 0 && zoom < cartes.size()) dessinerZoom(g, mx, my);
    }

    private void dessinerPaquet(GuiGraphics g, long td) {
        int pl = 104, ph = 156;
        float x = W / 2F - pl / 2F, y = 50;
        float apparition = Math.min(1F, ecoule() / 600F);
        float flottement = (float) Math.sin(ecoule() / 450.0) * 3;
        float e = 0.6F + 0.4F * easeOut(apparition);
        float alpha = apparition;
        float tremble = 0;
        if (td >= 0 && td < 260) tremble = (float) Math.sin(td / 18.0) * 3 * (1 - td / 260F);
        float descente = 0;
        if (td > T_SORTIE - 100) {
            float p = Math.min(1F, (td - (T_SORTIE - 100)) / 700F);
            descente = easeIn(p) * 140;
            alpha *= 1 - p;
        }
        if (alpha <= 0.01F) return;
        int bande = (int) (ph * 0.17F);
        g.pose().pushPose();
        g.pose().translate(W / 2F + tremble, y + ph / 2F + flottement + descente, 0);
        g.pose().scale(e, e, 1);
        g.pose().translate(-pl / 2F, -ph / 2F, 0);
        Dessin.couleur(1, 1, 1, alpha);
        if (dechirure < 0) {
            Dessin.halo(g, 0, 0, pl, ph, 0xB45CFF, 0.5F + 0.3F * (float) Math.sin(ecoule() / 300.0));
            Dessin.couleur(1, 1, 1, alpha);
            g.blit(Dessin.BOOSTER, 0, 0, pl, ph, 0, 0, 256, 384, 256, 384);
        } else {
            // corps du paquet (sans la bande arrachée)
            g.blit(Dessin.BOOSTER, 0, bande, pl, ph - bande, 0, 384 * 0.17F, 256, (int) (384 * 0.83F), 256, 384);
            // bande arrachée qui s'envole
            float p = Math.min(1F, td / 600F);
            float ab = alpha * (1 - p);
            if (ab > 0.02F) {
                g.pose().pushPose();
                g.pose().translate(pl / 2F + p * 70, bande / 2F - p * 60, 0);
                g.pose().mulPose(Axis.ZP.rotationDegrees(p * 35));
                g.pose().translate(-pl / 2F, -bande / 2F, 0);
                Dessin.couleur(1, 1, 1, ab);
                g.blit(Dessin.BOOSTER, 0, 0, pl, bande, 0, 0, 256, (int) (384 * 0.17F), 256, 384);
                g.pose().popPose();
            }
            // lumière qui s'échappe du paquet ouvert
            int a = (int) (Math.max(0, 1 - td / 900F) * 160 * alpha);
            g.fill(6, bande - 2, pl - 6, bande + 3, (a << 24) | 0xFFE9A8);
        }
        Dessin.couleurNormale();
        g.pose().popPose();
    }

    private int xFinal(int i) {
        int total = cartes.size() * CL + (cartes.size() - 1) * GAP;
        return (W - total) / 2 + i * (CL + GAP);
    }

    private void dessinerCarte(GuiGraphics g, int i, long td, int mx, int my) {
        if (td < 0) return;
        long debutSortie = T_SORTIE - 200 + i * 90L;
        if (td < debutSortie && !saute) return;
        float p = saute ? 1F : Math.min(1F, (td - debutSortie) / 650F);
        float ep = easeOut(p);
        float x0 = W / 2F - CL / 2F, y0 = 70;
        float x = x0 + (xFinal(i) - x0) * ep;
        float y = y0 + (CY - y0) * ep - (float) Math.sin(p * Math.PI) * 40;
        float rot = (1 - ep) * (i - 2) * 12;

        Vues.CarteTiree t = cartes.get(i);
        Vues.Carte c = Donnees.fiche(t.carte);
        Rarete r = Donnees.rarete(c);
        long debutFlip = T_REVELATION + i * T_PAR_CARTE;
        float f = saute || revelee[i] && td >= debutFlip + T_FLIP ? 1F : td < debutFlip ? 0F : Math.min(1F, (td - debutFlip) / (float) T_FLIP);
        if (revelee[i] && saute) f = 1F;
        boolean face = f >= 0.5F;
        float sx = Math.abs((float) Math.cos(f * Math.PI));
        boolean survole = termine() && zoom < 0 && survol(mx, my, (int) x, (int) y, CL, CH);
        float agrandi = survole ? 1.08F : 1F;

        g.pose().pushPose();
        g.pose().translate(x + CL / 2F, y + CH / 2F + (survole ? -4 : 0), 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(rot));
        g.pose().scale(Math.max(0.02F, sx) * agrandi, agrandi, 1);
        g.pose().translate(-CL / 2F, -CH / 2F, 0);
        if (face) {
            long depuis = System.currentTimeMillis() - (dechirure + debutFlip + T_FLIP / 2);
            float vif = saute ? 0.4F : Math.max(0.35F, 1F - depuis / 1500F);
            float onde = 0.5F + 0.5F * (float) Math.sin(System.currentTimeMillis() / 250.0);
            if (r == Rarete.RARE) Dessin.halo(g, 0, 0, CL, CH, 0x4F9BFF, vif * (0.7F + 0.3F * onde));
            if (r == Rarete.EPIQUE) {
                Dessin.halo(g, -2, -2, CL + 4, CH + 4, 0xB45CFF, Math.min(1F, vif + 0.3F) * (0.7F + 0.3F * onde));
                Dessin.halo(g, 0, 0, CL, CH, 0xF2D27A, vif * 0.6F);
            }
            Dessin.carte(g, c, 0, 0, CL, CH, Dessin.Etat.POSSEDEE);
            if (r == Rarete.EPIQUE && rnd.nextInt(6) == 0) {
                particule(x + rnd.nextFloat() * CL, y + rnd.nextFloat() * CH, (rnd.nextFloat() - 0.5F) * 20, -10 - rnd.nextFloat() * 20,
                        rnd.nextBoolean() ? 0xFFD08CFF : 0xFFF2D27A, 1F);
            }
        } else {
            Dessin.carte(g, null, 0, 0, CL, CH, Dessin.Etat.DOS);
        }
        if (survole) Dessin.cadre(g, -1, -1, CL + 2, CH + 2, Dessin.OR_CLAIR);
        g.pose().popPose();

        if (face && f >= 1F) {
            int cx = xFinal(i) + CL / 2;
            Dessin.centreOmbre(g, Dessin.couper(c == null ? "?" : c.nom, CL + GAP - 2), cx, CY + CH + 8, 0xFFF0E6D0);
            Dessin.echelle(g, r.libelle.toUpperCase(), cx, CY + CH + 19, 0.8F, r.couleur, true, true);
        }
        if (survole) {
            int idx = i;
            zone((int) x, (int) y, CL, CH, () -> zoom = idx);
        }
    }

    private void effetRevelation(int i) {
        Vues.Carte c = Donnees.fiche(cartes.get(i).carte);
        Rarete r = Donnees.rarete(c);
        float cx = xFinal(i) + CL / 2F, cy = CY + CH / 2F;
        switch (r) {
            case CLASSIQUE -> {
                jouer(SoundEvents.BOOK_PAGE_TURN, 1.2F);
                for (int k = 0; k < 10; k++) particule(cx, cy, (rnd.nextFloat() - 0.5F) * 60, (rnd.nextFloat() - 0.8F) * 60, 0xFFE8C870, 1F);
            }
            case RARE -> {
                jouer(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F);
                jouer(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.6F);
                for (int k = 0; k < 28; k++) particule(cx, cy, (rnd.nextFloat() - 0.5F) * 130, (rnd.nextFloat() - 0.7F) * 120, 0xFF7FB8FF, 1.5F);
            }
            case EPIQUE -> {
                jouer(SoundEvents.ENCHANTMENT_TABLE_USE, 0.8F);
                jouer(SoundEvents.PLAYER_LEVELUP, 1.1F);
                jouer(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.7F);
                flash = System.currentTimeMillis();
                flashCouleur = 0xC080FF;
                for (int k = 0; k < 90; k++) {
                    double a = rnd.nextDouble() * Math.PI * 2;
                    float v = 40 + rnd.nextFloat() * 160;
                    particule(cx, cy, (float) Math.cos(a) * v, (float) Math.sin(a) * v - 30,
                            k % 3 == 0 ? 0xFFF2D27A : 0xFFC27BFF, 1.5F + rnd.nextFloat() * 1.5F);
                }
            }
        }
    }

    private void particule(float x, float y, float vx, float vy, int couleur, float taille) {
        if (particules.size() > 600) return;
        Particule p = new Particule();
        p.x = x; p.y = y; p.vx = vx; p.vy = vy; p.couleur = couleur; p.taille = taille;
        p.max = 0.7F + rnd.nextFloat() * 0.9F;
        particules.add(p);
    }

    private void dessinerZoom(GuiGraphics g, int mx, int my) {
        g.fill(-gauche, -haut, W + gauche * 2 + 10, H + haut * 2 + 10, 0xC0000000);
        Vues.Carte c = Donnees.fiche(cartes.get(zoom).carte);
        Rarete r = Donnees.rarete(c);
        int cl = 150, chh = 200, x = 40, y = 30;
        if (r != Rarete.CLASSIQUE) Dessin.halo(g, x, y, cl, chh, r.couleur, 0.8F);
        Dessin.carte(g, c, x, y, cl, chh, Dessin.Etat.POSSEDEE);
        int tx = 210, tw = 180;
        Dessin.panneau(g, tx - 8, 30, tw + 16, 200);
        if (c != null) {
            Dessin.echelle(g, Dessin.couper(c.nom, (int) (tw / 1.4F)), tx, 40, 1.4F, Dessin.OR_CLAIR, false, true);
            Dessin.texte(g, Dessin.couper(c.titre, tw), tx, 56, Dessin.TEXTE_PALE);
            Dessin.image(g, Dessin.gemme(r), tx, 68, 10, 10, 32, 32);
            Dessin.texteOmbre(g, r.libelle, tx + 13, 69, r.couleur);
            Dessin.texte(g, "N° #" + cartes.get(zoom).serie, tx + tw - Dessin.font().width("N° #" + cartes.get(zoom).serie), 69, Dessin.TEXTE_PALE);
            Dessin.paragraphe(g, c.description, tx, 84, tw, Dessin.TEXTE, 0, 13);
        }
        bouton(g, tx, 210, 80, 14, "Fermer", true, mx, my, () -> zoom = -1);
        zone(-gauche, -haut, W + gauche * 2, H + haut * 2, () -> zoom = -1);
    }

    @Override
    protected boolean clicVide(int x, int y) {
        if (dechirure < 0) {
            dechirer();
            return true;
        }
        if (!termine()) {
            saute = true;
            for (int i = 0; i < cartes.size(); i++) revelee[i] = true;
            Rarete max = Rarete.CLASSIQUE;
            for (Vues.CarteTiree t : cartes) {
                Rarete r = Donnees.rarete(Donnees.fiche(t.carte));
                if (r.ordinal() > max.ordinal()) max = r;
            }
            jouer(max == Rarete.EPIQUE ? SoundEvents.PLAYER_LEVELUP : max == Rarete.RARE ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.BOOK_PAGE_TURN, 1F);
            return true;
        }
        return false;
    }

    private void recuperer() {
        if (!recupere) {
            recupere = true;
            Reseau.action("booster_recuperer", "{}");
        }
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public void removed() {
        // fermeture sans le bouton : les cartes sont quand même rangées dans le deck
        if (!recupere) {
            recupere = true;
            Reseau.action("booster_recuperer", "{}");
        }
        super.removed();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256 && zoom >= 0) {
            zoom = -1;
            return true;
        }
        if ((key == 257 || key == 32) && termine() && zoom < 0) {
            recuperer();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private static float easeOut(float t) {
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private static float easeIn(float t) {
        return t * t;
    }
}
