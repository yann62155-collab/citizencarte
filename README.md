# Citizen Carte

Système de cartes à collectionner du serveur RP **Citizen** — Minecraft Java 1.21.1, NeoForge 21.1.215, Java 21.
Le mod s'installe **sur le serveur et chez tous les joueurs**.

## Contenu

| Élément | Description |
|---|---|
| **Livre de Collection Citizen** | Clic droit pour l'ouvrir. Page de présentation (progression, raretés, valeur), grilles de cartes (une ligne par personnage : Classique, Rare, Épique), cartes non obtenues en silhouette verrouillée avec « ??? » et leur rareté, fiche détaillée (illustration, nom, rareté, description, histoire, exemplaires possédés et leurs numéros). Mise à jour automatique à chaque gain, vente ou échange. |
| **Booster Citizen** | Fabriqué par la librairie, donné par un admin ou vendu à la librairie. Clic droit : le booster disparaît, le paquet se déchire, 5 cartes sortent et se retournent une à une. Classique : animation simple ; Rare : lueur bleue ; Épique : lueur violette, éclair, particules et sons magiques. Bouton « Récupérer mes cartes ». |
| **Deck** (touche **K** ou `/cartes`) | Toutes les cartes, filtres Classique / Rare / Épique / Doublons / Uniques, total, valeur, cartes engagées dans une opération, vente d'exemplaires à l'unité. |
| **Échanges** | Carte contre carte, plusieurs contre plusieurs, cartes contre Seigniorages, ou cartes + Seigniorages. Proposition → notification → accepter / refuser. Chaque joueur confirme. |
| **Librairie** | Marché officiel : stock partagé entre tous les joueurs, rachat et revente, boosters (si un prix est fixé), historique. Ne vend jamais une carte absente du stock, sauf si le stock illimité est activé. |
| **Présentoir de la Librairie** | Bloc à placer dans la librairie du serveur : clic droit pour ouvrir la librairie (obligatoire si « librairie accessible partout » est désactivé). |
| **Administration** | Interface `/cartes admin` : cartes (création, textes, illustrations, raretés, poids, prix), probabilités, prix, stock, statistiques d'ouverture, transactions, dons et retraits. |

## Fabrication (réservée à la librairie)

| Objet | Recette (sans forme) |
|---|---|
| Booster Citizen | 3 diamants + 3 poudres de blaze + 1 cuir |
| Livre de Collection Citizen | 5 cuirs + 2 ficelles |

Avec **Citizen Métiers** (1.13.0 ou plus), seuls les membres d'une entreprise Librairie peuvent récupérer le résultat de ces recettes
(règle « Cartes à collectionner » : `citizencarte:*`). Le livre reste aussi donné à la première connexion et récupérable par `/cartes livre`.

## Cartes de base

