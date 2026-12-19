package fr.citizen.carte.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Opération qui déplace de l'argent : journalisée avant d'être exécutée, rejouée au redémarrage si le
 * serveur s'est arrêté au milieu. Les cartes concernées restent réservées tant que l'opération existe.
 */
public final class OperationEnAttente {
    public enum Type { VENTE, ACHAT, ACHAT_BOOSTER, ECHANGE }
    public enum Phase { EXECUTION, COMPENSATION }

    public long id;
    public Type type;
    public Phase phase = Phase.EXECUTION;
    /** En compensation : nombre de mouvements effectués à annuler. */
    public int effectues;
    public long cree;
    public String joueur;
    public String joueurNom;
    public String autre;
    public String autreNom;
    public String carte;
    public int quantite;
    public long prixUnitaire;
    /** Séries réservées (au joueur, à la librairie ou des deux côtés d'un échange). */
    public List<Long> series = new ArrayList<>();
    public List<Long> seriesRetour = new ArrayList<>();
    public List<MouvementJournal> mouvements = new ArrayList<>();
    /** Identifiant de la proposition d'échange. */
    public long proposition;

    public static final class MouvementJournal {
        public String tx;
        public String de;
        public String deNom;
        public String vers;
        public String versNom;
        public long montant;
        public String motif;

        public Monnaie.Mouvement versMouvement() {
            return new Monnaie.Mouvement(UUID.fromString(tx), de == null ? null : UUID.fromString(de), deNom,
                    vers == null ? null : UUID.fromString(vers), versNom, montant, motif);
        }

        /** Mouvement inverse, avec un identifiant dérivé (idempotent lui aussi). */
        public Monnaie.Mouvement inverse() {
            UUID t = UUID.nameUUIDFromBytes((tx + "/annulation").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return new Monnaie.Mouvement(t, vers == null ? null : UUID.fromString(vers), versNom,
                    de == null ? null : UUID.fromString(de), deNom, montant, "Annulation : " + motif);
        }
    }
}
