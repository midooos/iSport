import 'dart:convert';

import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:isport_mobile/api/api_client.dart';
import 'package:isport_mobile/api/token_storage.dart';
import 'package:isport_mobile/app.dart';
import 'package:isport_mobile/services/activity_service.dart';
import 'package:isport_mobile/services/auth_service.dart';
import 'package:isport_mobile/services/event_service.dart';
import 'package:isport_mobile/services/profile_service.dart';

http.Response jsonResponse(Object body, int status) => http.Response.bytes(
  utf8.encode(jsonEncode(body)),
  status,
  headers: {'content-type': 'application/json; charset=utf-8'},
);

Map<String, Object?> event(
  int id,
  String title,
  String sport, {
  int count = 0,
  int max = 10,
  bool joined = false,
}) => {
  'id': id,
  'title': title,
  'sport': sport,
  'date': '2026-12-0${id % 9 + 1}',
  'time': '18:00',
  'location': 'Stade municipal',
  'maxParticipants': max,
  'participantsCount': count,
  'status': count >= max ? 'COMPLET' : 'OUVERT',
  'organizer': {'id': 1, 'login': 'sami'},
  'joined': joined,
};

/// Faux back : répond à /api/auth/login et /api/events comme le vrai.
class FakeBackend {
  final requests = <http.Request>[];
  bool tokenExpired = false;
  bool conflict = false;
  bool chatExpired = false;
  Map<String, Object?> profile = {
    'id': 1,
    'login': 'demo',
    'email': 'demo@isport.com',
  };
  List<Map<String, Object?>> events = [
    event(1, 'Foot à 5', 'Football', count: 2, joined: true),
    event(2, 'Basket 3x3', 'Basketball', count: 6, max: 6),
  ];
  final messages = <Map<String, Object?>>[
    {
      'id': 21,
      'content': 'Bonjour à tous',
      'sentAt': '2026-12-05T18:04:12',
      'author': {'id': 1, 'login': 'demo'},
    },
  ];

  Future<http.Response> handle(http.Request request) async {
    requests.add(request);
    if (request.url.path == '/api/auth/login') {
      final body = jsonDecode(request.body) as Map<String, dynamic>;
      if (body['password'] != 'motdepasse1') {
        return jsonResponse({
          'message': 'Email ou mot de passe incorrect',
        }, 401);
      }
      return jsonResponse({
        'token': 'jwt-ok',
        'user': {'id': 1, 'login': 'demo', 'email': body['email']},
      }, 200);
    }
    if (request.url.path == '/api/auth/register') {
      final body = jsonDecode(request.body) as Map<String, dynamic>;
      if (body['confirmPassword'] != body['password']) {
        return jsonResponse({
          'message': 'La confirmation ne correspond pas au mot de passe',
        }, 400);
      }
      return jsonResponse({
        'id': 2,
        'login': body['login'],
        'email': body['email'],
      }, 201);
    }
    if (request.url.path == '/api/events/1/messages') {
      if (chatExpired) return jsonResponse({'message': 'Session expirée'}, 401);
      if (events.first['joined'] != true) {
        return jsonResponse({'message': 'Accès au chat refusé'}, 403);
      }
      if (request.method == 'GET') {
        return jsonResponse(messages, 200);
      }
      final body = jsonDecode(request.body) as Map<String, dynamic>;
      messages.add({
        'id': 22,
        'content': body['content'],
        'sentAt': '2026-12-05T18:05:12',
        'author': {'id': 1, 'login': 'demo'},
      });
      return jsonResponse(messages.last, 201);
    }
    if (request.url.path == '/api/events/history') {
      return jsonResponse([events.first], 200);
    }
    if (request.url.path == '/api/users/me') {
      if (request.method == 'PUT') {
        final body = jsonDecode(request.body) as Map<String, dynamic>;
        profile = {'id': 1, 'login': body['login'], 'email': body['email']};
      }
      return jsonResponse(profile, 200);
    }
    if (request.url.path == '/api/assistant/analytics') {
      return jsonResponse({
        'joined': 3,
        'completed': 2,
        'created': 1,
        'bySport': {'football': 2, 'padel': 1},
        'byMonth': {'2026-12': 3},
      }, 200);
    }
    if (request.method == 'POST' &&
        request.url.path.startsWith('/api/events/1/')) {
      if (conflict) {
        return jsonResponse({'message': 'Dernière place prise'}, 409);
      }
      final joined = request.url.path.endsWith('/join');
      events.first = event(
        1,
        'Foot à 5',
        'Football',
        count: joined ? 2 : 1,
        joined: joined,
      );
      return jsonResponse(events.first, 200);
    }
    if (request.url.path == '/api/events') {
      if (tokenExpired || request.headers['Authorization'] != 'Bearer jwt-ok') {
        return jsonResponse({'message': 'Vous devez être connecté'}, 401);
      }
      final sport = request.url.queryParameters['sport'];
      return jsonResponse(
        events.where((e) => sport == null || e['sport'] == sport).toList(),
        200,
      );
    }
    return jsonResponse({'message': 'Introuvable'}, 404);
  }
}

