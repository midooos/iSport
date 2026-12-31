# Contrat d'API

Ce document dit au front et au back comment ils se parlent .
## Règles générales

- Toutes les routes commencent par `/api`.
- Les données sont échangées en JSON.
- Les routes protégées demandent l'en-tête `Authorization: Bearer <token>`. Le token (JWT) est donné par la connexion et dure 24 heures.
- Les dates s'écrivent `2026-12-05` et les heures `18:00`.
- En cas d'erreur, le back renvoie un code HTTP et un message lisible :

```json
{ "message": "L'événement est complet" }
```

Codes utilisés : `400` données invalides, `401` pas connecté ou token invalide, `404` introuvable, `409` conflit (déjà inscrit, événement complet, email déjà utilisé).

## Accueil public

### GET /api/public/events

Sans session, cette route retourne au maximum trois événements futurs non annulés, par date
de début puis par identifiant. Le paramètre facultatif `sport` filtre avant la limite,
sans tenir compte de la casse. Pour le basket, utiliser `?sport=Basketball`.
Chaque élément contient `title`, `sport`, `startsAt` (date et heure locales ISO),
`location` et `availablePlaces` (zéro si complet). Une liste vide indique qu'il n'y a
aucune rencontre correspondante. La liste complète et les actions nécessitent toujours un JWT.

## Assistant IA — US-26

Toutes les routes sont protégées par JWT (`401` sans session valide).

### POST /api/assistant/chat

```json
{"message":"Et à Tunis ?","context":{"topic":"EVENTS","period":"ANY","sport":"Padel","location":"ariana","fromTime":"18:00:00"},"previous":["Du padel à Ariana après 18h"]}
```

Seul `message` est obligatoire (1 à 400 caractères, hors chaîne vide ou blanche).
Renvoyer le `context` de la réponse précédente pour affiner la demande.
`previous` contient jusqu'à trois messages utilisateur de 400 caractères chacun pour Ollama.
Les entrées invalides donnent `400`. L'identité vient du JWT.

La réponse `200` contient `reply`, `engine` (`OLLAMA`, `GROK` ou `LOCAL` pour les règles directes),
`context`, `events` et `activity`. Les deux derniers champs sont nuls hors demande correspondante.

- `EVENTS` renvoie jusqu'à cinq propositions disponibles au format de la route de recommandations.
  Les filtres portent sur le sport, le lieu, la période et l'heure locale de début
  (`fromTime` inclus, `beforeTime` exclu). « Actualiser » relit la base sans interroger de modèle.
- `ACTIVITY` renvoie `firstDay` et `lastDay` inclus, puis `registered` et `organized`.
  Chaque groupe contient `total`, `started`, `upcoming` et `bySport`. Le serveur utilise
  les dates locales de début des rencontres en cours de validité, du lundi au dimanche pour
  la semaine et du premier au dernier jour du mois. Une rencontre qui a commencé n'atteste
  aucune présence. Un organisateur peut aussi être inscrit.
- Les périodes reconnues sont `TODAY`, `TOMORROW`, `WEEK`, `WEEKEND`, `MONTH`, `ANY` (recherche sans date).
  L'activité utilise la semaine par défaut. La route de conversation ne modifie aucune inscription.

### GET /api/assistant/recommendations

