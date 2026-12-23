import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';
import '../widgets/auth_panel.dart';

/// Connexion avec email et mot de passe (POST /api/auth/login).
class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  final _formKey = GlobalKey<FormState>();
  final _email = TextEditingController();
  final _password = TextEditingController();
  bool _loading = false;
  String? _error;

  @override
  void dispose() {
    _email.dispose();
    _password.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_loading || !_formKey.currentState!.validate()) return;

    setState(() {
      _loading = true;
      _error = null;
    });

    try {
      final user = await Services.of(context).auth
          .login(_email.text, _password.text);
      if (!mounted) return;
      Navigator.of(context)
          .pushReplacementNamed(AppRoutes.events, arguments: user);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.isUnauthorized
            ? 'Email ou mot de passe incorrect.'
            : e.message;
      });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    // Message passé par la liste quand la session a expiré
    final notice = ModalRoute.of(context)?.settings.arguments as String?;

    return AuthPanel(
      formKey: _formKey,
      busy: _loading,
      notice: notice,
      error: _error,
      children: [
        TextFormField(
          key: const Key('login-email'),
          controller: _email,
          decoration: const InputDecoration(labelText: 'Email'),
          keyboardType: TextInputType.emailAddress,
          autofillHints: const [AutofillHints.email],
          textInputAction: TextInputAction.next,
          enabled: !_loading,
          validator: (value) {
            final email = value?.trim() ?? '';
            if (email.isEmpty) {
              return "Indique ton email.";
            }
            if (!email.contains('@')) {
              return "Cet email n'est pas valide.";
            }
            return null;
          },
        ),
        const SizedBox(height: 16),
        TextFormField(
          key: const Key('login-password'),
          controller: _password,
          decoration: const InputDecoration(labelText: 'Mot de passe'),
          obscureText: true,
          autofillHints: const [AutofillHints.password],
          textInputAction: TextInputAction.done,
          enabled: !_loading,
          onFieldSubmitted: (_) => _submit(),
          validator: (value) => (value == null || value.isEmpty)
              ? 'Indique ton mot de passe.'
              : null,
        ),
        const SizedBox(height: 24),
        FilledButton(
          key: const Key('login-submit'),
          onPressed: _loading ? null : _submit,
          style: FilledButton.styleFrom(
            padding: const EdgeInsets.symmetric(vertical: 16),
          ),
          child: Text(_loading ? 'Connexion…' : 'Se connecter'),
        ),
      ],
    );
  }
}
