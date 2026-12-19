package fr.citizen.carte.core;

/** Résultat d'une opération : une valeur ou un message d'erreur destiné au joueur. */
public final class Resultat<T> {
    private final T valeur;
    private final String erreur;
    /** Échec temporaire (monnaie indisponible) : l'opération pourra être réessayée. */
    private final boolean temporaire;

    private Resultat(T valeur, String erreur, boolean temporaire) {
        this.valeur = valeur;
        this.erreur = erreur;
        this.temporaire = temporaire;
    }

    public static <T> Resultat<T> ok(T v) { return new Resultat<>(v, null, false); }
    public static <T> Resultat<T> echec(String message) { return new Resultat<>(null, message, false); }
    public static <T> Resultat<T> indisponible(String message) { return new Resultat<>(null, message, true); }

    public boolean reussi() { return erreur == null; }
    public T valeur() { return valeur; }
    public String erreur() { return erreur; }
    public boolean temporaire() { return temporaire; }

    public <U> Resultat<U> autre() { return new Resultat<>(null, erreur, temporaire); }

    @Override
    public String toString() { return reussi() ? "ok(" + valeur + ")" : "echec(" + erreur + ")"; }
}
