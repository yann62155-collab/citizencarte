package fr.citizen.carte.core;

import java.util.ArrayList;
import java.util.List;

/** Ligne du journal des transactions (transactions.jsonl). */
public final class Transaction {
    public long id;
    public long date;
    /** BOOSTER, VENTE, ACHAT, ACHAT_BOOSTER, ECHANGE, ADMIN_DON, ADMIN_RETRAIT, ADMIN_STOCK… */
    public String type;
    public String joueur;
    public String joueurNom;
    public String autre;
    public String autreNom;
    /** Séries et cartes concernées. */
    public List<Long> series = new ArrayList<>();
    public List<String> cartes = new ArrayList<>();
    /** Séries et cartes reçues en retour (échanges). */
    public List<Long> seriesRetour = new ArrayList<>();
    public List<String> cartesRetour = new ArrayList<>();
    public long montant;
    public long montantRetour;
    public String details = "";

    public boolean concerne(String uuid) {
        return uuid.equals(joueur) || uuid.equals(autre);
    }
}
