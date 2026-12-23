import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:isport_mobile/api/api_client.dart';
import 'package:isport_mobile/api/token_storage.dart';
import 'package:isport_mobile/app.dart';
import 'package:isport_mobile/config.dart';
import 'package:isport_mobile/main.dart' as app;
import 'package:isport_mobile/services/activity_service.dart';
import 'package:isport_mobile/services/auth_service.dart';
import 'package:isport_mobile/services/event_service.dart';
import 'package:isport_mobile/services/profile_service.dart';
import 'package:material_ui/material_ui.dart';

/// À exécuter sur une instance Spring dev jetable, avec les données de DevDataLoader.
void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('KAN-106 et KAN-110 : de la connexion au chat de la rencontre', (
    tester,
  ) async {
    final uri = Uri.parse(apiBaseUrl);
    expect(uri.host, isIn(['10.0.2.2', '127.0.0.1', 'localhost']));

    // Les requêtes HTTP et le stockage sécurisé se terminent hors du cycle
    // de rendu. Attendre le résultat attendu, y compris sans animation.
    Future<void> waitFor(Finder finder) async {
      final deadline = DateTime.now().add(const Duration(seconds: 20));
      while (finder.evaluate().isEmpty && DateTime.now().isBefore(deadline)) {
        await tester.pump(const Duration(milliseconds: 100));
      }
      expect(finder, findsOneWidget);
      await tester.pumpAndSettle();
    }

    Future<void> tap(Finder finder) async {
      await tester.ensureVisible(finder);
      await tester.pumpAndSettle();
      await tester.tap(finder);
      await tester.pump();
    }

    Future<void> reopen() async {
      // Recréer l'arbre et les services pour relire le jeton depuis le
      // stockage de l'appareil, sans réutiliser le cache en mémoire.
      await tester.pumpWidget(const SizedBox.shrink());
      app.main();
      await tester.pump();
    }

    Future<void> fill(String key, String value) async {
      final field = find.byKey(Key(key));
      await tap(field);
      await tester.enterText(field, value);
    }

    tester.testTextInput.register();
    addTearDown(tester.testTextInput.unregister);
    app.main();
    final email = find.byKey(const Key('login-email'));
    final password = find.byKey(const Key('login-password'));
    final submit = find.byKey(const Key('login-submit'));
    await waitFor(email);
    final login = 'test${DateTime.now().microsecondsSinceEpoch}';
    await tap(find.byKey(const Key('login-register')));
    await waitFor(find.byKey(const Key('register-login')));
    await fill('register-login', login);
    await fill('register-email', '$login@example.test');
    await fill('register-password', 'Sport106test');
    await fill('register-confirm-password', 'Sport106test');
    await tap(find.byKey(const Key('register-submit')));
    await waitFor(find.text('Compte créé. Connecte-toi pour continuer.'));
    expect(find.byKey(const Key('register-password')), findsNothing);

    await tester.enterText(email, 'demo@isport.com');
    await tester.enterText(password, 'incorrect');
    await tap(submit);
    await waitFor(find.text('Email ou mot de passe incorrect.'));
    expect(find.text('Foot à 5'), findsNothing);

    await tap(password);
    await tester.enterText(password, 'motdepasse1');
    await tap(submit);
    await waitFor(find.text('Foot à 5'));
    expect(find.text('6 événements'), findsOneWidget);
    expect(find.text('Inscrit'), findsOneWidget);
    expect(find.text("Match d'hier"), findsNothing);
    final nav = Navigator.of(tester.element(find.text('Foot à 5')));
    expect(nav.canPop(), isFalse);
    await nav.maybePop();
    await tester.pumpAndSettle();
    expect(email, findsNothing);
    expect(find.text('Foot à 5'), findsOneWidget);
    await reopen();
    await waitFor(find.text('Foot à 5'));
    expect(email, findsNothing);

    await tap(find.byTooltip('Filtrer par date et lieu'));
    await waitFor(find.text('Date et lieu'));
    await tester.enterText(find.byType(TextField), 'LieuSansResultat106');
    await tap(find.text('Rechercher'));
    await waitFor(find.text('Aucune rencontre pour ces filtres.'));
    await tap(find.text('Effacer les filtres'));
    await waitFor(find.text('Foot à 5'));

    await tap(find.widgetWithText(ChoiceChip, 'Basketball'));
    await waitFor(find.text('1 événement · Basketball'));
    await tap(find.byTooltip('Filtrer par date et lieu'));
    await waitFor(find.text('Date et lieu'));
    await tester.enterText(find.byType(TextField), '  BELVÉDÈRE  ');
    await tap(find.text('Rechercher'));
    await waitFor(find.text('1 événement · Basketball · BELVÉDÈRE'));
    expect(find.text('Basket 3x3'), findsOneWidget);
    expect(find.text('Foot à 5'), findsNothing);

    await tap(find.text('Rejoindre'));
    await waitFor(find.text('Inscrit'));
    expect(find.text('5 places restantes'), findsOneWidget);
    await tap(find.text('Chat'));
    final input = find.byKey(const Key('chat-message'));
    await waitFor(input);
    final message =
        'Rendez-vous au parc ${DateTime.now().microsecondsSinceEpoch}';
    await tester.enterText(input, message);
    await tap(find.byKey(const Key('chat-send')));
    final bubble = find.descendant(
      of: find.byType(ListView),
      matching: find.text(message),
    );
    await waitFor(bubble);
    expect(tester.widget<TextField>(input).controller!.text, isEmpty);
    await tester.pageBack();
    await tester.pumpAndSettle();
    await tap(find.text('Chat'));
    await waitFor(bubble);
    await tester.pageBack();
    await tester.pumpAndSettle();

    await tap(find.text('Quitter'));
    await waitFor(find.text('Rejoindre'));
    expect(find.text('6 places restantes'), findsOneWidget);
    await tap(find.byTooltip('Se déconnecter'));
    await waitFor(email);
    expect(find.text('Basket 3x3'), findsNothing);
    await reopen();
    await waitFor(email);
    expect(find.text('Foot à 5'), findsNothing);
  });

  testWidgets('KAN-106 : distinguer une liste vide d’une API arrêtée', (
    tester,
  ) async {
    // Réponses contrôlées sur l'appareil, sans arrêter le serveur de l'équipe.
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    final url = 'http://127.0.0.1:${server.port}';
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      request.response.headers.contentType = ContentType.json;
      request.response.write('[]');
      await request.response.close();
    });
    final storage = TokenStorage();
    expect(await storage.read(), isNull);
    addTearDown(storage.clear);
    await storage.save('session-locale-de-test');

    Future<void> openList() async {
      await tester.pumpWidget(const SizedBox.shrink());
      final api = ApiClient(baseUrl: url, tokenStorage: storage);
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

    await openList();
    expect(find.text('Aucun événement à venir.'), findsOneWidget);
    await server.close(force: true);
    await openList();
    expect(
      find.textContaining('Impossible de joindre le serveur'),
      findsOneWidget,
    );
    expect(find.text('Réessayer'), findsOneWidget);
    expect(find.text('Aucun événement à venir.'), findsNothing);
  });
}
