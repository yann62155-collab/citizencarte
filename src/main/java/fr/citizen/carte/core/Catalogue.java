package fr.citizen.carte.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Toutes les définitions de cartes, triées pour le livre (personnage puis rareté). */
public final class Catalogue {
    private final Map<String, CarteDef> parId = new LinkedHashMap<>();

    public static final Comparator<CarteDef> ORDRE = Comparator
            .comparingInt((CarteDef c) -> c.ordre)
            .thenComparing(c -> c.personnage)
            .thenComparing(c -> c.rarete.ordinal())
            .thenComparing(c -> c.id);

    public Catalogue(List<CarteDef> cartes) {
        List<CarteDef> tri = new ArrayList<>(cartes);
        tri.sort(ORDRE);
        for (CarteDef c : tri) parId.putIfAbsent(c.id, c);
    }

    public CarteDef get(String id) { return id == null ? null : parId.get(id); }

    public List<CarteDef> toutes() { return Collections.unmodifiableList(new ArrayList<>(parId.values())); }

    public List<CarteDef> actives() {
        List<CarteDef> l = new ArrayList<>();
        for (CarteDef c : parId.values()) if (c.active) l.add(c);
        return l;
    }

    public List<CarteDef> tirables(Rarete r) {
        List<CarteDef> l = new ArrayList<>();
        for (CarteDef c : parId.values()) if (c.active && c.rarete == r && c.poids > 0) l.add(c);
        return l;
    }

    public int taille() { return parId.size(); }
}
