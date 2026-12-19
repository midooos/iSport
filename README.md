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

Définir `JWT_SECRET` dans le terminal du serveur (au moins 32 octets aléatoires).
Le fichier `.env.example` recense les variables. Spring Boot lit l'environnement du processus.
Exemple PowerShell pour une session de développement

```powershell
$bytes = New-Object byte[] 48
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
```

Depuis la racine du dépôt, démarrer la base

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

## Assistant IA — KAN-117

Une fois connecté, ouvrir **Mon profil → Assistant IA**. Les statistiques sont calculées en base.
Les recommandations fonctionnent localement sans clé. Pour activer Grok, définir `XAI_API_KEY`
dans l'environnement du serveur uniquement. `XAI_MODEL` vaut `grok-4.7` par défaut
([modèle documenté](https://docs.grok.com/developers/models/grok-4.7)).
Ne jamais utiliser le préfixe `VITE_` pour une clé. Ne pas versionner le fichier `.env`.

L'appel à xAI transmet les fréquences des sports passés et jusqu'à 30 candidats
(identifiant de rencontre, sport, date et heure). Une erreur ou une réponse inexploitable
déclenche le classement local. Les tests utilisent un serveur HTTP simulé.

## Équipe

- Rayen Bejaoui
- Mohamed Dridi
- Yassine Kchok
- Elhoussine Ouadhour
- Tarek Aziz Ben Amara
