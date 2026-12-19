package fr.citizen.carte.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Sauvegarde en fichiers JSON.
 * <ul>
 *   <li>config/citizencarte/ : cartes.json, reglages.json, illustrations/</li>
 *   <li>&lt;monde&gt;/citizencarte/ : joueurs/&lt;uuid&gt;.json, global.json, transactions.jsonl</li>
 * </ul>
 * Écriture atomique (fichier temporaire puis remplacement) avec copie .bak de la version précédente.
 * La sérialisation se fait sur le thread appelant (instantané cohérent), l'écriture disque sur un thread dédié,
 * dans l'ordre : joueurs d'abord, puis l'état global.
 */
public final class JsonStockage {
    public static final Gson GSON_JOLI = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final long TAILLE_MAX_JOURNAL = 20L * 1024 * 1024;

    private final Path config;
    private final Path donnees;
    private final ExecutorService io;
    private final Consumer<String> log;

    public JsonStockage(Path config, Path donnees, Consumer<String> log) {
        this.config = config;
        this.donnees = donnees;
        this.log = log;
        this.io = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "CitizenCarte-Sauvegarde");
            t.setDaemon(true);
            return t;
        });
        try {
            Files.createDirectories(config.resolve("illustrations"));
            Files.createDirectories(donnees.resolve("joueurs"));
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de créer les dossiers de Citizen Carte", e);
        }
    }

    public Path config() { return config; }
    public Path donnees() { return donnees; }
    public Path illustrations() { return config.resolve("illustrations"); }

    // ------------------------------------------------------------------ configuration

    public List<CarteDef> chargerCartes() {
        List<CarteDef> l = lire(config.resolve("cartes.json"), new TypeToken<List<CarteDef>>() { }.getType());
        return l;
    }

    public void sauverCartes(List<CarteDef> cartes) {
        String json = GSON_JOLI.toJson(cartes);
        io.execute(() -> ecrire(config.resolve("cartes.json"), json));
    }

    public Reglages chargerReglages() {
        return lire(config.resolve("reglages.json"), Reglages.class);
    }

    public void sauverReglages(Reglages r) {
        String json = GSON_JOLI.toJson(r);
        io.execute(() -> ecrire(config.resolve("reglages.json"), json));
    }

    // ------------------------------------------------------------------ données

    public EtatGlobal chargerGlobal() {
        return lire(donnees.resolve("global.json"), EtatGlobal.class);
    }

    public List<JoueurData> chargerJoueurs() {
        List<JoueurData> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(donnees.resolve("joueurs"), "*.json")) {
            for (Path p : ds) {
                JoueurData j = lire(p, JoueurData.class);
                if (j != null && j.uuid != null) out.add(j);
            }
        } catch (IOException e) {
            log.accept("Lecture des collections impossible : " + e);
        }
        return out;
    }

    /** Sérialise maintenant, écrit ensuite (joueurs puis état global). */
    public void sauver(List<JoueurData> joueurs, EtatGlobal global) {
        List<String[]> fichiers = new ArrayList<>();
        for (JoueurData j : joueurs) fichiers.add(new String[]{"joueurs/" + j.uuid + ".json", GSON.toJson(j)});
        if (global != null) fichiers.add(new String[]{"global.json", GSON.toJson(global)});
        io.execute(() -> {
            for (String[] f : fichiers) ecrire(donnees.resolve(f[0]), f[1]);
        });
    }

    public void journaliser(Transaction t) {
        String ligne = GSON.toJson(t) + "\n";
        io.execute(() -> {
            Path p = donnees.resolve("transactions.jsonl");
            try {
                if (Files.exists(p) && Files.size(p) > TAILLE_MAX_JOURNAL) {
                    String date = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
                    Files.move(p, donnees.resolve("transactions-" + date + ".jsonl"));
                }
                Files.writeString(p, ligne, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                log.accept("Écriture du journal des transactions impossible : " + e);
            }
        });
    }

    /** Dernières transactions du journal (lecture de la fin du fichier). */
    public List<Transaction> dernieresTransactions(int max) {
        List<Transaction> out = new ArrayList<>();
        Path p = donnees.resolve("transactions.jsonl");
        if (!Files.exists(p)) return out;
        try (RandomAccessFile f = new RandomAccessFile(p.toFile(), "r")) {
            long taille = f.length();
            long debut = Math.max(0, taille - 4L * 1024 * 1024);
            f.seek(debut);
            byte[] b = new byte[(int) (taille - debut)];
            f.readFully(b);
            String[] lignes = new String(b, StandardCharsets.UTF_8).split("\n");
            for (int i = debut > 0 ? 1 : 0; i < lignes.length; i++) {
                String l = lignes[i].trim();
                if (l.isEmpty()) continue;
                try {
                    Transaction t = GSON.fromJson(l, Transaction.class);
                    if (t != null) out.add(t);
                } catch (JsonParseException ignored) { }
            }
        } catch (IOException e) {
            log.accept("Lecture du journal des transactions impossible : " + e);
        }
        if (out.size() > max) return new ArrayList<>(out.subList(out.size() - max, out.size()));
        return out;
    }

    /** Attend la fin des écritures en cours (arrêt du serveur). */
    public void vider() {
        try {
            io.submit(() -> { }).get(30, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.accept("Attente de la sauvegarde interrompue : " + e);
        }
    }

    public void fermer() {
        vider();
        io.shutdown();
    }

    // ------------------------------------------------------------------ fichiers

    private <T> T lire(Path p, java.lang.reflect.Type type) {
        for (Path essai : new Path[]{p, p.resolveSibling(p.getFileName() + ".bak")}) {
            if (!Files.exists(essai)) continue;
            try {
                T v = GSON.fromJson(Files.readString(essai, StandardCharsets.UTF_8), type);
                if (v != null) {
                    if (essai != p) log.accept("Fichier " + p.getFileName() + " illisible : copie de secours utilisée.");
                    return v;
                }
            } catch (IOException | JsonParseException e) {
                log.accept("Fichier " + essai + " illisible : " + e.getMessage());
            }
        }
        return null;
    }

    private void ecrire(Path p, String contenu) {
        try {
            Files.createDirectories(p.getParent());
            Path tmp = p.resolveSibling(p.getFileName() + ".tmp");
            Files.writeString(tmp, contenu, StandardCharsets.UTF_8);
            if (Files.exists(p)) Files.copy(p, p.resolveSibling(p.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.accept("Sauvegarde de " + p + " impossible : " + e);
        }
    }
}
