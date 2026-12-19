package fr.citizen.carte.core;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Accès à la monnaie du serveur (Seigniorages). Chaque mouvement porte un identifiant de transaction :
 * rejouer le même identifiant ne déplace jamais l'argent deux fois.
 */
public interface Monnaie {

    /** Un mouvement d'argent. de == null : argent versé par la librairie ; vers == null : argent payé à la librairie. */
    record Mouvement(UUID tx, UUID de, String deNom, UUID vers, String versNom, long montant, String motif) { }

    CompletableFuture<Resultat<Void>> appliquer(Mouvement m);

    CompletableFuture<Long> solde(UUID joueur, String nom);

    /** Nom affiché dans l'administration. */
    String nom();
}
