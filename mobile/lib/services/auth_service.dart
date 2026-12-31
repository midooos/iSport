import '../api/api_client.dart';
import '../models/user.dart';

/// Connexion et déconnexion (US-03 côté mobile).
class AuthService {
  AuthService(this._api);

  final ApiClient _api;

  /// Vrai si un token est enregistré sur l'appareil.
  /// Un token expiré sera détecté au premier appel (401) et l'utilisateur renvoyé vers la connexion.
  Future<bool> hasSession() async {
    final token = await _api.tokenStorage.read();
    return token != null && token.isNotEmpty;
  }

  /// POST /api/auth/login, puis garde le token pour les appels suivants.
  Future<User> login(String email, String password) async {
    final data = await _api.post(
      '/api/auth/login',
      body: {'email': email.trim(), 'password': password},
    );
    if (data is! Map<String, dynamic> || data['token'] is! String) {
      throw ApiException('La réponse du serveur est invalide.');
    }
    await _api.tokenStorage.save(data['token'] as String);
    return User.fromJson(data['user'] as Map<String, dynamic>);
  }

  /// POST /api/auth/register. La connexion reste une étape séparée,
  /// car le serveur ne renvoie pas de JWT à l'inscription.
  Future<User> register({
    required String login,
    required String email,
    required String password,
    required String confirmPassword,
  }) async {
    final data = await startSignup(
      login: login,
      email: email,
      password: password,
      confirmPassword: confirmPassword,
    );
    if (data.containsKey('challenge')) {
      throw ApiException('Un code est nécessaire pour confirmer ton compte.');
    }
    return User.fromJson(data);
  }

  Future<User> verifySignup(String challenge, String code) async {
    final data = await _api.post(
      '/api/auth/register/verify',
      body: {'challenge': challenge, 'code': code},
    );
    if (data is! Map<String, dynamic>) throw ApiException('Réponse invalide.');
    return User.fromJson(data);
  }

  Future<Map<String, dynamic>> startSignup({
    required String login,
    required String email,
    required String password,
    required String confirmPassword,
  }) async {
    final data = await _api.post(
      '/api/auth/register',
      deadline: const Duration(seconds: 55),
      body: {
        'login': login.trim(),
        'email': email.trim(),
        'password': password,
        'confirmPassword': confirmPassword,
      },
    );
    if (data is! Map<String, dynamic>) {
      throw ApiException('La réponse du serveur est invalide.');
    }
    return data;
  }

  Future<void> logout() => _api.tokenStorage.clear();
}
