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

/// Noms des écrans, pour la navigation (Navigator.pushReplacementNamed...).
abstract final class AppRoutes {
  static const start = '/';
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

/// Couleurs reprises du site web (frontend/src/index.css).
abstract final class AppColors {
  static const court = Color(0xFF187653);
  static const ink = Color(0xFF153F32);
  static const inkSoft = Color(0xFF62756C);
  static const chalk = Color(0xFFF4F7F1);
  static const turfBg = Color(0xFFE4F2E7);
  static const turf = Color(0xFF176345);
  static const ember = Color(0xFFA94332);
  static const emberBg = Color(0xFFF9E7E1);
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
        theme: ThemeData(
          colorScheme: ColorScheme.fromSeed(
            seedColor: AppColors.court,
            primary: AppColors.court,
            surface: Colors.white,
          ),
          scaffoldBackgroundColor: AppColors.chalk,
          appBarTheme: const AppBarTheme(
            backgroundColor: AppColors.chalk,
            foregroundColor: AppColors.ink,
            elevation: 0,
            scrolledUnderElevation: 0,
          ),
          inputDecorationTheme: const InputDecorationTheme(
            border: OutlineInputBorder(),
            filled: true,
            fillColor: Colors.white,
          ),
        ),
        initialRoute: AppRoutes.start,
        routes: {
          AppRoutes.start: (_) => const StartupScreen(),
          AppRoutes.login: (_) => const LoginScreen(),
          AppRoutes.register: (_) => const RegisterScreen(),
          AppRoutes.events: (_) => const EventsScreen(),
          AppRoutes.history: (_) => const HistoryScreen(),
          AppRoutes.profile: (_) => const ProfileScreen(),
        },
        onGenerateRoute: (settings) {
          if (settings.name == AppRoutes.chat && settings.arguments is Event) {
            return MaterialPageRoute<void>(
              settings: settings,
              builder: (_) =>
                  EventChatScreen(event: settings.arguments as Event),
            );
          }
          return null;
        },
      ),
    );
  }
}
