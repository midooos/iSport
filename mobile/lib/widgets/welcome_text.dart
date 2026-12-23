import 'package:material_ui/material_ui.dart';

import '../app.dart';

String greeting(int hour, [String? login]) {
  final word = hour >= 5 && hour < 18 ? 'Bonjour' : 'Bonsoir';
  final name = login?.trim() ?? '';
  return name.isNotEmpty && !name.contains('@') ? '$word $name !' : '$word !';
}

class WelcomeText extends StatefulWidget {
  const WelcomeText({super.key, this.login});

  final String? login;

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
    return Text(
      greeting(_hour, widget.login),
      maxLines: 2,
      overflow: TextOverflow.ellipsis,
      style: const TextStyle(
        color: AppColors.turf,
        fontWeight: FontWeight.w700,
      ),
    );
  }
}
