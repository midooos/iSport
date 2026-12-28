import 'package:material_ui/material_ui.dart';

import 'screens/events_screen.dart';
import 'screens/event_chat_screen.dart';
import 'screens/history_screen.dart';
import 'screens/login_screen.dart';
import 'screens/register_screen.dart';
import 'screens/profile_screen.dart';
import 'screens/startup_screen.dart';
import 'services/auth_service.dart';
import 'services/activity_service.dart';
import 'services/event_service.dart';
import 'services/profile_service.dart';
import 'models/event.dart';
import 'widgets/brand.dart';
import 'screens/public_home.dart';

export 'widgets/brand.dart';

/// Noms des écrans, pour la navigation (Navigator.pushReplacementNamed...).
abstract final class AppRoutes {
  static const start = '/';
  static const home = '/home';
  static const login = '/login';
  static const register = '/register';
  static const events = '/events';
  static const chat = '/events/chat';
  static const history = '/history';
  static const profile = '/profile';
}

/// Donne accès aux services (API) depuis n'importe quel écran :
/// `Services.of(context).events.fetchUpcoming()`.
class Services extends InheritedWidget {
  const Services({
    super.key,
    required this.auth,
    required this.activity,
    required this.events,
    required this.profile,
    required super.child,
  });

  final AuthService auth;
  final ActivityService activity;
  final EventService events;
  final ProfileService profile;

  static Services of(BuildContext context) {
    final services = context.dependOnInheritedWidgetOfExactType<Services>();
    assert(
      services != null,
      'Services introuvable : envelopper l\'app avec Services',
    );
    return services!;
  }

  @override
  bool updateShouldNotify(Services oldWidget) =>
      auth != oldWidget.auth ||
      activity != oldWidget.activity ||
      events != oldWidget.events ||
      profile != oldWidget.profile;
}

class IsportApp extends StatelessWidget {
  const IsportApp({
    super.key,
    required this.auth,
    required this.activity,
    required this.events,
    required this.profile,
  });

  final AuthService auth;
  final ActivityService activity;
  final EventService events;
  final ProfileService profile;

  @override
  Widget build(BuildContext context) {
    return Services(
      auth: auth,
      activity: activity,
      events: events,
      profile: profile,
      child: MaterialApp(
        title: 'iSport',
        debugShowCheckedModeBanner: false,
        theme: sportTheme(),
        locale: const Locale('fr', 'FR'),
        supportedLocales: const [Locale('fr', 'FR')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        // Même après un rechargement sur /events, la session choisit la
        // première page. Ne pas empiler une route sous le tableau de bord.
        onGenerateInitialRoutes: (_) => [
          MaterialPageRoute<void>(
            settings: const RouteSettings(name: AppRoutes.start),
            builder: (_) => const StartupScreen(),
          ),
        ],
        routes: {
          AppRoutes.home: (_) => const PublicHome(),
          AppRoutes.login: (_) => const LoginScreen(),
          AppRoutes.register: (_) => const RegisterScreen(),
          AppRoutes.events: (_) => const EventsScreen(),
          AppRoutes.history: (_) => const HistoryScreen(),
          AppRoutes.profile: (_) => const ProfileScreen(),
        },
        onGenerateRoute: (settings) {
          if (settings.name == AppRoutes.chat && settings.arguments is Event) {
            final event = settings.arguments as Event;
            return MaterialPageRoute<void>(
              settings: settings,
              builder: (_) =>
                  EventChatScreen(eventId: event.id, title: event.title),
            );
          }
          return null;
        },
      ),
    );
  }
}
