import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Garde le token JWT sur l'appareil, pour rester connecté entre deux lancements.
/// Le token dure 24 heures (voir docs/api-contract.md).
class TokenStorage {
  static const _key = 'isport_token';

  TokenStorage({FlutterSecureStorage? secureStorage})
    : _secureStorage = secureStorage ?? const FlutterSecureStorage();

  final FlutterSecureStorage _secureStorage;
  String? _cached;

  Future<String?> read() async {
    if (_cached != null) return _cached;
    _cached = await _secureStorage.read(key: _key);
    return _cached;
  }

  Future<void> save(String token) async {
    _cached = token;
    await _secureStorage.write(key: _key, value: token);
  }

  Future<void> clear() async {
    _cached = null;
    await _secureStorage.delete(key: _key);
  }
}