Réponse `200` avec une liste de zéro à cinq objets contenant `event` (l'objet événement complet)
et `reason` (explication en français). Seules les rencontres futures, ouvertes et non rejointes
sont éligibles. Sans clé, ou si le modèle échoue, les sports déjà pratiqués passent en premier,
puis les dates les plus proches. Les propositions invalides sont ignorées.
Pour s'inscrire, utiliser POST /api/events/{id}/join. En cas de `404` ou `409`, actualiser la liste.

### GET /api/assistant/analytics

Exemple de réponse `200`

```json
{"joined":3,"completed":2,"created":1,"bySport":{"tennis":2,"padel":1},"byMonth":{"2026-11":2,"2026-12":1}}
```

`joined` compte les inscriptions conservées, `completed` celles dont l'heure de début est passée
et `created` les événements organisés. Organiser ne vaut pas inscription. Les répartitions portent
sur les inscriptions, par sport en minuscules et par mois de la rencontre. Les mois vides sont omis.

### GET /api/users/me/stats (connecté) — US-21

La route utilise uniquement le compte identifié par le JWT. Elle renvoie `401` si la session
est invalide ou si le compte a été supprimé. Exemple de réponse `200` pour un nouveau compte

```json
{"created":0,"joined":0}
```

`created` compte les événements organisés et `joined` les inscriptions conservées, toutes dates
confondues. Un organisateur inscrit à sa propre rencontre compte une fois dans chaque total.
Une annulation retire la rencontre des deux totaux. Quitter une rencontre réduit seulement
`joined`. Une inscription ne prouve pas la présence.

### GET /api/users/me/events (connecté) : US-20

Historique de l'utilisateur connecté. On y trouve les événements qu'il organise et ceux auxquels il est inscrit, séparés en deux listes d'objets événement :

- `upcoming` : les événements à venir, du plus proche au plus lointain ;
- `past` : les événements passés, du plus récent au plus ancien.

```json
{
  "upcoming": [ { "id": 12, "title": "Match de foot du samedi", "joined": true, "organizer": { "id": 5, "login": "sami" }, "...": "..." } ],
  "past": [ { "id": 4, "title": "Footing du dimanche", "joined": false, "organizer": { "id": 3, "login": "mohamed" }, "...": "..." } ]
}
```

Pour savoir le rôle de l'utilisateur dans un événement : `organizer.id` égal à son id veut dire qu'il l'organise, `joined` à `true` veut dire qu'il y est inscrit. Les deux peuvent être vrais en même temps. Un événement n'apparaît qu'une fois, même si les deux sont vrais. Les listes sont vides si l'utilisateur n'a aucun événement.

- `200` : `{ "upcoming": [...], "past": [...] }`
- `401` : pas connecté

### GET /api/events/history

Réponse `200` avec la liste des événements passés auxquels l'utilisateur connecté a participé,
du plus récent au plus ancien. Chaque objet suit le contrat de l'objet événement.

## Objet événement

C'est ce que renvoient toutes les routes qui parlent d'un événement.

```json
{
  "id": 12,
  "title": "Match de foot du samedi",
  "sport": "football",
  "date": "2026-12-05",
  "time": "18:00",
  "location": "Stade municipal",
  "maxParticipants": 10,
  "participantsCount": 7,
  "status": "OUVERT",
  "organizer": { "id": 3, "login": "mohamed" },
  "joined": false
}
```

`status` vaut `OUVERT` ou `COMPLET`. `joined` dit si l'utilisateur connecté participe déjà à l'événement.

## Routes

### GET /api/health (public)

Sert à vérifier que le back tourne. Réponse `200` : `{ "status": "ok" }`.

### POST /api/auth/register (public) : US-01 et US-02

Corps :

```json
{ "login": "mohamed", "email": "mohamed@mail.com", "password": "motdepasse1", "confirmPassword": "motdepasse1" }
```

Règles de validation : email valide, mot de passe de 8 caractères minimum, confirmation identique au mot de passe.

- `201` : `{ "id": 3, "login": "mohamed", "email": "mohamed@mail.com" }`
- `400` : un champ est invalide (le message dit lequel)
- `409` : email ou nom d'utilisateur déjà utilisé

Lorsque le relais d’e-mail est activé, le serveur renvoie `202` avec `challenge`, `expiresIn` (600 secondes) et `retryIn` (60 secondes) au lieu de créer immédiatement le compte. Un nouvel envoi remplace la demande précédente. Les limites de fréquence donnent `429` et une défaillance du relais `503`. Le client ne persiste ni le mot de passe ni le défi.

### POST /api/auth/register/verify (public)

Envoyer `challenge` et `code` (chaîne de six chiffres). Un code correct crée le compte une seule fois et renvoie `201` avec son profil sans jeton de session. La connexion reste séparée. Un code incorrect, épuisé, expiré ou déjà consommé donne `400`. Après cinq essais, demander un nouveau code.

### GET /api/saved et PUT /api/saved/{eventId} (connecté)

La lecture renvoie un tableau d’identifiants des favoris à venir, sans les rencontres annulées. Pour ajouter ou retirer un favori, envoyer le booléen `saved` dans un objet JSON. La réponse contient la liste actualisée du compte connecté. Un ajout sur un événement indisponible donne `404`. Enregistrer une rencontre ne réserve aucune place.

### POST /api/auth/login (public) : US-03

Corps : `{ "email": "mohamed@mail.com", "password": "motdepasse1" }`

- `200` : `{ "token": "<jwt>", "user": { "id": 3, "login": "mohamed", "email": "mohamed@mail.com" } }`
- `401` : email ou mot de passe incorrect

### GET /api/users/me (connecté) : US-18

- `200` : `{ "id": 3, "login": "mohamed", "email": "mohamed@mail.com" }`
- `401` : pas connecté

### PUT /api/users/me (connecté) — KAN-91

Envoyer `{"login":"sami","email":"sami@example.org"}`. Le login est limité à 50 caractères.
L'email est enregistré en minuscules. Réponse `200` avec le même objet que GET /api/users/me.
Les champs invalides donnent `400`, un email ou login déjà pris donne `409`.

### Photo de profil — KAN-116

Les trois opérations utilisent le compte du JWT et renvoient `401` sans authentification.
L'image est conservée séparément des réponses JSON du profil.

- `PUT /api/users/me/photo` reçoit un champ `photo` en `multipart/form-data`.
  JPEG ou PNG, 5 Mo, 16 millions de pixels et 8 192 pixels par côté maximum.
  Le serveur recadre au centre, réduit à 512 × 512 au maximum et renvoie le PNG
  enregistré (`200`). Un fichier invalide (`400`) ou trop volumineux (`413`)
  laisse la photo précédente intacte.
- `GET /api/users/me/photo` renvoie l'image (`200`, `image/png`) ou `204` sans photo.
- `DELETE /api/users/me/photo` retire la photo et renvoie `204`, même si elle était absente.

### PUT /api/users/me/password (connecté) — KAN-91

Envoyer `{"currentPassword":"<actuel>","newPassword":"<nouveau>","confirmPassword":"<nouveau>"}`.
Réponse `204` sans corps. Un mot de passe actuel incorrect, une confirmation différente
ou un nouveau mot de passe invalide (minimum 8 caractères, maximum 72 octets UTF-8) donnent `400`.
Les deux routes renvoient `401` sans JWT valide ou si le compte a disparu.
Les JWT déjà émis restent valides jusqu'à leur expiration.

### POST /api/events (connecté) : US-05

Corps :

```json
{ "title": "Match de foot du samedi", "sport": "football", "date": "2026-12-05", "time": "18:00", "location": "Stade municipal", "maxParticipants": 10 }
```

Règles : tous les champs sont obligatoires, la date ne doit pas être passée, `maxParticipants` est au moins 2.

- `201` : l'objet événement
- `400` : un champ est invalide
- `401` : pas connecté

### PUT et DELETE /api/events/{id} (organisateur) — US-11

PUT accepte le même corps complet que la création. Réponse `200` avec l'événement mis à jour.
L'organisateur et les inscriptions restent inchangés. Une capacité égale au nombre d'inscrits donne `COMPLET`.
DELETE sans corps répond `204`. L'annulation conserve les données en base et rend l'événement inaccessible.

- `400` pour des champs invalides ou une nouvelle date passée
- `401` sans JWT valide, `403` pour un autre utilisateur
- `404` pour un événement absent ou déjà annulé
- `409` si l'événement a commencé ou si la capacité demandée est inférieure au nombre d'inscrits

### GET /api/events (connecté) : US-06 et US-15

Renvoie les événements à venir, triés par date (du plus proche au plus lointain).
Les paramètres facultatifs peuvent être combinés :

- `sport` filtre sans tenir compte de la casse.
- `date` conserve uniquement le jour indiqué au format `2026-12-05`.
- `location` recherche une sous-chaîne du lieu sans tenir compte de la casse.

- `200` : une liste d'objets événement
- `401` : pas connecté

### GET /api/events/{id} (connecté) — KAN-78

Le détail inclut les champs de l'événement et la liste `participants` triée par login. Chaque participant est décrit par son `id` et son `login`.
Les coordonnées `latitude` et `longitude` valent `null` si elles sont inconnues ou si le lieu a changé.
La carte peut utiliser le nom du lieu. Pour envoyer les lieux à Nominatim (OpenStreetMap) lors de la création, activer explicitement `GEOCODING_ENABLED=true`. Une indisponibilité du service n'empêche pas la création.

- `200` : l'objet événement
- `401` : pas connecté
- `404` : événement absent ou annulé

### GET /api/events/{id}/participants (connecté) — KAN-78

Renvoie les participants triés par nom d'utilisateur. Chaque élément contient `id` et `login`.

- `200` : une liste de participants, éventuellement vide
- `401` : pas connecté
- `404` : événement absent ou annulé

### Application mobile — KAN-107 et KAN-108

Le client Flutter combine `sport`, `date` (jour local au format `2026-12-05`) et `location`
sur GET /api/events. Il ignore les champs vides et applique aussi le jour et la recherche
de lieu sans distinction de casse côté mobile tant que le serveur du Sprint 1 ignore ces paramètres.
Les deux actions ci-dessous remplacent la carte avec la réponse du serveur. Une erreur
`401` renvoie à la connexion, `404` ou `409` déclenche une actualisation.

### POST /api/events/{id}/join (connecté) : US-08 et US-10

Pas de corps. L'inscription et la mise à jour du statut se font en une seule opération, pour qu'il n'y ait jamais plus de participants que la capacité, même si plusieurs personnes s'inscrivent en même temps. Quand la dernière place est prise, le statut passe à `COMPLET`.

- `200` : l'objet événement mis à jour
- `404` : événement introuvable
- `409` : déjà inscrit, ou événement complet

### POST /api/events/{id}/leave (connecté) : US-09

Pas de corps. Si l'événement était complet, il repasse à `OUVERT`.

- `200` : l'objet événement mis à jour
- `404` : événement introuvable
- `409` : l'utilisateur n'était pas inscrit

### Chat de l’événement — KAN-80

Un JWT valide et une inscription active sont nécessaires pour lire ou écrire.
L’organisateur conserve l’accès même sans inscription. Quitter l’événement retire
immédiatement les deux droits aux autres joueurs. Une annulation ferme le chat.

**GET /api/events/{id}/messages** renvoie `200` et une liste par ordre chronologique,
vide si personne n’a encore écrit. Chaque message a la forme suivante.

```json
{"id":1,"content":"Je ramène un ballon.","sentAt":"2026-12-04T19:12:05","author":{"id":3,"login":"mohamed"}}
```

**POST /api/events/{id}/messages** accepte `{"content":"Je ramène un ballon."}`
et renvoie `201` avec le message créé. Le texte ne peut pas être vide ni dépasser
500 caractères. Les espaces aux extrémités sont retirés.

- `400` si le contenu est invalide
- `401` sans session valide
- `403` pour un utilisateur extérieur à la rencontre
- `404` si l’événement est absent ou annulé
### Notifications de nouveaux messages — KAN-114

**GET /api/events/messages/unread** renvoie les compteurs de messages non lus
pour les événements auxquels l'utilisateur connecté participe ou qu'il organise.
Chaque ligne donne le titre de la rencontre et le nombre de messages non lus.
Les discussions sont triées du dernier message non lu au plus ancien.

```json
[{"eventId":12,"eventTitle":"Foot à 5","unreadCount":3}]
```

Les messages envoyés par l'utilisateur connecté ne sont pas comptés. Ouvrir
**GET /api/events/{id}/messages** marque les messages de cet événement comme lus.

### Notifications de modification et d’annulation — KAN-115

Ces routes nécessitent le JWT du destinataire. Une modification ou une annulation
avertit les inscrits, sauf l’organisateur. La consultation de la liste ne change
pas l’état de lecture. Le titre reste disponible après une annulation.

- `GET /api/notifications` retourne les alertes de la plus récente à la plus ancienne.
- `GET /api/notifications/unread-count` retourne par exemple `{"unread":1}`.
- `POST /api/notifications/{id}/read` renvoie l’alerte lue ou `404` si elle est absente
  ou appartient à un autre compte.
- `POST /api/notifications/read-all` marque les alertes d’événements comme lues
  et retourne `204`. Les messages restent non lus jusqu’à l’ouverture du chat.

```json
[{"id":5,"eventId":12,"eventTitle":"Foot à 5","type":"UPDATED","message":"Nouvelle heure : 19:00","createdAt":"2026-12-04T15:00:00","read":false}]
```

Le type vaut `UPDATED` ou `CANCELLED`. La cloche additionne les alertes non lues
et les messages non lus, avec actualisation périodique dans l’application.
