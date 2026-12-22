import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';

enum _ProfileStatus { loading, ready, error }

class ProfileScreen extends StatefulWidget {
  const ProfileScreen({super.key});

  @override
  State<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends State<ProfileScreen> {
  static final _emailPattern = RegExp(r"^[^\s@]+@[^\s@]+\.[^\s@]+$");
  final _formKey = GlobalKey<FormState>();
  final _login = TextEditingController();
  final _email = TextEditingController();
  _ProfileStatus _status = _ProfileStatus.loading;
  String _error = '';
  String _notice = '';
  bool _saving = false;
  bool _started = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started) return;
    _started = true;
    _load();
  }

  @override
  void dispose() {
    _login.dispose();
    _email.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _status = _ProfileStatus.loading;
      _error = '';
      _notice = '';
    });
    try {
      final profile = await Services.of(context).profile.fetch();
      if (!mounted) return;
      setState(() {
        _login.text = profile.login;
        _email.text = profile.email;
        _status = _ProfileStatus.ready;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.isUnauthorized) {
        await _sessionExpired();
        return;
      }
      setState(() {
        _error = e.message;
        _status = _ProfileStatus.error;
      });
    }
  }

  Future<void> _save() async {
    if (_saving || !_formKey.currentState!.validate()) return;
    setState(() {
      _saving = true;
      _error = '';
      _notice = '';
    });
    try {
      final profile = await Services.of(context).profile
          .update(login: _login.text, email: _email.text);
      if (!mounted) return;
      setState(() {
        _login.text = profile.login;
        _email.text = profile.email;
        _notice = 'Profil modifié avec succès.';
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.isUnauthorized) {
        await _sessionExpired();
        return;
      }
      setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _sessionExpired() async {
    await Services.of(context).auth.logout();
    if (!mounted) return;
    Navigator.of(context).pushNamedAndRemoveUntil(
      AppRoutes.login,
      (_) => false,
      arguments: 'Ta session a expiré. Reconnecte-toi.',
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Mon profil')),
      body: _buildBody(),
    );
  }

  Widget _buildBody() {
    switch (_status) {
      case _ProfileStatus.loading:
        return const Center(child: CircularProgressIndicator());
      case _ProfileStatus.error:
        return Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  _error,
                  textAlign: TextAlign.center,
                  style: const TextStyle(color: AppColors.ember),
                ),
                const SizedBox(height: 16),
                OutlinedButton(
                  onPressed: _load,
                  child: const Text('Réessayer'),
                ),
              ],
            ),
          ),
        );
      case _ProfileStatus.ready:
        return SingleChildScrollView(
          padding: const EdgeInsets.all(24),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 520),
            child: Form(
              key: _formKey,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  const Text(
                    'Mes informations',
                    style: TextStyle(
                      fontSize: 24,
                      fontWeight: FontWeight.w800,
                      color: AppColors.ink,
                    ),
                  ),
                  const SizedBox(height: 24),
                  TextFormField(
                    key: const Key('profile-login'),
                    controller: _login,
                    decoration: const InputDecoration(labelText: 'Login'),
                    enabled: !_saving,
                    validator: (value) {
                      final login = value?.trim() ?? '';
                      if (login.isEmpty) {
                        return 'Le login est obligatoire.';
                      }
                      if (login.length > 50) {
                        return 'Le login ne doit pas dépasser 50 caractères.';
                      }
                      return null;
                    },
                  ),
                  const SizedBox(height: 16),
                  TextFormField(
                    key: const Key('profile-email'),
                    controller: _email,
                    decoration: const InputDecoration(labelText: 'Email'),
                    keyboardType: TextInputType.emailAddress,
                    enabled: !_saving,
                    validator: (value) {
                      final email = value?.trim() ?? '';
                      if (email.isEmpty) {
                        return "L'email est obligatoire.";
                      }
                      if (!_emailPattern.hasMatch(email)) {
                        return "L'email n'est pas valide.";
                      }
                      return null;
                    },
                  ),
                  const SizedBox(height: 24),
                  if (_error.isNotEmpty)
                    Text(
                      _error,
                      style: const TextStyle(color: AppColors.ember),
                    ),
                  if (_notice.isNotEmpty)
                    Text(
                      _notice,
                      style: const TextStyle(color: AppColors.turf),
                    ),
                  if (_error.isNotEmpty || _notice.isNotEmpty)
                    const SizedBox(height: 16),
                  FilledButton(
                    key: const Key('profile-submit'),
                    onPressed: _saving ? null : _save,
                    child: Text(_saving ? 'Enregistrement...' : 'Enregistrer'),
                  ),
                ],
              ),
            ),
          ),
        );
    }
  }
}
