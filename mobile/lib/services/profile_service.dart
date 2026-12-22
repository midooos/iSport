import '../api/api_client.dart';
import '../models/user.dart';

class ProfileService {
  ProfileService(this._api);

  final ApiClient _api;

  Future<User> fetch() async {
    final data = await _api.get('/api/users/me');
    return _decode(data);
  }

  Future<User> update({required String login, required String email}) async {
    final data = await _api.put(
      '/api/users/me',
      body: {'login': login.trim(), 'email': email.trim()},
    );
    return _decode(data);
  }

  User _decode(dynamic data) {
    if (data is Map<String, dynamic>) {
      try {
        return User.fromJson(data);
      } on FormatException {
        throw ApiException('Les informations du profil sont invalides.');
      } on TypeError {
        throw ApiException('Les informations du profil sont invalides.');
      }
    }
    throw ApiException('La réponse du profil est invalide.');
  }
}
