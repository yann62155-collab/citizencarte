# Catalogue en ligne

Les cartes de `cartes.json` sont ajoutées automatiquement sur le serveur, sans redémarrage
(vérification toutes les 5 minutes, ou tout de suite avec `/cartes admin catalogue`).

Pour ajouter une carte : ajouter sa définition dans `cartes.json` et son illustration PNG dans `illustrations/`
(même nom que le champ `image`). Une carte n'est ajoutée qu'une fois par serveur.
