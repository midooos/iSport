# Recette Sprint 2

Recette exécutée le ........ avec PostgreSQL via Docker Compose, le back sans profil `dev`, le front Vite et l'application mobile sur émulateur Android.

Les colonnes « Résultat obtenu » et « Statut » sont à remplir pendant l'exécution.

## KAN-87 : parcours rejoindre depuis les résultats (web)

| Cas testé | Résultat attendu | Résultat obtenu | Statut |
|---|---|---|---|
| Recherche par sport puis rejoindre | La liste ne garde que le sport choisi et le bouton « Rejoindre » est disponible sur chaque carte. | | |
| Rejoindre depuis un résultat filtré | Le compteur de places diminue et le bouton devient « Quitter », sans perdre le filtre. | | |
| Rechargement de la page après inscription | L'événement reste affiché avec « Quitter » et le filtre appliqué reste cohérent. | | |
| Quitter depuis le même résultat | Le compteur remonte et le bouton redevient « Rejoindre ». | | |
| Rejoindre un événement complet | Le bouton est désactivé et le badge « Complet » s'affiche. | | |

## KAN-106 : authentification et liste des événements (émulateur Android)

| Cas testé | Résultat attendu | Résultat obtenu | Statut |
|---|---|---|---|
| Inscription | Le compte est créé et l'application revient à la connexion. | | |
| Connexion avec de bons identifiants | Le compte est authentifié et la liste des événements s'affiche. | | |
| Connexion avec un mauvais mot de passe | Un message d'erreur s'affiche et l'utilisateur reste sur la connexion. | | |
| Liste des événements | Les événements à venir sont affichés avec sport, date, lieu et places restantes. | | |
| Liste vide | Un message indique qu'aucun événement n'est disponible. | | |
| Backend arrêté | Un message clair indique que le serveur ne répond pas. | | |
| Fermeture puis réouverture de l'application | La session est conservée ou la connexion est redemandée, selon le choix de l'équipe. | | |

## KAN-110 : recherche, participation et chat (mobile)

| Cas testé | Résultat attendu | Résultat obtenu | Statut |
|---|---|---|---|
| Recherche par sport | Seuls les événements du sport choisi sont affichés. | | |
| Rejoindre un événement | Le nombre de places diminue et l'action devient « Quitter ». | | |
| Quitter un événement | Le nombre de places augmente et l'action redevient « Rejoindre ». | | |
| Ouverture du détail | Le détail affiche le lieu, les participants et l'état de participation. | | |
| Envoi d'un message | Le message apparaît à la fin de la conversation avec le nom de l'auteur. | | |
| Message vide | L'envoi est refusé avec un message de validation. | | |
| Message de plus de 500 caractères | L'envoi est refusé avec un message de validation. | | |
| Lecture sans être inscrit | Les messages sont lisibles et l'envoi est possible, comme prévu par le contrat d'API. | | |

## KAN-113 : profil, historique et statistiques (mobile)

| Cas testé | Résultat attendu | Résultat obtenu | Statut |
|---|---|---|---|
| Affichage du profil | Le login et l'email du compte connecté s'affichent. | | |
| Historique des événements | Les événements du compte sont listés, ceux à venir et ceux passés. | | |
| Historique vide | Un message indique qu'il n'y a encore aucun événement. | | |
| Statistiques | Les chiffres affichés correspondent aux événements de l'historique. | | |
| Déconnexion | La session est supprimée et l'écran de connexion s'affiche. | | |
