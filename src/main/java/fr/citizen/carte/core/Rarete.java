package fr.citizen.carte.core;

/** Les trois raretés validées des cartes Citizen. Aucune autre rareté n'existe. */
public enum Rarete {
    CLASSIQUE("Classique", 0xFFC98B4A, 0xFF6B4220),
    RARE("Rare", 0xFF4F9BFF, 0xFF1C3D78),
    EPIQUE("Épique", 0xFFB45CFF, 0xFF4A1670);

    public final String libelle;
    /** Couleur claire (texte, halo) et couleur sombre (cadre), format ARGB. */
    public final int couleur;
    public final int couleurSombre;

    Rarete(String libelle, int couleur, int couleurSombre) {
        this.libelle = libelle;
        this.couleur = couleur;
        this.couleurSombre = couleurSombre;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Accepte "epique", "ÉPIQUE", "Epique"… ; null si inconnu. */
    public static Rarete depuis(String s) {
        if (s == null) return null;
        String n = java.text.Normalizer.normalize(s.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toUpperCase(java.util.Locale.ROOT);
        for (Rarete r : values()) if (r.name().equals(n)) return r;
        return null;
    }
}