22 cartes : Gaillius Yamato (Roi de Citizen), Rhéos Yamato (Ancien Roi · Dragonnier), Saphira (Dragonne de Gaillius Yamato, Roi de Citizen),
Harald Stormgard (Alpha des Dragonniers · Main du Roi), Gaillius Yamato & Harald Stormgard (Le Roi et la Main du Roi, Épique),
Gundam DeVauréal (Bâtisseur du Roi, Épique), Lilith Blossom (Constructrice du Royaume de Citizen, Épique),
Le Chevalier Rose (Un Chevalier pas comme les autres, Épique),
Guts Freaks (Chef des Chasseurs de Dragon), Alistair Veyr (Solitaire des Chasseurs de Dragon).
Les cartes de base ajoutées par une mise à jour du mod apparaissent automatiquement sur un serveur déjà installé
(une carte supprimée par un administrateur n'est pas recréée). Les illustrations peuvent être en 3:4 ou en 2:3 :
elles sont affichées sans déformation.
Les Chasseurs de Dragon sont présentés comme des chasseurs dangereux, motivés par la gloire, les trophées et les richesses.

## Catalogue en ligne (nouvelles cartes sans redémarrage)

Le serveur consulte toutes les 5 minutes le fichier `catalogue/cartes.json` de ce dépôt. Chaque nouvelle carte qui y est
publiée (avec son illustration dans `catalogue/illustrations/`) est ajoutée **à chaud** : illustration téléchargée,
carte ajoutée au livre et aux boosters, joueurs prévenus dans le chat. Aucun redémarrage, aucune mise à jour du mod.

- `/cartes admin catalogue` : vérifier tout de suite.
- Réglages (`reglages.json` ou interface admin) : `catalogueEnLigne`, `catalogueEnLigneUrl`, `catalogueEnLigneMinutes`.
- Une carte du catalogue n'est ajoutée qu'une fois : si un administrateur la supprime ensuite, elle ne revient pas.
- Pour **remplacer** une carte existante (textes, illustration), on la publie avec un champ `version` plus élevé et une illustration
  sous un nouveau nom de fichier : elle est mise à jour à chaud, en gardant les réglages de l'admin (active, poids, prix).

## Probabilités

| Rareté | Taux |
|---|---:|
| Épique | 5 % |
| Rare | 15 % |
| Classique | 70 % |
| Taux restant | 10 % — attribué par l'administrateur (par défaut : Classique) |

Les tirages sont faits **uniquement par le serveur** (générateur sécurisé). Le taux restant peut être attribué à une rareté
ou à « aucune » (les taux sont alors normalisés). Chaque carte a aussi un poids de tirage à l'intérieur de sa rareté.

## Commandes

Joueurs :

- `/cartes` ou `/cartes deck` — ouvrir le deck
- `/cartes collection` — ouvrir le livre
- `/cartes librairie` — ouvrir la librairie (si l'accès libre est activé)
- `/cartes echanges` — ouvrir les échanges
- `/cartes livre` — récupérer un livre de collection perdu

Administrateurs (opérateurs, ou pseudos listés dans `administrateurs` de `reglages.json`) :

- `/cartes admin` — interface d'administration
- `/cartes admin donner <joueur> <carte> [quantité]`
- `/cartes admin retirer <joueur> <carte> [quantité]`
- `/cartes admin booster <joueur> [quantité]`
- `/cartes admin livre <joueur>`
- `/cartes admin stock <carte> <+/- quantité>`
- `/cartes admin illimite <true|false>`
- `/cartes admin taux <épique> <rare> <classique> <reste> <classique|rare|epique|aucune>`
- `/cartes admin prix rarete <rareté> <rachat> <revente>`
- `/cartes admin prix carte <carte> <rachat> <revente>` (-1 = prix de la rareté)
- `/cartes admin prix booster <prix>` (0 = boosters non vendus)
- `/cartes admin bourse <joueur> <+/- montant>` (bourse interne uniquement)
- `/cartes admin illustration <fichier.png> <lien>` — télécharge et redimensionne une illustration
- `/cartes admin recharger` — relit `cartes.json`, `reglages.json` et les illustrations
- `/cartes admin stats`, `/cartes admin voir <joueur>`, `/cartes admin transactions [joueur]`

## Monnaie (Seigniorages)

`modeMonnaie` dans `reglages.json` :

- `AUTO` (défaut) : comptes personnels de **Citizen Economy** s'il est installé, sinon bourse interne ;
- `CITIZEN_ECONOMY` : toujours Citizen Economy ;
- `INTERNE` : bourse interne au mod (alimentée par `/cartes admin bourse`).

Avec Citizen Economy, chaque mouvement est une transaction identifiée : rejouer la même opération ne paie jamais deux fois.

## Fichiers

- `config/citizencarte/cartes.json` — définitions des cartes
- `config/citizencarte/reglages.json` — probabilités, prix, librairie, monnaie, échanges, administrateurs
- `config/citizencarte/illustrations/` — illustrations PNG (format carte 3:4, idéalement 384×512)
- `<monde>/citizencarte/joueurs/<uuid>.json` — collection de chaque joueur (par UUID)
- `<monde>/citizencarte/global.json` — stock de la librairie, statistiques, opérations en cours
- `<monde>/citizencarte/transactions.jsonl` — journal de toutes les transactions

Les données sont dans le dossier du monde : elles survivent aux déconnexions, redémarrages et mises à jour du mod.
Chaque écriture est atomique, avec une copie de secours `.bak`.

### Ajouter une carte

1. Déposer l'illustration PNG dans `config/citizencarte/illustrations/` (ou `/cartes admin illustration`).
2. `/cartes admin` → onglet Cartes → « Nouvelle » → remplir identifiant, personnage, nom, rareté, textes, illustration → Enregistrer.

Les joueurs reçoivent automatiquement l'illustration (une seule fois, gardée en cache). Aucune mise à jour du mod n'est nécessaire,
le système accepte des centaines de cartes.

## Sécurité

- Toutes les opérations sont validées par le serveur ; le client n'envoie que des demandes.
- Chaque exemplaire a un numéro de série unique ; un exemplaire engagé (échange, vente, achat) est réservé et ne peut servir ailleurs.
- Un booster ne peut pas être ouvert tant que le précédent n'a pas été récupéré ; ses cartes sont sauvegardées dès le tirage
  (une déconnexion pendant l'animation ne fait rien perdre).
- Les opérations d'argent sont journalisées avant exécution et reprises automatiquement après un arrêt brutal ;
  en cas d'échec d'un paiement au milieu d'un échange, les paiements déjà faits sont remboursés.
- Le prix affiché est revérifié au moment de l'achat ou de la vente.
- Au chargement, un exemplaire présent à deux endroits est corrigé (le dernier déplacement l'emporte).
- Limitation du nombre d'actions par seconde et par joueur.

## Compilation

```
./gradlew build
```

Le JAR est produit dans `build/libs/`. GitHub Actions compile et publie une Release à chaque envoi sur `main`.

Tests du cœur logique (sans Minecraft) : `sh tests/lancer.sh /chemin/vers/gson.jar`.
