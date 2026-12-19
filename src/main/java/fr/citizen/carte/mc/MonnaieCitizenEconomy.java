package fr.citizen.carte.mc;

import fr.citizen.carte.core.Monnaie;
import fr.citizen.carte.core.Resultat;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Seigniorages sur les comptes personnels de Citizen Economy (lecture par réflexion : le mod fonctionne aussi
 * sans Citizen Economy). Chaque mouvement est une transaction Citizen Economy identifiée par son UUID :
 * Citizen Economy garantit qu'un même identifiant ne déplace l'argent qu'une seule fois.
 * <ul>
 *   <li>librairie → joueur : dépôt sur le compte personnel ;</li>
 *   <li>joueur → librairie : retrait du compte personnel ;</li>
 *   <li>joueur → joueur : virement entre comptes personnels.</li>
 * </ul>
 */
public final class MonnaieCitizenEconomy implements Monnaie {

    private final Method current, db, economy, write, apply, personal, cash, personalBalance;
    private final Class<?> sqlFunction, actorClass;
    private final Constructor<?> txRequest, actor;
    private final Object deposit, withdrawal, transfer;
    private final java.lang.reflect.Field bankField;

    @SuppressWarnings({"unchecked", "rawtypes"})
    public MonnaieCitizenEconomy() throws ReflectiveOperationException {
        Class<?> rt = Class.forName("fr.citizen.economy.platform.EconomyRuntime");
        current = rt.getMethod("current");
        db = rt.getMethod("db");
        economy = rt.getMethod("economy");
        Class<?> dbc = Class.forName("fr.citizen.economy.persistence.Database");
        sqlFunction = Class.forName("fr.citizen.economy.persistence.Database$SqlFunction");
        write = dbc.getMethod("write", sqlFunction);
        Class<?> req = Class.forName("fr.citizen.economy.domain.TxRequest");
        Class<?> acc = Class.forName("fr.citizen.economy.domain.AccountRef");
        Class<?> type = Class.forName("fr.citizen.economy.domain.TxType");
        Class<?> tm = Class.forName("fr.citizen.economy.service.TransactionManager");
        apply = tm.getMethod("apply", Connection.class, req);
        personal = acc.getMethod("personal", UUID.class);
        cash = acc.getMethod("cash");
        txRequest = req.getConstructor(UUID.class, type, long.class, acc, acc, String.class, UUID.class);
        deposit = Enum.valueOf((Class) type, "DEPOSIT");
        withdrawal = Enum.valueOf((Class) type, "WITHDRAWAL");
        transfer = Enum.valueOf((Class) type, "TRANSFER");
        Class<?> eco = Class.forName("fr.citizen.economy.service.Economy");
        bankField = eco.getField("bank");
        Class<?> bank = Class.forName("fr.citizen.economy.service.BankManager");
        actorClass = Class.forName("fr.citizen.economy.domain.Actor");
        actor = actorClass.getConstructor(UUID.class, String.class, boolean.class);
        personalBalance = bank.getMethod("personalBalance", actorClass);
    }

    private Object runtime() throws ReflectiveOperationException {
        return current.invoke(null);
    }

    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<Resultat<Void>> appliquer(Mouvement m) {
        try {
            Object rt = runtime();
            if (rt == null) return CompletableFuture.completedFuture(Resultat.indisponible("Citizen Economy n'est pas démarré"));
            Object source = m.de() == null ? cash.invoke(null) : personal.invoke(null, m.de());
            Object cible = m.vers() == null ? cash.invoke(null) : personal.invoke(null, m.vers());
            Object t = m.de() == null ? deposit : m.vers() == null ? withdrawal : transfer;
            UUID initiateur = m.de() != null ? m.de() : m.vers();
            String motif = m.motif() == null ? "Citizen Carte" : (m.motif().length() > 200 ? m.motif().substring(0, 200) : m.motif());
            Object requete = txRequest.newInstance(m.tx(), t, m.montant(), source, cible, motif, initiateur);
            Object fonction = Proxy.newProxyInstance(sqlFunction.getClassLoader(), new Class<?>[]{sqlFunction}, (proxy, methode, args) -> {
                switch (methode.getName()) {
                    case "apply" -> {
                        Connection c = (Connection) args[0];
                        long now = System.currentTimeMillis();
                        assurerJoueur(c, m.de(), m.deNom(), now);
                        assurerJoueur(c, m.vers(), m.versNom(), now);
                        try {
                            return apply.invoke(null, c, requete);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                    }
                    case "hashCode" -> { return System.identityHashCode(proxy); }
                    case "equals" -> { return proxy == args[0]; }
                    case "toString" -> { return "CitizenCarteTx"; }
                    default -> throw new UnsupportedOperationException(methode.getName());
                }
            });
            Object base = db.invoke(rt);
            CompletableFuture<Object> f = (CompletableFuture<Object>) write.invoke(base, fonction);
            return f.handle((ok, ex) -> {
                if (ex == null) return Resultat.<Void>ok(null);
                Throwable cause = ex;
                while ((cause instanceof CompletionException || cause instanceof InvocationTargetException) && cause.getCause() != null)
                    cause = cause.getCause();
                if (cause.getClass().getName().equals("fr.citizen.economy.service.EconomyException")) {
                    String msg = cause.getMessage();
                    if (msg != null && msg.contains("insuffisant")) msg = "Fonds insuffisants sur le compte de " + nomDebiteur(m) + ".";
                    return Resultat.<Void>echec(msg == null ? "Opération refusée par la banque." : msg);
                }
                return Resultat.<Void>indisponible(cause.toString());
            });
        } catch (InvocationTargetException e) {
            return CompletableFuture.completedFuture(Resultat.indisponible(String.valueOf(e.getCause())));
        } catch (Exception e) {
            return CompletableFuture.completedFuture(Resultat.indisponible(e.toString()));
        }
    }

    private static String nomDebiteur(Mouvement m) {
        return m.deNom() == null || m.deNom().isEmpty() ? "ce joueur" : m.deNom();
    }

    /** Citizen Economy n'accepte que des joueurs connus de sa table players. */
    private static void assurerJoueur(Connection c, UUID id, String nom, long now) {
        if (id == null) return;
        try (PreparedStatement ps = c.prepareStatement("INSERT OR IGNORE INTO players(uuid, name, first_seen, last_seen) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, id.toString());
            ps.setString(2, nom == null || nom.isEmpty() ? id.toString().substring(0, 8) : nom);
            ps.setLong(3, now);
            ps.setLong(4, now);
            ps.executeUpdate();
        } catch (Exception ignored) {
            // la table peut avoir d'autres colonnes obligatoires : le joueur est alors déjà enregistré à sa connexion
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<Long> solde(UUID joueur, String nom) {
        try {
            Object rt = runtime();
            if (rt == null) return CompletableFuture.completedFuture(-1L);
            Object bank = bankField.get(economy.invoke(rt));
            Object a = actor.newInstance(joueur, nom, false);
            CompletableFuture<Long> f = (CompletableFuture<Long>) personalBalance.invoke(bank, a);
            return f.handle((v, ex) -> ex != null || v == null ? -1L : v);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(-1L);
        }
    }

    @Override
    public String nom() {
        return "Citizen Economy (comptes personnels)";
    }
}
