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
import 'package:isport_mobile/widgets/welcome_text.dart';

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
  'organizer': {'id': 2, 'login': 'sami'},
  'joined': joined,
};

/// Faux back : répond à /api/auth/login et /api/events comme le vrai.
class FakeBackend {
  final requests = <http.Request>[];
  bool linkNeeded = false;
  bool codeNeeded = false;
  bool tokenExpired = false;
  static const portrait =
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=';
  bool hidePlayer = false;
  bool profileUnavailable = false;
  bool conflict = false;
  int unreadMessages = 0;
  final alerts = <Map<String, Object?>>[];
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
    if (request.url.path == '/api/saved') return jsonResponse([], 200);
    if (request.url.path == '/api/saved/1') {
      return jsonResponse(
        jsonDecode(request.body)['saved'] == true ? [1] : [],
        200,
      );
    }
    if (request.url.path == '/api/events/messages/unread') {
      return jsonResponse([
        if (unreadMessages > 0)
          {
            'eventId': 1,
            'eventTitle': 'Foot à 5',
            'unreadCount': unreadMessages,
          },
      ], 200);
    }
    if (request.url.path == '/api/notifications/unread-count') {
      return jsonResponse({
        'unread': alerts.where((a) => a['read'] == false).length,
      }, 200);
    }
    if (request.url.path == '/api/notifications') {
      return jsonResponse(alerts, 200);
    }
    if (request.method == 'POST' &&
        request.url.path == '/api/notifications/read-all') {
      for (final alert in alerts) {
        alert['read'] = true;
      }
      return http.Response('', 204);
    }
    if (request.method == 'POST' &&
        request.url.path == '/api/notifications/5/read') {
      alerts.first['read'] = true;
      return jsonResponse(alerts.first, 200);
    }
    if (request.url.path == '/api/public/events') {
      if (request.url.queryParameters['sport'] == 'Basketball') {
        return jsonResponse([], 200);
      }
      return jsonResponse([
        {
          'title': 'Une rencontre publique',
          'location': 'Ariana',
          'startsAt': '2026-12-21T18:30:00',
          'availablePlaces': 1,
        },
      ], 200);
    }
    if (request.url.path == '/api/assistant/chat') {
      final message = (jsonDecode(request.body) as Map)['message'];
      final stats = message == 'Mon activité';
      final counts = {
        'total': 2,
        'started': 1,
        'upcoming': 1,
        'bySport': {'Tennis': 2},
      };
      return jsonResponse({
        'reply': stats ? 'Tes statistiques' : 'Une proposition',
        'engine': 'LOCAL',
        'context': {
          'topic': stats ? 'ACTIVITY' : 'EVENTS',
          'period': stats ? 'WEEK' : 'ANY',
        },
        if (!stats && message != 'Actualiser')
          'events': [
            {
              'event': event(1, 'Session de test', 'Tennis'),
              'reason': 'À proximité',
            },
          ],
        if (stats)
          'activity': {
            'firstDay': '2026-12-21',
            'lastDay': '2026-12-27',
            'registered': counts,
            'organized': counts,
          },
      }, 200);
    }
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
    if (request.url.path == '/api/auth/register/verify') {
      if (jsonDecode(request.body)['code'] != '000123') {
        return jsonResponse({'message': 'Code incorrect'}, 400);
      }
      return jsonResponse({
        'id': 2,
        'login': 'nouveau',
        'email': 'nouveau@isport.com',
      }, 201);
    }
    if (request.url.path == '/api/settings') {
      final prefs = {
        'city': 'Tunis',
        'sport': 'Padel',
        'level': 'Loisir',
        'days': [2],
        'hour': '19:00',
        'bio': '',
        'visible': false,
        'matches': false,
        'updates': true,
        'messages': true,
        'social': true,
      };
      return jsonResponse(
        request.method == 'PUT' ? jsonDecode(request.body) : prefs,
        200,
      );
    }
    if (request.url.path == '/api/auth/register') {
      if (linkNeeded) {
        return jsonResponse({
          'challenge': 'email-link',
          'expiresIn': 1200,
          'retryIn': 60,
        }, 202);
      }
      if (codeNeeded) {
        return jsonResponse({'challenge': 'test-only', 'retryIn': 60}, 202);
      }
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
      if (request.method == 'GET') {
        unreadMessages = 0;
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
    if (request.url.path == '/api/players/portraits') {
      final ids = jsonDecode(request.body) as List;
      return jsonResponse(
        !hidePlayer && ids.contains(2) ? {'2': portrait} : {},
        200,
      );
    }
    if (request.url.path == '/api/players/2') {
      if (hidePlayer) {
        return jsonResponse({'message': 'Fiche indisponible'}, 404);
      }
      return jsonResponse({
        'login': 'sami',
        'portrait': portrait,
        'city': 'Ariana',
        'days': [2],
        'sport': 'Football',
        'level': 'Loisir',
        'bio': 'Disponible le soir',
        'hour': '19:00',
      }, 200);
    }
    if (request.url.path == '/api/play') {
      return jsonResponse({
        'now': '2026-12-01T12:00',
        'city': 'Ariana',
        'sport': 'Football',
        'slots': [],
        'owner': [],
        'games': [
          {
            'id': 5,
            'capacity': 10,
            'start': '2026-12-01T19:00',
            'location': 'Ariana',
            'sport': 'Football',
            'teams': [
              [3],
              [4],
            ],
            'joined': 7,
            'fits': 2,
            'budget': 10,
            'lead': false,
            'lost': false,
            'booked': false,
            'past': false,
            'cancelled': false,
          },
        ],
      }, 200);
    }
    if (request.url.path == '/api/users/me/photo') {
      return http.Response('', 204);
    }
    if (request.url.path == '/api/users/me') {
      if (profileUnavailable) return jsonResponse({}, 503);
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
  Future<void> press(WidgetTester tester, Finder target) async {
    await tester.ensureVisible(target);
    await tester.pumpAndSettle();
    await tester.tap(target);
    await tester.pumpAndSettle();
  }

  late FakeBackend backend;

  Future<void> startApp(
    WidgetTester tester, {
    String? savedToken,
    bool profileUnavailable = false,
  }) async {
    FlutterSecureStorage.setMockInitialValues(
      savedToken == null ? {} : {'isport_token': savedToken},
    );
    backend = FakeBackend()..profileUnavailable = profileUnavailable;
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

  testWidgets(
    'cloche : messages, changements et annulations ont des lectures distinctes',
    (tester) async {
      tester.view.physicalSize = const Size(340, 740);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await startApp(tester, savedToken: 'jwt-ok');
      backend.unreadMessages = 2;
      for (final cancelled in [false, true]) {
        backend.alerts.add({
          'id': cancelled ? 6 : 5,
          'type': cancelled ? 'CANCELLED' : 'UPDATED',
          'message': cancelled ? 'Match annulé' : 'Rendez-vous à 19h',
          'createdAt': '2026-12-04T15:30:00',
          'read': false,
        });
      }
      await tester.pump(const Duration(seconds: 30));
      await tester.pumpAndSettle();
      expect(
        find.descendant(
          of: find.byTooltip('Notifications'),
          matching: find.text('4'),
        ),
        findsOneWidget,
      );
      await tester.tap(find.byTooltip('Notifications'));
      await tester.pumpAndSettle();
      expect(find.text('2 nouveaux messages'), findsOneWidget);
      expect(find.text('Rendez-vous à 19h'), findsOneWidget);
      expect(find.text('Rencontre annulée'), findsOneWidget);
      expect(backend.unreadMessages, 2);
      await tester.tap(find.text('Marquer comme lue').first);
      await tester.pumpAndSettle();
      expect(find.text('Marquer comme lue'), findsOneWidget);
      await tester.tap(find.text('Marquer toutes les alertes comme lues'));
      await tester.pumpAndSettle();
      expect(find.text('Marquer comme lue'), findsNothing);
      expect(backend.unreadMessages, 2);
      await tester.tap(find.text('2 nouveaux messages'));
      await tester.pumpAndSettle();
      expect(find.text('Bonjour à tous'), findsOneWidget);
      expect(backend.unreadMessages, 0);
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(find.byTooltip('Notifications'), findsOneWidget);
      expect(find.text('2 nouveaux messages'), findsNothing);
      await tester.tap(find.byTooltip('Notifications'));
      await tester.pumpAndSettle();
      expect(find.text('Messages non lus'), findsNothing);
      expect(find.text('Rencontre annulée'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  test('la salutation dépend de l’heure locale et du pseudo disponible', () {
    for (final hour in [0, 4, 18, 23]) {
      expect(greeting(hour), 'Bonsoir !');
    }
    for (final hour in [5, 12, 17]) {
      expect(greeting(hour, '  Amel '), 'Bonjour Amel !');
    }
    expect(greeting(9, '  '), 'Bonjour !');
    expect(greeting(21, 'user@example.org'), 'Bonsoir !');
  });

  testWidgets('sans session, l\'app s\'ouvre sur la connexion', (tester) async {
    await startApp(tester);

    expect(
      find.textContaining(
        RegExp(r'^(Bonjour|Bonsoir) ! Content de te revoir\.$'),
      ),
      findsOneWidget,
    );
    expect(find.text('Connexion'), findsOneWidget);
    expect(find.text('Se connecter'), findsOneWidget);
  });

  testWidgets(
    'rouvrir /events ne laisse aucun écran de chargement sous la liste',
    (tester) async {
      final platform = tester.binding.platformDispatcher;
      platform.defaultRouteNameTestValue = AppRoutes.events;
      addTearDown(platform.clearDefaultRouteNameTestValue);

      await startApp(tester, savedToken: 'jwt-ok');

      final title = find.text('On joue ?');
      expect(title, findsOneWidget);
      expect(Navigator.of(tester.element(title)).canPop(), isFalse);
      expect(
        backend.requests.where((r) => r.url.path == '/api/events'),
        hasLength(1),
      );
    },
  );

  testWidgets('rouvrir /events sans session reste sur la connexion', (
    tester,
  ) async {
    final platform = tester.binding.platformDispatcher;
    platform.defaultRouteNameTestValue = AppRoutes.events;
    addTearDown(platform.clearDefaultRouteNameTestValue);

    await startApp(tester);

    expect(find.text('Connexion'), findsOneWidget);
    expect(backend.requests.where((r) => r.url.path == '/api/events'), isEmpty);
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
    expect(find.textContaining(' demo !'), findsOneWidget);
    expect(find.text('2 événements'), findsOneWidget);
    expect(find.text('Foot à 5'), findsOneWidget);
    expect(find.text('8 places restantes'), findsOneWidget);
    expect(find.text('Inscrit'), findsOneWidget);
    await tester.drag(find.byType(ListView), const Offset(0, -340));
    await tester.pumpAndSettle();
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

    await tester.tap(find.byTooltip('Mon compte'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Mon profil'));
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
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.textContaining(' samir !'), findsOneWidget);
    expect(find.textContaining(' demo !'), findsNothing);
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
    expect(find.textContaining(' demo !'), findsOneWidget);
    expect(find.text('Foot à 5'), findsOneWidget);
  });

  testWidgets('le profil indisponible ne bloque pas les rencontres', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(320, 640);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await startApp(tester, savedToken: 'jwt-ok', profileUnavailable: true);

    expect(
      find.textContaining(RegExp(r'^(Bonjour|Bonsoir) !$')),
      findsOneWidget,
    );
    expect(find.text('Foot à 5'), findsOneWidget);
  });

  testWidgets(
    'inscription par lien sur téléphone, sans connexion automatique',
    (tester) async {
      await startApp(tester);
      backend.linkNeeded = true;
      await tester.tap(find.byKey(const Key('login-register')));
      await tester.pumpAndSettle();
      await tester.enterText(
        find.byKey(const Key('register-login')),
        'nouveau',
      );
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

      expect(find.byKey(const Key('signup-code')), findsNothing);
      expect(find.textContaining('Continuer'), findsOneWidget);
      await press(tester, find.byKey(const Key('signup-back-to-login')));
      expect(find.text('Connexion'), findsOneWidget);
      expect(
        backend.requests.where((r) => r.url.path == '/api/auth/login'),
        isEmpty,
      );
    },
  );

  testWidgets('inscription en attente du code, sans connexion automatique', (
    tester,
  ) async {
    await startApp(tester);
    backend.codeNeeded = true;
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

    await tester.enterText(find.byKey(const Key('signup-code')), '123456');
    await press(tester, find.byKey(const Key('signup-verify')));
    expect(find.text('Code incorrect'), findsOneWidget);
    await tester.enterText(find.byKey(const Key('signup-code')), '000123');
    await press(tester, find.byKey(const Key('signup-verify')));
    expect(find.text('Connexion'), findsOneWidget);
    expect(
      backend.requests.where((r) => r.url.path == '/api/auth/login'),
      isEmpty,
    );
  });
  testWidgets('préférences de profil et conservation des autres réglages', (
    tester,
  ) async {
    await startApp(tester, savedToken: 'jwt-ok');
    await press(tester, find.byTooltip('Mon compte'));
    await tester.pumpAndSettle();
    await press(tester, find.text('Mon profil'));
    await press(tester, find.text('Profil sportif'));
    await press(tester, find.text('Messages'));
    await press(tester, find.text('Enregistrer mes préférences'));
    final data = jsonDecode(
      backend.requests
          .lastWhere((r) => r.method == 'PUT' && r.url.path == '/api/settings')
          .body,
    );
    expect(data['messages'], false);
    expect(data['city'], 'Tunis');
    expect(data['days'], [2]);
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

    expect(find.text('Basket 3x3'), findsOneWidget);
    expect(find.text('Foot à 5'), findsNothing);
    final basket = find.widgetWithText(ChoiceChip, 'Basketball');
    await tester.ensureVisible(basket);
    await tester.pumpAndSettle();
    await tester.tap(basket);
    await tester.pumpAndSettle();
    expect(find.text('Aucun événement à venir pour ce sport.'), findsOneWidget);
    await tester.tap(find.text('Voir tous les sports'));
    await tester.pumpAndSettle();
    expect(find.text('2 événements'), findsOneWidget);
  });

  testWidgets('favoris privés et recherche multi-termes', (tester) async {
    await startApp(tester, savedToken: 'jwt-ok');
    await press(tester, find.byTooltip('Ajouter aux favoris').first);
    expect(find.byTooltip('Retirer des favoris'), findsOneWidget);
    await tester.drag(find.byType(ListView), const Offset(0, 980));
    await tester.pumpAndSettle();
    await press(tester, find.text('Favoris'));
    expect(find.text('Basket 3x3'), findsNothing);
    expect(find.text('Foot à 5'), findsOneWidget);
    await press(tester, find.byTooltip('Filtrer par date et lieu'));
    await tester.enterText(find.byType(TextField), 'FOOT stade');
    await press(tester, find.text('Rechercher'));
    expect(find.text('Foot à 5'), findsOneWidget);
    await press(tester, find.byTooltip('Retirer des favoris'));
    expect(find.text('Aucune rencontre pour ces filtres.'), findsOneWidget);
  });

  testWidgets('filtrer par lieu et réinitialiser', (tester) async {
    await startApp(tester, savedToken: 'jwt-ok');
    await tester.tap(find.byTooltip('Filtrer par date et lieu'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), 'Lac 2');
    await tester.tap(find.text('Rechercher'));
    await tester.pumpAndSettle();
    // Au retour du dialogue, la cloche interroge aussi ses compteurs.
    Uri lastSearch() => backend.requests
        .lastWhere((request) => request.url.path == '/api/events')
        .url;
    // Les termes libres sont cherchés dans la liste, au-delà du seul lieu.
    expect(lastSearch().queryParameters.containsKey('location'), isFalse);
    expect(find.text('Aucune rencontre pour ces filtres.'), findsOneWidget);
    await tester.tap(find.text('Effacer les filtres'));
    await tester.pumpAndSettle();
    expect(lastSearch().hasQuery, isFalse);
    expect(find.text('Foot à 5'), findsOneWidget);
  });

  testWidgets('le chat reste masqué sur une rencontre non rejointe', (
    tester,
  ) async {
    await startApp(tester, savedToken: 'jwt-ok');
    expect(find.text('Chat'), findsOneWidget);
    await press(tester, find.widgetWithText(ChoiceChip, 'Basketball'));
    expect(find.text('Chat'), findsNothing);
    await press(tester, find.byTooltip('Détails de la rencontre'));
    expect(find.text('Participants'), findsOneWidget);
    expect(find.text('Ouvrir le chat'), findsNothing);
  });

  testWidgets('l’organisateur accède au chat sans inscription', (tester) async {
    await startApp(tester, savedToken: 'jwt-ok');
    backend.events.last['organizer'] = {'id': 1, 'login': 'demo'};
    await press(tester, find.widgetWithText(ChoiceChip, 'Basketball'));
    expect(find.text('Chat'), findsOneWidget);
    await press(tester, find.byTooltip('Détails de la rencontre').first);
    expect(find.text('Ouvrir le chat'), findsOneWidget);
  });

  testWidgets('le chat reçoit les nouveaux messages sans perdre le brouillon', (
    tester,
  ) async {
    await startApp(tester, savedToken: 'jwt-ok');
    await press(tester, find.widgetWithText(OutlinedButton, 'Chat').first);
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(const Key('chat-message')), 'J’arrive');
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pump();
    backend.messages.add({
      'id': 22,
      'content': 'On se retrouve à l’entrée',
      'sentAt': '2026-12-05T18:05:12',
      'author': {'id': 2, 'login': 'sami'},
    });
    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();
    expect(find.text('On se retrouve à l’entrée'), findsOneWidget);
    expect(find.text('J’arrive'), findsOneWidget);
    expect(find.byType(ClipOval), findsWidgets);
    final faces = find.byWidgetPredicate(
      (w) => w is Image && w.image is MemoryImage,
    );
    expect(faces, findsOneWidget);
    await press(tester, faces);
    expect(faces, findsNWidgets(2));
    expect(find.text('Disponible le soir'), findsOneWidget);
    await press(tester, find.text('Fermer'));
    backend.hidePlayer = true;
    await press(tester, find.text('sami').last);
    expect(find.textContaining('Fiche indisponible'), findsOneWidget);
    await press(tester, find.text('Fermer'));
    expect(faces, findsNothing);
    expect(find.text('J’arrive'), findsOneWidget);
  });

  testWidgets('Match express en petit écran garde les amis ensemble', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(340, 780);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await startApp(tester, savedToken: 'jwt-ok');
    await press(tester, find.text('Jouer ce soir'));
    await press(tester, find.byTooltip('Augmenter Nous sommes (moi inclus)'));
    await press(tester, find.text('Rejoindre à 2'));
    expect(find.text('Confirmer'), findsOneWidget);
    await press(tester, find.text('Retour'));
    await press(tester, find.byTooltip('Augmenter Nous sommes (moi inclus)'));
    expect(find.textContaining('Aucune partie compatible'), findsOneWidget);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
  });

  testWidgets('ouvrir le chat et envoyer un message', (tester) async {
    await startApp(tester, savedToken: 'jwt-ok');

    await press(tester, find.widgetWithText(OutlinedButton, 'Chat').first);
    await tester.pumpAndSettle();

    expect(find.text('Foot à 5'), findsOneWidget);
    expect(find.text('Bonjour à tous'), findsOneWidget);
    expect(find.text('Vous'), findsOneWidget);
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
    await tester.drag(find.byType(ListView), const Offset(0, -320));
    await tester.pumpAndSettle();
    final full = find.widgetWithText(FilledButton, 'Rejoindre');
    expect(tester.widget<FilledButton>(full).onPressed, isNull);
    await tester.ensureVisible(find.text('Quitter'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Quitter'));
    await tester.pumpAndSettle();
    expect(find.text('9 places restantes'), findsOneWidget);
    expect(find.text('Chat'), findsNothing);
    await tester.tap(find.text('Rejoindre').first);
    await tester.pumpAndSettle();
    expect(find.text('8 places restantes'), findsOneWidget);
    expect(find.text('Quitter'), findsOneWidget);
    expect(find.text('Chat'), findsOneWidget);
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

    await tester.tap(find.byTooltip('Mon compte'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Déconnexion'));
    await tester.pumpAndSettle();

    expect(find.text('Connexion'), findsOneWidget);
    expect(find.textContaining(' demo !'), findsNothing);
    expect(
      find.textContaining(
        RegExp(r'^(Bonjour|Bonsoir) ! Content de te revoir\.$'),
      ),
      findsOneWidget,
    );
  });
  void phone(WidgetTester tester) {
    tester.view.physicalSize = const Size(340, 700);
    tester.view.devicePixelRatio = 1;
    tester.platformDispatcher.textScaleFactorTestValue = 1.25;
    addTearDown(() {
      tester.view.resetPhysicalSize();
      tester.view.resetDevicePixelRatio();
      tester.platformDispatcher.clearTextScaleFactorTestValue();
    });
  }

  testWidgets('petit écran : accueil public, sport et retour à la connexion', (
    tester,
  ) async {
    phone(tester);
    await startApp(tester);
    await press(tester, find.text('Accueil'));
    expect(find.text('Trouve ton sport.'), findsOneWidget);
    expect(
      find.textContaining(RegExp(r'^(Bonjour|Bonsoir) ! Seul ou entre amis')),
      findsOneWidget,
    );
    expect(find.text('Une rencontre publique'), findsOneWidget);
    expect(backend.requests.last.headers['Authorization'], isNull);
    await press(tester, find.text('Basket'));
    expect(backend.requests.last.url.queryParameters['sport'], 'Basketball');
    expect(
      find.textContaining('Aucune rencontre prévue pour ce sport'),
      findsOneWidget,
    );
    await press(tester, find.text('Tous les sports'));
    expect(find.text('Une rencontre publique'), findsOneWidget);
    await press(tester, find.text('Connexion'));
    await press(tester, find.byKey(const Key('login-register')));
    expect(find.text('Inscription'), findsOneWidget);
    await press(tester, find.byKey(const Key('register-back-login')));
    expect(find.text('Connexion'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'petit écran : détail, historique, profil, filtres et calendrier en français',
    (tester) async {
      phone(tester);
      await startApp(tester, savedToken: 'jwt-ok');
      await tester.drag(find.byType(ListView), const Offset(0, -370));
      await tester.pumpAndSettle();
      await press(tester, find.byTooltip('Détails de la rencontre').first);
      expect(find.text('Organisateur'), findsOneWidget);
      expect(find.text('sami'), findsOneWidget);
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      await press(tester, find.byTooltip('Historique et statistiques'));
      await tester.scrollUntilVisible(find.text('décembre 2026'), 120);
      expect(find.text('décembre 2026'), findsOneWidget);
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      await press(tester, find.byTooltip('Mon compte'));
      await tester.pumpAndSettle();
      await press(tester, find.text('Mon profil'));
      expect(find.text('Mon compte'), findsOneWidget);
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      await tester.drag(find.byType(ListView), const Offset(0, 800));
      await tester.pumpAndSettle();
      await press(tester, find.byTooltip('Filtrer par date et lieu'));
      await press(tester, find.text('Choisir une date'));
      expect(find.text('Choisir'), findsOneWidget);
      expect(
        Localizations.localeOf(tester.element(find.text('Choisir')))
            .languageCode,
        'fr',
      );
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'assistant : contexte, inscription explicite, statistiques et isolation après déconnexion',
    (tester) async {
      await startApp(tester, savedToken: 'jwt-ok');
      await press(tester, find.byTooltip('Assistant iSport'));
      await press(tester, find.text('Trouver une rencontre'));
      expect(find.text('Session de test'), findsOneWidget);
      expect(backend.requests.last.headers['Authorization'], 'Bearer jwt-ok');
      expect(
        backend.requests.where((r) => r.url.path.endsWith('/join')),
        isEmpty,
      );
      await press(
        tester,
        find.descendant(
          of: find.byType(BottomSheet),
          matching: find.text('Rejoindre'),
        ),
      );
      expect(
        backend.requests.where((r) => r.url.path.endsWith('/join')),
        hasLength(1),
      );
      await press(tester, find.text('Mon activité'));
      final data = jsonDecode(backend.requests.last.body) as Map;
      expect(data['context']['topic'], 'EVENTS');
      expect(data['previous'], contains('Trouver une rencontre'));
      expect(find.text('J’organise'), findsOneWidget);
      expect(find.text('Mes inscriptions'), findsOneWidget);
      await press(tester, find.byTooltip('Fermer l’assistant'));
      await press(tester, find.byTooltip('Mon compte'));
      await tester.pumpAndSettle();
      await press(tester, find.text('Déconnexion'));
      await tester.enterText(
        find.byKey(const Key('login-email')),
        'autre@example.test',
      );
      await tester.enterText(
        find.byKey(const Key('login-password')),
        'motdepasse1',
      );
      await press(tester, find.byKey(const Key('login-submit')));
      await press(tester, find.byTooltip('Assistant iSport'));
      expect(find.text('Mes inscriptions'), findsNothing);
      expect(find.text('Session de test'), findsNothing);
    },
  );
}
