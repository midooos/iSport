# Recette Sprint 1

Recette exécutée le 29 novembre 2026 avec PostgreSQL via Docker Compose, le back sans profil `dev` et le front Vite.

| Cas testé | Résultat attendu | Résultat obtenu | Statut |
|---|---|---|---|
| Inscription | Le compte est créé et un message de confirmation s'affiche. | Inscription réussie depuis le formulaire, puis redirection vers la connexion avec le message de confirmation. | OK |
| Déconnexion | La session locale est supprimée et la page de connexion s'affiche. | Retour à la page de connexion après le clic sur « Se déconnecter ». | OK |
| Connexion | Le compte est authentifié et le tableau de bord s'affiche. | Connexion réussie avec le même compte après déconnexion. | OK |
| Profil | Les informations du compte s'affichent et le profil est vérifié par le back. | Le nom et l'email du compte de recette s'affichent. | OK |
| Création d'un événement avec 2 places | L'événement est créé et affiche 2 places disponibles. | Création réussie; la carte affiche 2 places restantes. | OK |
| Recherche par sport | Le filtre ne conserve que les événements du sport choisi. | Le filtre Football affiche l'événement de recette créé pour Football. | OK |
| Rejoindre | Le nombre de places diminue et l'action devient « Quitter ». | Le compteur passe de 2 à 1 et le bouton devient « Quitter ». | OK |
| Quitter | Le nombre de places augmente et l'action redevient « Rejoindre ». | Le compteur revient à 2 et le bouton « Rejoindre » réapparaît. | OK |
| Rejoindre jusqu'à complet | Deux participants remplissent l'événement de capacité 2. | Le compte principal puis un second compte rejoignent; le compteur atteint 2/2. | OK |
| Tentative du troisième utilisateur | Le back refuse l'inscription avec HTTP 409, sans dépasser la capacité. | La requête du troisième compte retourne HTTP 409; le nombre de participants reste à 2. Cette tentative a été faite par l'API, car le front désactive le bouton quand l'événement est complet. | OK |
| Badge Complet | L'événement plein porte le badge « Complet ». | Après rechargement, la carte affiche « Complet » et le bouton « Quitter » pour le participant connecté. | OK |
| Quitter pour rouvrir l'événement | Une place est de nouveau disponible. | Après le départ du compte principal, la carte affiche 1 place restante et « Rejoindre ». | OK |
| Redémarrage du back et reconnexion | Le compte et l'événement restent disponibles après redémarrage. | Le back a été arrêté puis relancé sans profil `dev`; le même compte se reconnecte et retrouve l'événement avec une place restante. | OK |
| Tables PostgreSQL | Les tables utilisateurs, événements et participations existent et contiennent les données de recette. | `\dt` liste `users`, `events` et `event_participants`; les requêtes SQL retrouvent les comptes et l'événement de recette. | OK |
| Hachage du mot de passe | Le mot de passe n'est pas stocké en clair et utilise BCrypt. | Le préfixe du champ `password_hash` des comptes de recette correspond au format BCrypt. | OK |
| Token invalide | L'utilisateur est déconnecté et renvoyé vers la connexion avec un message. | Un token invalide provoque une réponse 401; la page de connexion affiche « Ta session a expiré. Reconnecte-toi. ». | OK |
| Backend indisponible | Un message clair indique que le serveur ne répond pas. | Pendant l'arrêt temporaire du back, le front affiche une erreur HTTP 502 et indique de vérifier le démarrage du backend. | OK |
| Liste vide pour un sport | Un message informe qu'aucun événement n'est disponible pour ce sport. | Le filtre « Autre » affiche « Aucun événement à venir pour ce sport. ». | OK |
| Erreur HTTP 400 | Le formulaire affiche le message de validation du back. | Un titre de 121 caractères retourne HTTP 400 et le formulaire affiche « Le titre ne doit pas dépasser 120 caractères ». | OK |
| Erreur HTTP 404 dans le dashboard | Le message de l'API s'affiche sans modifier la carte. | Une réponse HTTP 404 simulée avec le message « Événement introuvable » est affichée; la carte reste inchangée. | OK |
