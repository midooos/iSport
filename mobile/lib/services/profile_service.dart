import 'dart:typed_data';

import '../api/api_client.dart';
import '../models/user.dart';

class ProfileService {
  ProfileService(this._api);

  final ApiClient _api;

  Future<Map<String, dynamic>> settings([Map<String, dynamic>? patch]) async {
    final data = patch == null
        ? await _api.get('/api/settings')
        : await _api.put('/api/settings', body: patch);
    if (data is! Map<String, dynamic>) {
      throw ApiException('Préférences invalides.');
    }
    return data;
  }

  static const photoLimit = 5 * 1024 * 1024;
  static const _photoPath = '/api/users/me/photo';

  Future<Uint8List?> fetchPhoto() => _api.requestPhoto('GET', _photoPath);

  Future<Uint8List> savePhoto(Uint8List bytes) async {
    if (bytes.length > photoLimit) {
      throw ApiException('La photo ne doit pas dépasser 5 Mo.');
    }
    if (bytes.isEmpty) throw ApiException('Le fichier est vide.');
    final photo = await _api.requestPhoto('PUT', _photoPath, bytes: bytes);
    if (photo == null) throw ApiException('La photo reçue est invalide.');
    return photo;
  }

  Future<void> deletePhoto() async {
    await _api.requestPhoto('DELETE', _photoPath);
  }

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
