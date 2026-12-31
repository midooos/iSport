import 'dart:async';

import 'package:flutter/services.dart' show FilteringTextInputFormatter;
import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';
import '../widgets/auth_panel.dart';

/// Inscription avec les mêmes règles que POST /api/auth/register.
class RegisterScreen extends StatefulWidget {
  const RegisterScreen({super.key});

  @override
  State<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends State<RegisterScreen> {
  final _code = TextEditingController();
  String? _challenge;
  bool get _byLink => _challenge == 'email-link';
  int _wait = 0;
  Timer? _timer;
  final _formKey = GlobalKey<FormState>();
  final _login = TextEditingController();
  final _email = TextEditingController();
  final _password = TextEditingController();
  final _confirmPassword = TextEditingController();
  bool _loading = false;
  String? _error;

  @override
  void dispose() {
    _timer?.cancel();
    _code.dispose();
    _login.dispose();
    _email.dispose();
    _password.dispose();
    _confirmPassword.dispose();
    super.dispose();
  }

  Future<void> _submit({bool resend = false}) async {
    if ((_byLink && !resend) ||
        _loading ||
        (resend && _wait > 0) ||
        (!resend && !_formKey.currentState!.validate())) {
      return;
    }

    setState(() {
      _loading = true;
      _error = null;
    });

    try {
      final auth = Services.of(context).auth;
      if (_challenge != null && !resend) {
        await auth.verifySignup(_challenge!, _code.text);
      } else {
        final data = await auth.startSignup(
          login: _login.text,
          email: _email.text,
          password: _password.text,
          confirmPassword: _confirmPassword.text,
        );
        if (!mounted) return;
        if (data['challenge'] is String) {
          _timer?.cancel();
          _code.clear();
          setState(() {
            _challenge = data['challenge'] as String;
            _wait = (data['retryIn'] as int?) ?? 60;
          });
          _timer = Timer.periodic(const Duration(seconds: 1), (timer) {
            if (mounted && _wait > 0) setState(() => _wait--);
            if (!mounted || _wait <= 0) timer.cancel();
          });
          return;
        }
      }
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
    return AuthPanel(
      formKey: _formKey,
      busy: _loading,
      register: true,
      error: _error,
      children: _challenge != null
          ? [
              Text('Vérifie ton e-mail', style: heading(22)),
              const SizedBox(height: 8),
              Text(
                _byLink
                    ? 'Ouvre le lien envoyé à ${_email.text.trim()}. Appuie sur « Continuer », puis saisis ton mot de passe iSport pour terminer dans le navigateur. Le lien est valable 20 minutes.'
                    : 'Entre le code envoyé à ${_email.text.trim()}. Il est valable 10 minutes.',
              ),
              const SizedBox(height: 18),
              if (_byLink) ...[
                const Text(
                  'Après confirmation, reviens ici pour te connecter. Pense à vérifier les indésirables.',
                ),
                const SizedBox(height: 14),
                FilledButton(
                  key: const Key('signup-back-to-login'),
                  onPressed: _loading
                      ? null
                      : () => Navigator.of(context).pushNamedAndRemoveUntil(
                          AppRoutes.login,
                          (_) => false,
                        ),
                  child: const Text('Retour à la connexion'),
                ),
              ] else ...[
                TextFormField(
                  key: const Key('signup-code'),
                  controller: _code,
                  enabled: !_loading,
                  autofocus: true,
                  autofillHints: const [AutofillHints.oneTimeCode],
                  keyboardType: TextInputType.number,
                  maxLength: 6,
                  textAlign: TextAlign.center,
                  style: const TextStyle(fontSize: 24, letterSpacing: 6),
                  inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                  decoration: const InputDecoration(
                    labelText: 'Code à 6 chiffres',
                  ),
                  validator: (s) =>
                      s?.length == 6 ? null : 'Entre les 6 chiffres.',
                  onFieldSubmitted: (_) => _submit(),
                ),
                FilledButton(
                  key: const Key('signup-verify'),
                  onPressed: _loading ? null : _submit,
                  child: Text(
                    _loading ? 'Un instant…' : 'Vérifier et créer mon compte',
                  ),
                ),
              ],
              TextButton(
                onPressed: _loading || _wait > 0
                    ? null
                    : () => _submit(resend: true),
                child: Text(
                  _wait > 0
                      ? 'Renvoyer dans $_wait s'
                      : _byLink
                      ? 'Renvoyer le lien'
                      : 'Renvoyer un code',
                ),
              ),
              TextButton(
                onPressed: _loading
                    ? null
                    : () {
                        _timer?.cancel();
                        setState(() {
                          _challenge = null;
                          _error = null;
                          _code.clear();
                        });
                      },
                child: const Text('Corriger mon e-mail'),
              ),
            ]
          : [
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
                  helperText: '8 caractères minimum.',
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
                child: Text(_loading ? 'Création…' : 'Créer mon compte'),
              ),
            ],
    );
  }
}
