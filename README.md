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

Une fois connecté, cliquer sur les **deux étoiles** en bas à droite. Essayer « Padel à Ariana après 18h »,
puis « Et à Tunis ? ». **Trouver une rencontre** retire les critères précédents.
Seul un clic sur **Rejoindre** déclenche une inscription. **Mon activité** affiche
les inscriptions et les rencontres organisées par date de début. Le lien
[`/assistant`](http://localhost:5173/assistant) conserve les graphiques de tout l'historique.

### Conversation sur le PC avec Ollama

Installer [Ollama](https://docs.ollama.com/windows) sur la machine du serveur.
Pour une installation portable, ouvrir un terminal PowerShell dans le dossier du binaire.
Si Ollama tourne déjà, appliquer les variables à son processus puis le relancer.

```powershell
$env:OLLAMA_HOST = '127.0.0.1:11434'
$env:OLLAMA_NO_CLOUD = '1'
.\ollama.exe serve
```

Depuis un autre terminal, dans le même dossier, exécuter `.\ollama.exe pull qwen3:0.6b`
une seule fois, puis démarrer Spring et React normalement. Le téléchargement initial
du [modèle](https://ollama.com/library/qwen3:0.6b) nécessite Internet. L'inférence est locale.
Tester « Comment débuter au tennis ? », puis « Et pour le service ? ». La mention **Ollama**
signale une réponse du modèle local. Une première génération peut prendre plus de temps.

Le serveur interroge uniquement la boucle locale pour Ollama. Les trois derniers messages
de la personne et les critères de la discussion fournissent le contexte. L'historique du chat
reste en mémoire dans l'onglet et disparaît au rechargement ou au changement de session.
Les conseils de base par sport et les consignes de service utilisent des réponses vérifiées.
Les rencontres et les statistiques proviennent toujours de la base. Les raccourcis, les recherches
et les statistiques restent disponibles en **mode direct** si Ollama est absent, occupé,
désactivé (`OLLAMA_ENABLED=false`) ou trop lent. Les tests automatisés ne téléchargent aucun modèle.

### Option Grok désactivée par défaut

L'application ne bascule jamais automatiquement vers un service payant. Une clé seule
n'active aucun appel. Pour un usage strictement gratuit, conserver `XAI_ENABLED=false`.
L'activation explicite côté Spring avec `XAI_ENABLED=true` et le secret `XAI_API_KEY`
remplace Ollama par Grok et peut engendrer des frais. Le modèle `XAI_MODEL` par défaut est
[`grok-4.7`](https://docs.grok.com/developers/models/grok-4.7).
Ne jamais placer une clé dans le dépôt, le navigateur ou une variable `VITE_`.
Si cette option est activée, le chat transmet à Grok le nouveau message et des indications
sur les filtres, sans les messages précédents ni les chiffres du compte.
L'ancienne page transmet les fréquences sportives et jusqu'à trente candidats
(identifiant de rencontre, sport, date et heure) pour le classement.

## Équipe

- Rayen Bejaoui
- Mohamed Dridi
- Yassine Kchok
- Elhoussine Ouadhour
- Tarek Aziz Ben Amara
