# Script de démonstration Sprint 1

## Préparation

1. Démarrer PostgreSQL depuis la racine : `docker compose up -d`.
2. Dans un terminal, démarrer le back depuis `backend` avec `.\mvnw.cmd spring-boot:run`, sans profil `dev`.
3. Dans un autre terminal, démarrer le front depuis `frontend` avec `npm run dev`.
4. Ouvrir l'adresse locale affichée par Vite.

## Déroulé

1. Sur l'écran d'inscription, créer le compte principal de la démonstration. Utiliser ensuite ce compte pour les étapes suivantes.
2. Se connecter et montrer le tableau de bord des événements.
3. Ouvrir « Créer un événement », renseigner un titre, choisir un sport, une date future, une heure, un lieu et un maximum de 2 participants, puis créer l'événement.
4. Sur le tableau de bord, filtrer par le sport choisi. Montrer la carte avec ses 2 places disponibles.
5. Avec le compte principal, cliquer sur « Rejoindre ». Montrer qu'il reste une place et que le bouton devient « Quitter ».
6. Dans une fenêtre privée, créer un deuxième compte, se connecter, choisir le même sport et rejoindre l'événement. Montrer le badge « Complet ».
7. Avec un troisième compte, montrer l'événement complet. Pour vérifier le refus côté serveur, une requête `POST /api/events/{id}/join` avec son token retourne HTTP 409; le bouton du front est désactivé lorsque l'événement est complet.
8. Avec un participant, cliquer sur « Quitter ». Montrer que l'événement redevient disponible et qu'une place est affichée.
9. Ouvrir le profil pour montrer les informations du compte, puis se déconnecter.

## Secours

Si le back PostgreSQL ne démarre pas, lancer `cd backend; .\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev`, puis utiliser le compte de démonstration `demo@isport.com` / `motdepasse1`.
