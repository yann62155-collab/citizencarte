package fr.citizen.carte.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;

/**
 * Base des écrans : un « canevas » de taille fixe centré (et réduit si la fenêtre est trop petite),
 * des boutons dessinés à chaque image (zones cliquables), une boîte de confirmation et les notifications.
 */
public abstract class EcranBase extends Screen {

    protected record Zone(int x, int y, int w, int h, Runnable action, boolean modal) { }

    protected final int cw, ch;
    protected float echelle = 1F;
    protected int gauche, haut;
    protected int sx, sy;
    private final List<Zone> zones = new ArrayList<>();
    private boolean dessinModal;
    protected String confirmation;
    protected Runnable siConfirme;

    protected EcranBase(String titre, int largeur, int hauteur) {
        super(Component.literal(titre));
        this.cw = largeur;
        this.ch = hauteur;
    }

    /** Les écrans avec champs de saisie ne sont pas réduits (les champs ne suivraient pas). */
    protected boolean reductible() {
        return true;
    }

    @Override
    protected void init() {
        echelle = reductible() ? Math.min(1F, Math.min((width - 8) / (float) cw, (height - 8) / (float) ch)) : 1F;
        gauche = (int) ((width - cw * echelle) / 2);
        haut = (int) ((height - ch * echelle) / 2);
        construire();
    }

    /** Création des champs de saisie (coordonnées écran : gauche + x, haut + y). */
    protected void construire() { }

    protected abstract void dessiner(GuiGraphics g, int mx, int my, float pt);

