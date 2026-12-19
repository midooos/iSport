# iSport

Application web pour organiser et rejoindre des événements sportifs : on crée un événement (sport, date, lieu, nombre de places), les autres joueurs le trouvent et s'y inscrivent.

## Technologies

- Back-end : Spring Boot (Java 17), Spring Security, JPA
- Base de données : PostgreSQL
- Front-end : React (Vite)
- Mobile : Flutter (Android et iOS), voir `mobile/README.md`
- Intégration continue : GitHub Actions

## Structure du dépôt

```
backend/    API Spring Boot
frontend/   application React
mobile/     application Flutter
docs/       documentation (contrat d'API)
.github/    CI et modèle de pull request
```

## Lancement en local avec PostgreSQL

Depuis la racine du dépôt, démarrer la base :

```powershell
docker compose up -d
```

Dans un terminal, lancer le back sans profil `dev` :

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Dans un autre terminal, lancer le front :

```powershell
cd frontend
npm install
npm run dev
```

PostgreSQL écoute sur le port `5433`, le back sur `8080` et le front sur `5173`.

## Équipe

- Rayen Bejaoui
- Mohamed Dridi
- Yassine Kchok
- Elhoussine Ouadhour
- Tarek Aziz Ben Amara
