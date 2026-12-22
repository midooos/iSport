import 'package:shared_preferences/shared_preferences.dart';

/// Garde le token JWT sur l'appareil, pour rester connecté entre deux lancements.
/// Le token dure 24 heures (voir docs/api-contract.md).
class TokenStorage {
  static const _key = 'isport_token';

  String? _cached;

  Future<String?> read() async {
    if (_cached != null) return _cached;
    final prefs = await SharedPreferences.getInstance();
    _cached = prefs.getString(_key);
    return _cached;
  }

  Future<void> save(String token) async {
    _cached = token;
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_key, token);
  }

  Future<void> clear() async {
    _cached = null;
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_key);
  }
}
