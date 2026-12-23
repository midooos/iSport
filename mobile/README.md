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

### Test d'intégration du Sprint 2

Les scénarios KAN-106 et KAN-110 s'exécutent sur un émulateur Android de test
sans session enregistrée. Démarrer une instance Spring avec le profil `dev`
et sa base en mémoire neuve. Le test rejoint la rencontre Basket 3x3, publie
un message de test puis quitte la rencontre. Ne pas utiliser une base partagée.

Depuis `mobile`, après avoir lancé l'émulateur, exécuter `flutter devices` puis
remplacer `emulator-5554` par son identifiant si nécessaire.

```sh
flutter test integration_test/sprint2_test.dart -d emulator-5554 --dart-define=API_URL=http://10.0.2.2:8080
```

Le scénario vérifie aussi l'inscription, le refus d'un mot de passe incorrect,
la connexion, les six rencontres à venir et le retour depuis la liste. Il recrée
l'arbre Flutter et les services avant et après déconnexion pour vérifier le
stockage de la session. Il filtre par sport et par lieu et relit le message
après réouverture du chat. Un second scénario utilise un serveur HTTP local
sur l'appareil pour distinguer une liste vide d'une coupure réseau.

Le workflow « Recette Android du Sprint 2 » lance ces scénarios sur Android 14
avec Spring en mode dev. Il utilise `adb reverse` pour joindre le port local
8080 du runner. Aucun compte externe ni serveur partagé n'est nécessaire.

Sans appareil, la commande suivante exerce les mêmes écrans et la même API
locale avec le moteur de test Flutter. Seul le stockage sécurisé est simulé.
Ce contrôle ne vérifie pas la couche Android.

```sh
flutter test test/sprint2_host.dart --dart-define=API_URL=http://127.0.0.1:8080 --dart-define=INTEGRATION_TEST_SHOULD_REPORT_RESULTS_TO_NATIVE=false
```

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
