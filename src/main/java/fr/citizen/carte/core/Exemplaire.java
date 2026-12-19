package fr.citizen.carte.core;

/** Un exemplaire physique (virtuel) d'une carte : chaque exemplaire a son numéro de série unique. */
public final class Exemplaire {
    public long serie;
    public String carte;
    /** Date d'obtention par son propriétaire actuel (ms). */
    public long obtenu;
    /** Provenance : booster, librairie, echange, admin… */
    public String source;
    /** Version du dernier déplacement : sert à résoudre un éventuel doublon après un arrêt brutal. */
    public long version;

    public Exemplaire() { }

    public Exemplaire(long serie, String carte, long obtenu, String source, long version) {
        this.serie = serie;
        this.carte = carte;
        this.obtenu = obtenu;
        this.source = source;
        this.version = version;
    }
}
