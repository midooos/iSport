# Recette Sprint 2

Recette exécutée le ........ sur émulateur Android (ou téléphone) et sur le navigateur, avec le backend en profil dev (base H2 en mémoire).

Les colonnes « Résultat obtenu » et « Statut » se remplissent pendant l'exécution. Les blocages sont notés dans Jira.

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
| Retour système (bouton Retour d'Android) depuis la liste | L'application ne revient pas à l'écran de connexion tant que la session est ouverte. | | |
| Déconnexion | La session est supprimée et l'écran de connexion s'affiche. | | |
| Réouverture de l'application après déconnexion | L'écran de connexion s'affiche, sans session conservée. | | |
| Réouverture de l'application sans déconnexion | La session est conservée et la liste s'affiche (stockage sécurisé du jeton sur le téléphone). | | |

À refaire après la correction de la PR #45 : inscription, connexion, retour système, déconnexion et réouverture.

## KAN-110 : recherche, participation et chat (mobile)

| Cas testé | Résultat attendu | Résultat obtenu | Statut |
|---|---|---|---|
| Filtre par sport | Seuls les événements du sport choisi sont affichés. | | |
| Filtre par date | Seuls les événements de ce jour sont affichés. | | |
| Filtre par lieu | Seuls les événements du lieu choisi sont affichés, sans tenir compte des majuscules. | | |
| Rejoindre un événement | Le nombre de places diminue et l'action devient « Quitter ». | | |
| Quitter un événement | Le nombre de places augmente et l'action redevient « Rejoindre ». | | |
| Ouverture du détail | Le détail affiche le lieu, les participants et l'état de participation. | | |
| Chat d'un participant inscrit : lecture et envoi | Les messages sont lisibles et l'envoi crée un message avec le nom de l'auteur. | | |
| Chat de l'organisateur sans être inscrit : lecture et envoi | L'organisateur lit et écrit. | | |
| Chat d'un tiers non inscrit et non organisateur : lecture | Accès refusé (HTTP 403) avec un message d'erreur clair. | | |
| Chat d'un tiers non inscrit et non organisateur : envoi | Envoi refusé (HTTP 403). | | |
| Chat après avoir quitté l'événement : lecture et envoi | Lecture et envoi refusés (HTTP 403). | | |
| Chat d'un événement annulé | L'événement n'existe plus (HTTP 404) pour tout le monde, organisateur compris. | | |
| Message vide | L'envoi est refusé avec un message de validation. | | |
| Message de plus de 500 caractères | L'envoi est refusé avec un message de validation. | | |

## KAN-113 : profil, historique et statistiques (mobile)

| Cas testé | Résultat attendu | Résultat obtenu | Statut |
|---|---|---|---|
| Historique d'un compte de test (par exemple 3 événements passés rejoints) | Les 3 événements passés auxquels le compte a participé sont listés. | | |
| Historique vide | Un message indique qu'il n'y a encore aucun événement. | | |
| Statistiques du même compte | Les chiffres (événements créés et rejoints) correspondent à ceux de l'historique. | | |
| Comparaison avec un second compte de test | Chaque compte voit uniquement ses propres événements et ses propres chiffres. | | |
| Profil (à compléter avec Yassine après KAN-111) | Le login et l'email du compte s'affichent et peuvent être modifiés. | | |
| Événements à venir (à compléter après accord sur la PR #20) | Les événements à venir du compte s'affichent en plus des passés. | | |
| Déconnexion | La session est supprimée et l'écran de connexion s'affiche. | | |

## Blocages et remarques

| Ticket | Blocage ou remarque |
|---|---|
| KAN-106 | |
| KAN-110 | |
| KAN-113 | |
