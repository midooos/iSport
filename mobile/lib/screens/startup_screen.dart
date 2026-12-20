import 'package:material_ui/material_ui.dart';

import '../app.dart';

/// Premier écran : envoie vers la liste si un token est enregistré, sinon vers la connexion.
class StartupScreen extends StatefulWidget {
  const StartupScreen({super.key});

  @override
  State<StartupScreen> createState() => _StartupScreenState();
}

class _StartupScreenState extends State<StartupScreen> {
  bool _started = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started) return;
    _started = true;
    _redirect();
  }

  Future<void> _redirect() async {
    final loggedIn = await Services.of(context).auth.hasSession();
    if (!mounted) return;
    Navigator.of(context).pushReplacementNamed(
      loggedIn ? AppRoutes.events : AppRoutes.login,
    );
  }

  @override
  Widget build(BuildContext context) {
    return const Scaffold(
      body: Center(child: CircularProgressIndicator()),
    );
  }
}
