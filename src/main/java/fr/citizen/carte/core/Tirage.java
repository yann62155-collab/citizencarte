package fr.citizen.carte.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** Tirage des cartes d'un booster, exclusivement côté serveur. */
public final class Tirage {
    public static final int CARTES_PAR_BOOSTER = 5;

    private Tirage() { }

    /** Tire une rareté selon les poids ; les raretés sans carte tirable sont ignorées (poids redistribué). */
    public static Rarete tirerRarete(Reglages r, Catalogue c, RandomGenerator rnd) {
        Map<Rarete, Double> poids = new EnumMap<>(r.poidsRaretes());
        poids.entrySet().removeIf(e -> c.tirables(e.getKey()).isEmpty() || e.getValue() <= 0);
        double total = poids.values().stream().mapToDouble(Double::doubleValue).sum();
        if (total <= 0) return null;
        double x = rnd.nextDouble() * total;
        Rarete dernier = null;
        for (Map.Entry<Rarete, Double> e : poids.entrySet()) {
            dernier = e.getKey();
            x -= e.getValue();
            if (x < 0) return e.getKey();
        }
        return dernier;
    }

    public static CarteDef tirerCarte(Rarete rarete, Catalogue c, RandomGenerator rnd) {
        List<CarteDef> l = c.tirables(rarete);
        long total = 0;
        for (CarteDef d : l) total += d.poids;
        if (total <= 0) return null;
        long x = rnd.nextLong(total);
        for (CarteDef d : l) {
            x -= d.poids;
            if (x < 0) return d;
        }
        return l.get(l.size() - 1);
    }

    /** Les 5 cartes d'un booster ; liste vide si aucune carte n'est tirable. */
    public static List<CarteDef> booster(Reglages r, Catalogue c, RandomGenerator rnd) {
        List<CarteDef> out = new ArrayList<>(CARTES_PAR_BOOSTER);
        for (int i = 0; i < CARTES_PAR_BOOSTER; i++) {
            Rarete rar = tirerRarete(r, c, rnd);
            if (rar == null) return List.of();
            CarteDef d = tirerCarte(rar, c, rnd);
            if (d == null) return List.of();
            out.add(d);
        }
        return out;
    }
}
