import 'package:material_ui/material_ui.dart';

String greeting(int hour, [String? login]) {
  final word = hour >= 5 && hour < 18 ? 'Bonjour' : 'Bonsoir';
  final name = login?.trim() ?? '';
  return name.isNotEmpty && !name.contains('@') ? '$word $name !' : '$word !';
}

class WelcomeText extends StatefulWidget {
  const WelcomeText({super.key, this.login, required this.builder});

  final String? login;
  final Widget Function(String) builder;

  @override
  State<WelcomeText> createState() => _WelcomeTextState();
}

class _WelcomeTextState extends State<WelcomeText> {
  late final AppLifecycleListener _lifecycle;
  int _hour = DateTime.now().hour;

  @override
  void initState() {
    super.initState();
    _lifecycle = AppLifecycleListener(
      onResume: () => setState(() => _hour = DateTime.now().hour),
    );
  }

  @override
  void dispose() {
    _lifecycle.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return widget.builder(greeting(_hour, widget.login));
  }
}
