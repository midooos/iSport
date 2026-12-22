import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:isport_mobile/api/api_client.dart';
import 'package:isport_mobile/api/token_storage.dart';
import 'package:isport_mobile/services/activity_service.dart';
import 'package:isport_mobile/services/auth_service.dart';
import 'package:isport_mobile/services/event_service.dart';
import 'package:isport_mobile/services/profile_service.dart';

http.Response jsonResponse(Object body, int status) => http.Response.bytes(
  utf8.encode(jsonEncode(body)),
  status,
  headers: {'content-type': 'application/json; charset=utf-8'},
);

const eventJson = {
  'id': 12,
  'title': 'Foot à 5',
  'sport': 'Football',
  'date': '2026-12-05',
  'time': '18:00',
  'location': 'Complexe du Lac 2, Tunis',
  'maxParticipants': 10,
  'participantsCount': 7,
  'status': 'OUVERT',
  'organizer': {'id': 3, 'login': 'sami'},
  'joined': true,
};

const messageJson = {
  'id': 21,
  'content': 'Bonjour à tous',
  'sentAt': '2026-12-05T18:04:12',
  'author': {'id': 3, 'login': 'sami'},
};

class FailingSecureStorage extends FlutterSecureStorage {
  const FailingSecureStorage();

  @override
  Future<void> write({
    required String key,
    required String? value,
    AppleOptions? iOptions,
    AndroidOptions? aOptions,
    LinuxOptions? lOptions,
    WebOptions? webOptions,
    AppleOptions? mOptions,
    WindowsOptions? wOptions,
  }) async {
    throw Exception('write failed');
  }
}

