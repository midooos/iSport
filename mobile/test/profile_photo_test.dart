import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:image_picker/image_picker.dart';
import 'package:isport_mobile/api/api_client.dart';
import 'package:isport_mobile/api/token_storage.dart';
import 'package:isport_mobile/services/profile_service.dart';
import 'package:isport_mobile/widgets/profile_photo.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  final png = base64Decode(
    'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=',
  );
  late TokenStorage storage;
  setUp(() async {
    FlutterSecureStorage.setMockInitialValues({});
    storage = TokenStorage();
    await storage.save('test-session');
  });

  ProfileService service(MockClientHandler handler) => ProfileService(
    ApiClient(
      baseUrl: 'https://example.test',
      tokenStorage: storage,
      httpClient: MockClient(handler),
    ),
  );
  http.Response image() =>
      http.Response.bytes(png, 200, headers: {'content-type': 'image/png'});

  test(
    'la photo du compte utilise le contrat multipart puis se supprime',
    () async {
      final methods = <String>[];
      final api = service((request) async {
        expect(request.url.path, '/api/users/me/photo');
        expect(request.headers['Authorization'], 'Bearer test-session');
        methods.add(request.method);
        if (request.method == 'PUT') {
          expect(
            request.headers['content-type'],
            startsWith('multipart/form-data; boundary='),
          );
          final body = latin1.decode(request.bodyBytes);
          expect(body, contains('name="photo"'));
          expect(body, contains(latin1.decode(png)));
          return image();
        }
        if (request.method == 'GET' && methods.length == 3) return image();
        return http.Response('', 204);
      });
      expect(await api.fetchPhoto(), isNull);
      expect(await api.savePhoto(png), png);
      expect(await api.fetchPhoto(), png);
      await api.deletePhoto();
      expect(await api.fetchPhoto(), isNull);
      expect(methods, ['GET', 'PUT', 'GET', 'DELETE', 'GET']);
    },
  );

  test('un fichier vide ou trop lourd ne quitte pas le téléphone', () async {
    final api = service((_) async => fail('Envoi inattendu'));
    for (final size in [0, ProfileService.photoLimit + 1]) {
      await expectLater(
        api.savePhoto(Uint8List(size)),
        throwsA(isA<ApiException>()),
      );
    }
  });

  test('une réponse HTML ne devient jamais une photo', () async {
    final api = service((_) async => http.Response('<html/>', 200));
    await expectLater(api.fetchPhoto(), throwsA(isA<ApiException>()));
  });

  testWidgets('ajout, annulation, refus et suppression dans Mon compte', (
    tester,
  ) async {
    final methods = <String>[];
    final api = service((request) async {
      methods.add(request.method);
      if (request.method == 'PUT') {
        if (methods.length == 3) {
          return http.Response('{"message":"Photo invalide"}', 400);
        }
        return image();
      }
      return http.Response('', 204);
    });
    XFile? choice;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: SizedBox(
            width: 300,
            child: ProfilePhoto(
              login: 'alice',
              service: api,
              onUnauthorized: () async => fail('Session valide'),
              pickPhoto: () async => choice,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('A'), findsOneWidget);
    choice = XFile.fromData(png, name: 'photo.png');
    await tester.tap(find.byTooltip('Ajouter une photo'));
    await tester.pumpAndSettle();
    expect(find.byTooltip('Changer la photo'), findsOneWidget);
    choice = null;
    await tester.tap(find.byTooltip('Changer la photo'));
    await tester.pumpAndSettle();
    expect(methods, ['GET', 'PUT']);
    choice = XFile.fromData(Uint8List.fromList([1, 2]), name: 'incorrect.png');
    await tester.tap(find.byTooltip('Changer la photo'));
    await tester.pumpAndSettle();
    expect(find.text('Photo invalide'), findsOneWidget);
    expect(
      tester
          .widget<CircleAvatar>(find.byType(CircleAvatar).first)
          .backgroundImage,
      isA<MemoryImage>(),
    );
    await tester.tap(find.byTooltip('Supprimer la photo'));
    await tester.pumpAndSettle();
    expect(find.text('A'), findsOneWidget);
    expect(methods, ['GET', 'PUT', 'PUT', 'DELETE']);
  });

  testWidgets(
    'une session expirée pendant le chargement déclenche la reconnexion',
    (tester) async {
      var expired = false;
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: ProfilePhoto(
              login: 'alice',
              service: service((_) async => http.Response('', 401)),
              onUnauthorized: () async {
                expired = true;
              },
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(expired, isTrue);
    },
  );
}