    /** Ce qui passe au-dessus des champs de saisie (infobulles…). */
    protected void dessinerDessus(GuiGraphics g, int mx, int my, float pt) { }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float pt) {
        g.fill(0, 0, width, height, 0xC8100A10);
        zones.clear();
        dessinModal = false;
        sx = (int) ((mouseX - gauche) / echelle);
        sy = (int) ((mouseY - haut) / echelle);
        g.pose().pushPose();
        g.pose().translate(gauche, haut, 0);
        g.pose().scale(echelle, echelle, 1);
        dessiner(g, confirmation != null ? -9999 : sx, confirmation != null ? -9999 : sy, pt);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        super.render(g, mouseX, mouseY, pt);
        g.pose().pushPose();
        g.pose().translate(gauche, haut, 400);
        g.pose().scale(echelle, echelle, 1);
        dessinerDessus(g, confirmation != null ? -9999 : sx, confirmation != null ? -9999 : sy, pt);
        if (confirmation != null) dessinerConfirmation(g);
        dessinerNotification(g);
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ zones et boutons

    protected boolean survol(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    protected void zone(int x, int y, int w, int h, Runnable action) {
        zones.add(new Zone(x, y, w, h, action, dessinModal));
    }

    /** Bouton doré ; inactif = grisé et non cliquable. */
    protected void bouton(GuiGraphics g, int x, int y, int w, int h, String libelle, boolean actif, int mx, int my, Runnable action) {
        boolean s = actif && survol(mx, my, x, y, w, h);
        g.fill(x, y, x + w, y + h, s ? 0xFF4A2F4E : actif ? 0xFF2A1A2C : 0xFF1C161C);
        Dessin.cadre(g, x, y, w, h, actif ? (s ? Dessin.OR_CLAIR : Dessin.OR) : 0xFF4A4040);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, s ? 0x40FFFFFF : 0x18FFFFFF);
        String t = Dessin.couper(libelle, w - 6);
        Dessin.centre(g, t, x + w / 2, y + (h - 8) / 2, actif ? (s ? 0xFFFFF0C0 : Dessin.TEXTE) : 0xFF7A7070);
        if (actif && action != null) zone(x, y, w, h, action);
    }

    protected void onglet(GuiGraphics g, int x, int y, int w, String libelle, boolean choisi, int mx, int my, Runnable action) {
        boolean s = survol(mx, my, x, y, w, 14);
        g.fill(x, y, x + w, y + 14, choisi ? 0xFF4A2F4E : s ? 0xFF35223A : 0xFF1E1420);
        Dessin.cadre(g, x, y, w, 14, choisi ? Dessin.OR_CLAIR : Dessin.OR_SOMBRE);
        Dessin.centre(g, Dessin.couper(libelle, w - 4), x + w / 2, y + 3, choisi ? 0xFFFFE9A8 : Dessin.TEXTE_PALE);
        zone(x, y, w, 14, action);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int bouton) {
        if (confirmation == null && super.mouseClicked(mouseX, mouseY, bouton)) return true;
        int x = (int) ((mouseX - gauche) / echelle), y = (int) ((mouseY - haut) / echelle);
        if (bouton == 1) {
            return clicDroit(x, y);
        }
        for (int i = zones.size() - 1; i >= 0; i--) {
            Zone z = zones.get(i);
            if (confirmation != null && !z.modal()) continue;
            if (x >= z.x() && y >= z.y() && x < z.x() + z.w() && y < z.y() + z.h()) {
                clic();
                z.action().run();
                return true;
            }
        }
        return clicVide(x, y);
    }

    protected boolean clicDroit(int x, int y) {
        return false;
    }

    protected boolean clicVide(int x, int y) {
        return false;
    }

    public static void clic() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
    }

    public static void sonPage() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1F));
    }

    // ------------------------------------------------------------------ confirmation

    protected void confirmer(String question, Runnable action) {
        confirmation = question;
        siConfirme = action;
        visibiliteChamps(false);
    }

    protected void visibiliteChamps(boolean v) {
        children().forEach(c -> {
            if (c instanceof net.minecraft.client.gui.components.AbstractWidget w) w.visible = v;
        });
    }

    private void dessinerConfirmation(GuiGraphics g) {
        dessinModal = true;
        g.fill(-gauche, -haut, cw + gauche * 2 + 10, ch + haut * 2 + 10, 0x90000000);
        int w = 240;
        int n = Dessin.lignes(confirmation, w - 20);
        int h = 46 + n * 10;
        int x = (cw - w) / 2, y = (ch - h) / 2;
        Dessin.panneau(g, x, y, w, h);
        Dessin.paragraphe(g, confirmation, x + 10, y + 10, w - 20, Dessin.TEXTE, 0, 20);
        bouton(g, x + 20, y + h - 24, 90, 16, "Confirmer", true, sx, sy, () -> {
            Runnable r = siConfirme;
            confirmation = null;
            siConfirme = null;
            visibiliteChamps(true);
            if (r != null) r.run();
        });
        bouton(g, x + w - 110, y + h - 24, 90, 16, "Annuler", true, sx, sy, () -> {
            confirmation = null;
            siConfirme = null;
            visibiliteChamps(true);
        });
        dessinModal = false;
    }

    private void dessinerNotification(GuiGraphics g) {
        long age = System.currentTimeMillis() - Donnees.notifTemps;
        if (Donnees.notif.isEmpty() || age > 4500) return;
        int w = Math.min(cw - 20, Dessin.font().width(Donnees.notif) + 16);
        int x = (cw - w) / 2, y = -2;
        float a = age > 3800 ? (4500 - age) / 700F : 1F;
        int alpha = (int) (a * 230) << 24;
        g.fill(x, y, x + w, y + 14, alpha | (Donnees.notifErreur ? 0x501818 : 0x1E3A1E));
        Dessin.cadre(g, x, y, w, 14, alpha | (Donnees.notifErreur ? 0xE05A4A : 0xC9A24A));
        Dessin.centre(g, Dessin.couper(Donnees.notif, w - 8), x + w / 2, y + 3, alpha | 0xFFF0E0);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (confirmation != null && key == 256) {
            confirmation = null;
            siConfirme = null;
            visibiliteChamps(true);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
