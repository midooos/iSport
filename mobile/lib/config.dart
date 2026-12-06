// Adresse de l'API REST Spring Boot.
//
// Par défaut : http://10.0.2.2:8080, qui est l'adresse de l'ordinateur vue depuis l'émulateur Android.
// Pour un simulateur iOS, un téléphone réel ou un serveur déployé, la changer au lancement :
//   flutter run --dart-define=API_URL=http://192.168.1.20:8080
const String apiBaseUrl = String.fromEnvironment(
  'API_URL',
  defaultValue: 'http://10.0.2.2:8080',
);
