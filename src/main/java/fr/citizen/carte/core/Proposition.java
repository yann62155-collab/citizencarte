package fr.citizen.carte.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Proposition d'échange entre deux joueurs. */
public final class Proposition {
    public enum Etat { EN_ATTENTE, EN_COURS, ACCEPTEE, REFUSEE, ANNULEE, EXPIREE, ECHOUEE }

    public long id;
    public UUID de;
    public String deNom;
    public UUID vers;
    public String versNom;
    /** Séries proposées par l'expéditeur. */
    public List<Long> offre = new ArrayList<>();
    public List<String> offreCartes = new ArrayList<>();
    /** Séries demandées au destinataire. */
    public List<Long> demande = new ArrayList<>();
    public List<String> demandeCartes = new ArrayList<>();
    /** Seigniorages versés par l'expéditeur au destinataire. */
    public long argentDe;
    /** Seigniorages versés par le destinataire à l'expéditeur. */
    public long argentVers;
    public long cree;
    public long expire;
    public Etat etat = Etat.EN_ATTENTE;
    public String raison = "";
}
