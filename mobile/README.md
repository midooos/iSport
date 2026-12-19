# iSport mobile (Flutter)

Application mobile iSport (US-23) : connexion et liste des événements à venir.
Elle appelle la même API REST Spring Boot que le site (voir `docs/api-contract.md`).

## Lancer l'application

1. Démarrer le back, par exemple avec les données de démo :

   ```
   cd backend
   mvn spring-boot:run -Dspring-boot.run.profiles=dev
   ```

   Compte de démo : `demo@isport.com` / `motdepasse1`.

2. Lancer l'app sur un émulateur Android :

   ```
   cd mobile
   flutter pub get
   flutter run
   ```

Par défaut, l'app appelle `http://10.0.2.2:8080`, qui est l'adresse de l'ordinateur vue depuis l'émulateur Android.
Pour un simulateur iOS, un téléphone réel ou un serveur déployé, il faut donner l'adresse au lancement :

```
flutter run --dart-define=API_URL=http://localhost:8080        # simulateur iOS
flutter run --dart-define=API_URL=http://192.168.1.20:8080     # téléphone sur le même Wi-Fi que l'ordinateur
```

Le HTTP non chiffré est autorisé seulement en debug sur Android, et vers le réseau local sur iOS.
En production, l'API doit être servie en HTTPS.

## Vérifier

```
flutter analyze
flutter test
```

Les tests n'appellent pas le vrai back : ils utilisent un faux serveur (`MockClient` de `package:http`).

## Organisation du code

```
lib/
  main.dart               point d'entrée : crée le client HTTP et les services
  app.dart                thème, navigation (routes) et accès aux services
  config.dart             adresse de l'API (API_URL)
  api/api_client.dart     client HTTP : token JWT, JSON, erreurs { "message": ... }
  api/token_storage.dart  garde le token sur l'appareil
  models/                 Event et User, lus depuis le JSON du contrat d'API
  services/               AuthService (connexion), EventService (liste des événements)
  screens/                démarrage, connexion, liste des événements à venir
  widgets/event_card.dart carte d'un événement dans la liste
```

Navigation : au démarrage, l'app ouvre la liste si un token est enregistré, sinon la connexion.
Si le token a expiré (réponse 401), elle revient à la connexion avec un message.
