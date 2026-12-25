package fr.citizen.carte.core;

/**
 * Définition d'une carte (un personnage dans une rareté donnée).
 * Chargée depuis config/citizencarte/cartes.json, modifiable par les administrateurs.
 */
public final class CarteDef {
    /** Identifiant unique et définitif, ex. "guts_freaks_epique". */
    public String id = "";
    /** Regroupe les versions d'un même personnage (une ligne du livre), ex. "guts_freaks". */
    public String personnage = "";
    public String nom = "";
    public String titre = "";
    public String faction = "";
    public Rarete rarete = Rarete.CLASSIQUE;
    public String description = "";
    public String lore = "";
    /** Nom du fichier PNG dans config/citizencarte/illustrations/. */
    public String image = "";
    /** Poids de tirage à l'intérieur de sa rareté (0 = jamais dans les boosters). */
    public int poids = 1;
    /** Prix de rachat par la librairie ; -1 = prix par défaut de la rareté. */
    public long prixRachat = -1;
    /** Prix de revente par la librairie ; -1 = prix par défaut de la rareté. */
    public long prixRevente = -1;
    /** Une carte désactivée ne sort plus des boosters mais les exemplaires existants restent valides. */
    public boolean active = true;
    /** Ordre d'affichage du personnage dans le livre. */
    public int ordre = 100;
    /** Version publiée dans le catalogue en ligne : une version plus élevée remplace la carte sur les serveurs. */
    public int version = 0;

    public CarteDef copie() {
        CarteDef c = new CarteDef();
        c.id = id; c.personnage = personnage; c.nom = nom; c.titre = titre; c.faction = faction;
        c.rarete = rarete; c.description = description; c.lore = lore; c.image = image; c.poids = poids;
        c.prixRachat = prixRachat; c.prixRevente = prixRevente; c.active = active; c.ordre = ordre; c.version = version;
        return c;
    }

    /** Nettoie et vérifie la définition ; renvoie un message d'erreur ou null. */
    public String valider() {
        if (id == null || !id.matches("[a-z0-9_]{2,64}")) return "Identifiant invalide (a-z, 0-9, _ ; 2 à 64 caractères).";
        if (personnage == null || !personnage.matches("[a-z0-9_]{2,64}")) return "Identifiant de personnage invalide.";
        if (nom == null || nom.isBlank() || nom.length() > 48) return "Nom obligatoire (48 caractères max).";
        if (rarete == null) return "Rareté inconnue.";
        titre = borne(titre, 64);
        faction = borne(faction, 64);
        description = borne(description, 600);
        lore = borne(lore, 3000);
        image = image == null ? "" : image.trim();
        if (!image.isEmpty() && !image.matches("[A-Za-z0-9_\\-]{1,80}\\.png")) return "Nom d'illustration invalide (fichier .png sans dossier).";
        if (poids < 0 || poids > 1_000_000) return "Poids de tirage invalide.";
        if (prixRachat < -1 || prixRachat > 1_000_000_000L) return "Prix de rachat invalide.";
        if (prixRevente < -1 || prixRevente > 1_000_000_000L) return "Prix de revente invalide.";
        return null;
    }

    private static String borne(String s, int max) {
        if (s == null) return "";
        s = s.replace("\r", "");
        return s.length() > max ? s.substring(0, max) : s;
    }
}