void main() {
  late TokenStorage storage;

  setUp(() {
    FlutterSecureStorage.setMockInitialValues({});
    storage = TokenStorage();
  });

  ApiClient clientWith(MockClientHandler handler) => ApiClient(
    baseUrl: 'http://api.test',
    tokenStorage: storage,
    httpClient: MockClient(handler),
  );

  test(
    'la connexion garde le token et les appels suivants l\'envoient',
    () async {
      final requests = <http.Request>[];
      final api = clientWith((request) async {
        requests.add(request);
        if (request.url.path == '/api/auth/login') {
          return jsonResponse({
            'token': 'jwt-123',
            'user': {'id': 3, 'login': 'sami', 'email': 'sami@isport.com'},
          }, 200);
        }
        return jsonResponse([eventJson], 200);
      });

      final user = await AuthService(api)
          .login(' sami@isport.com ', 'motdepasse1');
      expect(user.login, 'sami');
      expect(await storage.read(), 'jwt-123');
      expect(jsonDecode(requests.first.body), {
        'email': 'sami@isport.com',
        'password': 'motdepasse1',
      });
      expect(requests.first.headers.containsKey('Authorization'), isFalse);

      await EventService(api).fetchUpcoming();
      expect(requests.last.headers['Authorization'], 'Bearer jwt-123');
    },
  );

  test(
    'l\'inscription envoie les champs attendus sans garder de token',
    () async {
      final requests = <http.Request>[];
      final api = clientWith((request) async {
        requests.add(request);
        return jsonResponse({
          'id': 4,
          'login': 'nouveau',
          'email': 'nouveau@isport.com',
        }, 201);
      });

      final user = await AuthService(api).register(
        login: ' nouveau ',
        email: ' nouveau@isport.com ',
        password: 'motdepasse1',
        confirmPassword: 'motdepasse1',
      );

      expect(user.id, 4);
      expect(user.login, 'nouveau');
      expect(jsonDecode(requests.single.body), {
        'login': 'nouveau',
        'email': 'nouveau@isport.com',
        'password': 'motdepasse1',
        'confirmPassword': 'motdepasse1',
      });
      expect(await storage.read(), isNull);
    },
  );

  test('la liste lit l\'objet événement du contrat d\'API', () async {
    final api = clientWith((_) async => jsonResponse([eventJson], 200));

    final events = await EventService(api).fetchUpcoming();

    expect(events, hasLength(1));
    final event = events.single;
    expect(event.id, 12);
    expect(event.title, 'Foot à 5');
    expect(event.startsAt, DateTime(2026, 12, 5, 18, 0));
    expect(event.location, 'Complexe du Lac 2, Tunis');
    expect(event.remainingPlaces, 3);
    expect(event.isFull, isFalse);
    expect(event.joined, isTrue);
    expect(event.organizerLogin, 'sami');
  });

  test('le profil est lu puis modifié avec les bons champs', () async {
    final requests = <http.Request>[];
    final api = clientWith((request) async {
      requests.add(request);
      if (request.method == 'GET') {
        return jsonResponse({
          'id': 3,
          'login': 'sami',
          'email': 'sami@isport.com',
        }, 200);
      }
      return jsonResponse({
        'id': 3,
        'login': 'samir',
        'email': 'samir@isport.com',
      }, 200);
    });
    final service = ProfileService(api);

    final profile = await service.fetch();
    final updated = await service.update(
      login: ' samir ',
      email: ' samir@isport.com ',
    );

    expect(profile.login, 'sami');
    expect(updated.login, 'samir');
    expect(requests.map((request) => request.method), ['GET', 'PUT']);
    expect(requests.last.url.path, '/api/users/me');
    expect(jsonDecode(requests.last.body), {
      'login': 'samir',
      'email': 'samir@isport.com',
    });
  });

  test(
    'le filtre par sport est envoyé en paramètre, et absent sinon',
    () async {
      final urls = <Uri>[];
      final api = clientWith((request) async {
        urls.add(request.url);
        return jsonResponse([], 200);
      });

      await EventService(api).fetchUpcoming(sport: 'Volley-ball');
      await EventService(api).fetchUpcoming(sport: '');

      expect(urls[0].path, '/api/events');
      expect(urls[0].queryParameters, {'sport': 'Volley-ball'});
      expect(urls[1].hasQuery, isFalse);
    },
  );

  test(
    'recherche combinée même quand le serveur ignore la date et le lieu',
    () async {
      final service = EventService(
        clientWith((request) async {
          expect(request.url.queryParameters, {
            'sport': 'Football',
            'date': '2026-12-05',
            'location': 'LAC 2',
          });
          return jsonResponse([
            eventJson,
            {...eventJson, 'id': 13, 'date': '2026-12-06'},
            {...eventJson, 'id': 14, 'location': 'Stade municipal'},
          ], 200);
        }),
      );
      final results = await service.fetchUpcoming(
        sport: 'Football',
        location: ' LAC 2 ',
        date: DateTime(2026, 12, 5),
      );
      expect(results.single.id, 12);
    },
  );

  test(
    'rejoindre et quitter utilisent le JWT et la réponse du serveur',
    () async {
      await storage.save('jwt-test');
      final paths = <String>[];
      final service = EventService(
        clientWith((request) async {
          paths.add(request.url.path);
          expect(request.method, 'POST');
          expect(request.headers['Authorization'], 'Bearer jwt-test');
          expect(request.body, isEmpty);
          return jsonResponse({
            ...eventJson,
            'joined': request.url.path.endsWith('/join'),
          }, 200);
        }),
      );

      expect((await service.join(12)).joined, isTrue);
      expect((await service.leave(12)).joined, isFalse);
      expect(paths, ['/api/events/12/join', '/api/events/12/leave']);
    },
  );

  test('le chat lit les messages et publie un nouveau message', () async {
    final paths = <String>[];
    final service = EventService(
      clientWith((request) async {
        paths.add(request.url.path);
        if (request.method == 'GET') {
          return jsonResponse([messageJson], 200);
        }
        expect(jsonDecode(request.body), {'content': 'Nouvelle question'});
        return jsonResponse({
          ...messageJson,
          'id': 22,
          'content': 'Nouvelle question',
        }, 201);
      }),
    );

    final messages = await service.fetchMessages(12);
    final sent = await service.postMessage(12, ' Nouvelle question ');

    expect(messages.single.content, 'Bonjour à tous');
    expect(messages.single.authorLogin, 'sami');
    expect(sent.id, 22);
    expect(sent.content, 'Nouvelle question');
    expect(paths, ['/api/events/12/messages', '/api/events/12/messages']);
  });

  test('historique et statistiques utilisent les routes dédiées', () async {
    final paths = <String>[];
    final service = ActivityService(
      clientWith((request) async {
        paths.add(request.url.path);
        if (request.url.path == '/api/events/history') {
          return jsonResponse([eventJson], 200);
        }
        return jsonResponse({
          'joined': 3,
          'completed': 2,
          'created': 1,
          'bySport': {'football': 2, 'padel': 1},
          'byMonth': {'2026-12': 3},
        }, 200);
      }),
    );

    final history = await service.fetchHistory();
    final analytics = await service.fetchAnalytics();

    expect(history.single.title, 'Foot à 5');
    expect(analytics.joined, 3);
    expect(analytics.completed, 2);
    expect(analytics.created, 1);
    expect(analytics.bySport['football'], 2);
    expect(paths, ['/api/events/history', '/api/assistant/analytics']);
  });

  test('une erreur du back donne son message', () async {
    final api = clientWith(
      (_) async =>
          jsonResponse({'message': 'Email ou mot de passe incorrect'}, 401),
    );

    expect(
      () => AuthService(api).login('a@b.c', 'mauvais'),
      throwsA(
        isA<ApiException>()
            .having((e) => e.status, 'status', 401)
            .having((e) => e.isUnauthorized, 'isUnauthorized', isTrue)
            .having(
              (e) => e.message,
              'message',
              'Email ou mot de passe incorrect',
            ),
      ),
    );
  });

  test('une erreur sans message donne un message par défaut', () async {
    final api = clientWith((_) async => http.Response('oups', 503));

    expect(
      () => EventService(api).fetchUpcoming(),
      throwsA(
        isA<ApiException>()
            .having((e) => e.status, 'status', 503)
            .having((e) => e.message, 'message', contains('indisponible')),
      ),
    );
  });

  test('serveur injoignable donne un message clair', () async {
    final api = clientWith(
      (_) async => throw http.ClientException('Connection refused'),
    );

    expect(
      () => EventService(api).fetchUpcoming(),
      throwsA(
        isA<ApiException>()
            .having((e) => e.status, 'status', isNull)
            .having(
              (e) => e.message,
              'message',
              contains('Impossible de joindre le serveur'),
            ),
      ),
    );
  });

  test('la déconnexion efface le token', () async {
    await storage.save('jwt-123');
    final api = clientWith((_) async => jsonResponse([], 200));
    final auth = AuthService(api);

    expect(await auth.hasSession(), isTrue);
    await auth.logout();
    expect(await auth.hasSession(), isFalse);
    expect(
      await const FlutterSecureStorage().read(key: 'isport_token'),
      isNull,
    );
  });

  test('un échec d\'écriture ne garde pas le token en cache', () async {
    final failingStorage = TokenStorage(
      secureStorage: const FailingSecureStorage(),
    );

    await expectLater(failingStorage.save('jwt-failed'), throwsException);
    expect(await failingStorage.read(), isNull);
  });
}
