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
  Future<List<Event>> fetchUpcoming({
    String? sport,
    DateTime? date,
    String location = '',
  }) async {
    final day = date?.toIso8601String().split('T').first;
    final place = location.trim();
    final data = await _api.get(
      '/api/events',
      query: {
        if (sport != null && sport.isNotEmpty) 'sport': sport,
        'date': ?day,
        if (place.isNotEmpty) 'location': place,
      },
    );
    if (data is! List) {
      throw ApiException('La liste des événements reçue est invalide.');
    }
    // Le serveur du sprint 1 ignore date et location. Le même écran fonctionne
    // avant et après la livraison de ces filtres côté serveur.
    return data.map(_decode).where((event) {
      final sameDay =
          day == null ||
          event.startsAt.toIso8601String().split('T').first == day;
      return sameDay &&
          event.location.toLowerCase().contains(place.toLowerCase());
    }).toList();
  }

  Future<Event> join(int id) async =>
      _decode(await _api.post('/api/events/$id/join'));

  Future<Event> leave(int id) async =>
      _decode(await _api.post('/api/events/$id/leave'));

  Event _decode(dynamic data) {
    if (data is Map<String, dynamic>) {
      try {
        return Event.fromJson(data);
      } on FormatException {
        throw ApiException('Date de rencontre invalide.');
      } on TypeError {
        throw ApiException('Données de rencontre invalides.');
      }
    }
    throw ApiException('Réponse de rencontre invalide.');
  }
}
