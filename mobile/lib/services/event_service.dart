import '../api/api_client.dart';
import '../models/event.dart';

/// Sports proposés, les mêmes que sur le site (frontend/src/utils/sports.js).
const List<String> sports = [
  'Football',
  'Basketball',
  'Volley-ball',
  'Tennis',
  'Padel',
  'Running',
  'Autre',
];

class EventService {
  EventService(this._api);

  final ApiClient _api;

  /// GET /api/events : événements à venir, du plus proche au plus lointain.
  /// Avec [sport], ne garde que ceux de ce sport (filtre fait par le back).
  Future<List<Event>> fetchUpcoming({String? sport}) async {
    final data = await _api.get(
      '/api/events',
      query: (sport == null || sport.isEmpty) ? null : {'sport': sport},
    );
    if (data is! List) {
      throw ApiException('La liste des événements reçue est invalide.');
    }
    return data
        .map((item) => Event.fromJson(item as Map<String, dynamic>))
        .toList();
  }
}
