import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';

/// Inscription avec les mêmes règles que POST /api/auth/register.
class RegisterScreen extends StatefulWidget {
  const RegisterScreen({super.key});

  @override
  State<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends State<RegisterScreen> {
  final _formKey = GlobalKey<FormState>();
  final _login = TextEditingController();
  final _email = TextEditingController();
  final _password = TextEditingController();
  final _confirmPassword = TextEditingController();
  bool _loading = false;
  String? _error;

  @override
  void dispose() {
    _login.dispose();
    _email.dispose();
    _password.dispose();
    _confirmPassword.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_loading || !_formKey.currentState!.validate()) return;

    setState(() {
      _loading = true;
      _error = null;
    });

    try {
      await Services.of(context).auth.register(
        login: _login.text,
        email: _email.text,
        password: _password.text,
        confirmPassword: _confirmPassword.text,
      );
      if (!mounted) return;
      Navigator.of(context).pushNamedAndRemoveUntil(
        AppRoutes.login,
        (_) => false,
        arguments: 'Compte créé. Connecte-toi pour continuer.',
      );
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 420),
              child: Form(
                key: _formKey,
                child: AutofillGroup(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      const Text(
                        'iSport · rencontres locales',
                        style: TextStyle(color: AppColors.inkSoft),
                      ),
                      const SizedBox(height: 8),
                      const Text(
                        'Créer un compte',
                        style: TextStyle(
                          fontSize: 32,
                          fontWeight: FontWeight.w800,
                          color: AppColors.ink,
                        ),
                      ),
                      const SizedBox(height: 24),
                      if (_error != null) ...[
                        _Message(
                          text: _error!,
                          color: AppColors.ember,
                          background: AppColors.emberBg,
                        ),
                        const SizedBox(height: 16),
                      ],
                      TextFormField(
                        key: const Key('register-login'),
                        controller: _login,
                        decoration: const InputDecoration(
                          labelText: "Nom d'utilisateur",
                        ),
                        textInputAction: TextInputAction.next,
                        enabled: !_loading,
                        validator: (value) {
                          final login = value?.trim() ?? '';
                          if (login.isEmpty) {
                            return "Indique ton nom d'utilisateur.";
                          }
                          if (login.length > 50) {
                            return "Le nom d'utilisateur ne doit pas dépasser 50 caractères.";
                          }
                          return null;
                        },
                      ),
                      const SizedBox(height: 16),
                      TextFormField(
                        key: const Key('register-email'),
                        controller: _email,
                        decoration: const InputDecoration(labelText: 'Email'),
                        keyboardType: TextInputType.emailAddress,
                        autofillHints: const [AutofillHints.email],
                        textInputAction: TextInputAction.next,
                        enabled: !_loading,
                        validator: (value) {
                          final email = value?.trim() ?? '';
                          if (email.isEmpty) return "Indique ton email.";
                          if (!email.contains('@')) {
                            return "Cet email n'est pas valide.";
                          }
                          return null;
                        },
                      ),
                      const SizedBox(height: 16),
                      TextFormField(
                        key: const Key('register-password'),
                        controller: _password,
                        decoration: const InputDecoration(
                          labelText: 'Mot de passe',
                        ),
                        obscureText: true,
                        autofillHints: const [AutofillHints.newPassword],
                        textInputAction: TextInputAction.next,
                        enabled: !_loading,
                        validator: (value) {
                          final password = value ?? '';
                          if (password.isEmpty) {
                            return 'Indique ton mot de passe.';
                          }
                          if (password.length < 8) {
                            return 'Le mot de passe doit contenir au moins 8 caractères.';
                          }
                          return null;
                        },
                      ),
                      const SizedBox(height: 16),
                      TextFormField(
                        key: const Key('register-confirm-password'),
                        controller: _confirmPassword,
                        decoration: const InputDecoration(
                          labelText: 'Confirmer le mot de passe',
                        ),
                        obscureText: true,
                        autofillHints: const [AutofillHints.newPassword],
                        textInputAction: TextInputAction.done,
                        enabled: !_loading,
                        onFieldSubmitted: (_) => _submit(),
                        validator: (value) {
                          if (value != _password.text) {
                            return 'La confirmation ne correspond pas.';
                          }
                          return null;
                        },
                      ),
                      const SizedBox(height: 24),
                      FilledButton(
                        key: const Key('register-submit'),
                        onPressed: _loading ? null : _submit,
                        style: FilledButton.styleFrom(
                          padding: const EdgeInsets.symmetric(vertical: 16),
                        ),
                        child: Text(
                          _loading ? 'Création...' : 'Créer mon compte',
                        ),
                      ),
                      const SizedBox(height: 16),
                      TextButton(
                        key: const Key('register-back-login'),
                        onPressed: _loading
                            ? null
                            : () =>
                                  Navigator.of(context)
                                      .pushReplacementNamed(AppRoutes.login),
                        child: const Text('J’ai déjà un compte'),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _Message extends StatelessWidget {
  const _Message({
    required this.text,
    required this.color,
    required this.background,
  });

  final String text;
  final Color color;
  final Color background;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Text(text, style: TextStyle(color: color)),
    );
  }
}
