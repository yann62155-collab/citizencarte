package fr.citizen.carte.client;

import fr.citizen.carte.core.Transaction;
import fr.citizen.carte.core.Vues;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Descriptions lisibles des transactions. */
public final class Historique {
    private Historique() { }

    public static String cartes(List<String> ids) {
        Map<String, Integer> n = new LinkedHashMap<>();
        for (String id : ids) n.merge(id, 1, Integer::sum);
        StringBuilder sb = new StringBuilder();
        n.forEach((id, k) -> {
            Vues.Carte c = Donnees.fiche(id);
            String nom = c == null || c.masque ? id : c.nom + " " + Donnees.rarete(c).libelle;
            if (sb.length() > 0) sb.append(", ");
            sb.append(k > 1 ? k + "× " : "").append(nom);
        });
        return sb.toString();
    }

    public static String decrire(Transaction t) {
        String qui = t.joueurNom == null ? "" : t.joueurNom;
        return switch (t.type) {
            case "BOOSTER" -> qui + " ouvre un booster : " + cartes(t.cartes);
            case "VENTE" -> qui + " vend " + cartes(t.cartes) + " (" + Donnees.argent(t.montant) + ")";
            case "ACHAT" -> qui + " achète " + cartes(t.cartes) + " (" + Donnees.argent(t.montant) + ")";
            case "ACHAT_BOOSTER" -> qui + " achète " + t.details + " (" + Donnees.argent(t.montant) + ")";
            case "ECHANGE" -> qui + " ↔ " + t.autreNom + " : " + (t.cartes.isEmpty() ? "—" : cartes(t.cartes))
                    + (t.montant > 0 ? " + " + Donnees.argent(t.montant) : "") + " contre "
                    + (t.cartesRetour.isEmpty() ? "—" : cartes(t.cartesRetour)) + (t.montantRetour > 0 ? " + " + Donnees.argent(t.montantRetour) : "");
            case "ADMIN_DON" -> "Don à " + qui + " : " + cartes(t.cartes) + " (" + t.details + ")";
            case "ADMIN_RETRAIT" -> "Retrait à " + qui + " : " + cartes(t.cartes) + " (" + t.details + ")";
            case "ADMIN_STOCK_AJOUT" -> "Stock librairie + " + cartes(t.cartes) + " (" + t.details + ")";
            case "ADMIN_STOCK_RETRAIT" -> "Stock librairie − " + cartes(t.cartes) + " (" + t.details + ")";
            case "ADMIN_BOURSE" -> "Bourse de " + qui + " : " + (t.montant >= 0 ? "+" : "") + t.montant + " (" + t.details + ")";
            default -> t.type + " " + qui + " " + (t.details == null ? "" : t.details);
        };
    }
}