void main() {
  late FakeBackend backend;

  Future<void> startApp(WidgetTester tester, {String? savedToken}) async {
    FlutterSecureStorage.setMockInitialValues(
      savedToken == null ? {} : {'isport_token': savedToken},
    );
    backend = FakeBackend();
    final api = ApiClient(
      baseUrl: 'http://api.test',
      tokenStorage: TokenStorage(),
      httpClient: MockClient(backend.handle),
    );
    await tester.pumpWidget(
      IsportApp(
        auth: AuthService(api),
        activity: ActivityService(api),
        events: EventService(api),
        profile: ProfileService(api),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('sans session, l\'app s\'ouvre sur la connexion', (tester) async {
    await startApp(tester);

    expect(find.text('Connexion'), findsOneWidget);
    expect(find.text('Se connecter'), findsOneWidget);
  });

  testWidgets('la connexion mène à la liste des événements à venir', (
    tester,
  ) async {
    await startApp(tester);

    await tester.enterText(
      find.byKey(const Key('login-email')),
      'demo@isport.com',
    );
    await tester.enterText(
      find.byKey(const Key('login-password')),
      'motdepasse1',
    );
    await tester.tap(find.byKey(const Key('login-submit')));
    await tester.pumpAndSettle();

    expect(find.text('On joue ?'), findsOneWidget);
    expect(find.text('2 événements'), findsOneWidget);
    expect(find.text('Foot à 5'), findsOneWidget);
    expect(find.text('8 places restantes'), findsOneWidget);
    expect(find.text('Inscrit'), findsOneWidget);
    expect(find.text('Basket 3x3'), findsOneWidget);
    expect(find.text('Complet'), findsOneWidget);
  });

  testWidgets('l\'inscription crée un compte puis revient à la connexion', (
    tester,
  ) async {
    await startApp(tester);

    await tester.tap(find.byKey(const Key('login-register')));
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(const Key('register-login')), 'nouveau');
    await tester.enterText(
      find.byKey(const Key('register-email')),
      'nouveau@isport.com',
    );
    await tester.enterText(
      find.byKey(const Key('register-password')),
      'motdepasse1',
    );
    await tester.enterText(
      find.byKey(const Key('register-confirm-password')),
      'motdepasse1',
    );
    await tester.tap(find.byKey(const Key('register-submit')));
    await tester.pumpAndSettle();

    expect(find.text('Connexion'), findsOneWidget);
    expect(
      find.text('Compte créé. Connecte-toi pour continuer.'),
      findsOneWidget,
    );
    expect(backend.requests.last.url.path, '/api/auth/register');
  });

  testWidgets('retour depuis l\'inscription ne restaure pas la connexion', (
    tester,
  ) async {
    await startApp(tester);

    await tester.enterText(
      find.byKey(const Key('login-email')),
      'prefilled@isport.com',
    );
    await tester.tap(find.byKey(const Key('login-register')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('register-back-login')));
    await tester.pumpAndSettle();

    expect(find.text('Connexion'), findsOneWidget);
    expect(
      Navigator.of(tester.element(find.text('Connexion'))).canPop(),
      isFalse,
    );
  });

  testWidgets('le profil affiche puis modifie les informations', (
    tester,
  ) async {
    await startApp(tester, savedToken: 'jwt-ok');

    await tester.tap(find.byTooltip('Mon profil'));
    await tester.pumpAndSettle();

    expect(find.text('Mon profil'), findsOneWidget);
    expect(find.text('demo'), findsOneWidget);
    expect(find.text('demo@isport.com'), findsOneWidget);

    await tester.enterText(find.byKey(const Key('profile-login')), 'samir');
    await tester.enterText(
      find.byKey(const Key('profile-email')),
      'samir@isport.com',
    );
    await tester.tap(find.byKey(const Key('profile-submit')));
    await tester.pumpAndSettle();

    expect(find.text('Profil modifié avec succès.'), findsOneWidget);
    expect(backend.requests.last.method, 'PUT');
    expect(backend.requests.last.url.path, '/api/users/me');
  });

  testWidgets(
    'mauvais mot de passe : message d\'erreur, on reste sur la connexion',
    (tester) async {
      await startApp(tester);

      await tester.enterText(
        find.byKey(const Key('login-email')),
        'demo@isport.com',
      );
      await tester.enterText(find.byKey(const Key('login-password')), 'faux');
      await tester.tap(find.byKey(const Key('login-submit')));
      await tester.pumpAndSettle();

      expect(find.text('Email ou mot de passe incorrect.'), findsOneWidget);
      expect(find.text('On joue ?'), findsNothing);
    },
  );

  testWidgets('champs vides : validation sans appel au serveur', (
    tester,
  ) async {
    await startApp(tester);

    await tester.tap(find.byKey(const Key('login-submit')));
    await tester.pumpAndSettle();

    expect(find.text('Indique ton email.'), findsOneWidget);
    expect(find.text('Indique ton mot de passe.'), findsOneWidget);
    expect(backend.requests, isEmpty);
  });

  testWidgets('avec un token enregistré, l\'app ouvre directement la liste', (
    tester,
  ) async {
    await startApp(tester, savedToken: 'jwt-ok');

    expect(find.text('On joue ?'), findsOneWidget);
    expect(find.text('Foot à 5'), findsOneWidget);
  });

  testWidgets('le filtre par sport recharge la liste depuis le back', (
    tester,
  ) async {
    await startApp(tester, savedToken: 'jwt-ok');

    await tester.tap(find.widgetWithText(ChoiceChip, 'Basketball'));
    await tester.pumpAndSettle();

    expect(backend.requests.last.url.queryParameters, {'sport': 'Basketball'});
    expect(find.text('1 événement · Basketball'), findsOneWidget);
    expect(find.text('Basket 3x3'), findsOneWidget);
    expect(find.text('Foot à 5'), findsNothing);

    // « Tennis » est plus loin dans la barre de filtres : on la fait défiler comme un utilisateur
    final tennis = find.widgetWithText(ChoiceChip, 'Tennis');
    await tester.ensureVisible(tennis);
    await tester.pumpAndSettle();
    await tester.tap(tennis);
    await tester.pumpAndSettle();

    expect(find.text('Aucun événement à venir pour ce sport.'), findsOneWidget);
    await tester.tap(find.text('Voir tous les sports'));
    await tester.pumpAndSettle();
    expect(find.text('2 événements'), findsOneWidget);
  });

  testWidgets('filtrer par lieu et réinitialiser', (tester) async {
    await startApp(tester, savedToken: 'jwt-ok');
    await tester.tap(find.byTooltip('Filtrer par date et lieu'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), 'Lac 2');
    await tester.tap(find.text('Rechercher'));
    await tester.pumpAndSettle();
    expect(backend.requests.last.url.queryParameters['location'], 'Lac 2');
    expect(find.text('Aucune rencontre pour ces filtres.'), findsOneWidget);
    await tester.tap(find.text('Effacer les filtres'));
    await tester.pumpAndSettle();
    expect(backend.requests.last.url.hasQuery, isFalse);
    expect(find.text('Foot à 5'), findsOneWidget);
  });

  testWidgets('après un départ, le chat est refusé sans perdre la session', (
    tester,
  ) async {
    await startApp(tester, savedToken: 'jwt-ok');
    await tester.tap(find.widgetWithText(ChoiceChip, 'Football'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Quitter'));
    await tester.pumpAndSettle();
    expect(backend.requests.last.url.path, '/api/events/1/leave');
    await tester.tap(find.text('Chat'));
    await tester.pumpAndSettle();
    expect(find.text('Accès au chat refusé'), findsOneWidget);
    expect(find.text('Bonjour à tous'), findsNothing);
    await tester.pageBack();
    await tester.pumpAndSettle();
    await tester.tap(find.text('Rejoindre'));
    await tester.pumpAndSettle();
    expect(backend.requests.last.url.path, '/api/events/1/join');
    expect(backend.requests.last.headers['Authorization'], 'Bearer jwt-ok');
    await tester.tap(find.text('Chat'));
    await tester.pumpAndSettle();
    expect(find.text('Bonjour à tous'), findsOneWidget);
  });

  testWidgets(
    'session expirée pendant un envoi : retour à la connexion sans accès au chat',
    (tester) async {
      await startApp(tester, savedToken: 'jwt-ok');
      await tester.tap(find.widgetWithText(OutlinedButton, 'Chat').first);
      await tester.pumpAndSettle();
      final input = find.byKey(const Key('chat-message'));
      final send = find.byKey(const Key('chat-send'));
      final count = backend.requests.length;
      await tester.enterText(input, '   ');
      await tester.tap(send);
      await tester.pumpAndSettle();
      expect(backend.requests, hasLength(count));
      backend.chatExpired = true;
      await tester.enterText(input, 'Message non transmis');
      await tester.tap(send);
      await tester.pumpAndSettle();
      expect(backend.requests.last.method, 'POST');
      expect(find.text('Ta session a expiré. Reconnecte-toi.'), findsOneWidget);
      expect(
        await const FlutterSecureStorage().read(key: 'isport_token'),
        isNull,
      );
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(find.text('Connexion'), findsOneWidget);
      expect(input, findsNothing);
    },
  );

  testWidgets('ouvrir le chat et envoyer un message', (tester) async {
    await startApp(tester, savedToken: 'jwt-ok');

    await tester.tap(find.widgetWithText(OutlinedButton, 'Chat').first);
    await tester.pumpAndSettle();

    expect(find.text('Foot à 5'), findsOneWidget);
    expect(find.text('Bonjour à tous'), findsOneWidget);
    await tester.enterText(
      find.byKey(const Key('chat-message')),
      'Nouvelle question',
    );
    await tester.tap(find.byKey(const Key('chat-send')));
    await tester.pumpAndSettle();

    expect(find.text('Nouvelle question'), findsOneWidget);
    expect(backend.requests.last.method, 'POST');
    expect(backend.requests.last.url.path, '/api/events/1/messages');
  });

  testWidgets('ouvrir l\'historique avec les statistiques', (tester) async {
    await startApp(tester, savedToken: 'jwt-ok');

    await tester.tap(find.byTooltip('Historique et statistiques'));
    await tester.pumpAndSettle();

    expect(find.text('Historique et statistiques'), findsOneWidget);
    expect(find.text('Inscriptions'), findsOneWidget);
    expect(
      find.descendant(
        of: find.widgetWithText(Card, 'Inscriptions'),
        matching: find.text('3'),
      ),
      findsOneWidget,
    );
    expect(find.text('football'), findsOneWidget);
    expect(find.text('Foot à 5'), findsOneWidget);
  });

  testWidgets('quitter, rejoindre et ne pas dépasser la capacité', (
    tester,
  ) async {
    await startApp(tester, savedToken: 'jwt-ok');
    final full = find.widgetWithText(FilledButton, 'Rejoindre');
    expect(tester.widget<FilledButton>(full).onPressed, isNull);
    await tester.tap(find.text('Quitter'));
    await tester.pumpAndSettle();
    expect(find.text('9 places restantes'), findsOneWidget);
    await tester.tap(find.text('Rejoindre').first);
    await tester.pumpAndSettle();
    expect(find.text('8 places restantes'), findsOneWidget);
    expect(find.text('Quitter'), findsOneWidget);
    backend.conflict = true;
    await tester.tap(find.text('Quitter'));
    await tester.pumpAndSettle();
    expect(find.text('Dernière place prise'), findsOneWidget);
    expect(backend.requests.last.method, 'GET');
  });

  testWidgets('aucun événement : message vide', (tester) async {
    FlutterSecureStorage.setMockInitialValues({'isport_token': 'jwt-ok'});
    backend = FakeBackend()..events = [];
    final api = ApiClient(
      baseUrl: 'http://api.test',
      tokenStorage: TokenStorage(),
      httpClient: MockClient(backend.handle),
    );
    await tester.pumpWidget(
      IsportApp(
        auth: AuthService(api),
        activity: ActivityService(api),
        events: EventService(api),
        profile: ProfileService(api),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Aucun événement à venir.'), findsOneWidget);
  });

  testWidgets('token expiré : retour à la connexion avec un message', (
    tester,
  ) async {
    await startApp(tester, savedToken: 'jwt-perime');

    expect(find.text('Connexion'), findsOneWidget);
    expect(find.text('Ta session a expiré. Reconnecte-toi.'), findsOneWidget);
    expect(
      const FlutterSecureStorage().read(key: 'isport_token'),
      completion(isNull),
    );
  });

  testWidgets('se déconnecter ramène à la connexion', (tester) async {
    await startApp(tester, savedToken: 'jwt-ok');

    await tester.tap(find.byTooltip('Se déconnecter'));
    await tester.pumpAndSettle();

    expect(find.text('Connexion'), findsOneWidget);
  });
}
