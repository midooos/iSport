import '../api/api_client.dart';
import '../models/event.dart';
import '../models/event_message.dart';
import 'notification_service.dart';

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
  Future<Set<int>> saved({int? id, bool? value}) async {
    final data = id == null
        ? await _api.get('/api/saved')
        : await _api.put('/api/saved/$id', body: {'saved': value});
    if (data is! List || data.any((v) => v is! int)) {
      throw ApiException('Liste des favoris invalide.');
    }
    return data.cast<int>().toSet();
  }

  Future<Map<String, String>> portraits(List<int> ids) async {
    final data = await _api.post('/api/players/portraits', body: ids);
    return Map<String, String>.from(data as Map);
  }

  Future<Map<String, dynamic>> player(int id) async =>
      (await _api.get('/api/players/$id')) as Map<String, dynamic>;
  Future<Map<String, dynamic>> play([Map<String, dynamic>? data]) async {
    final result = data == null
        ? await _api.get('/api/play')
        : data.containsKey('action')
        ? await _api.put('/api/play', body: data)
        : await _api.post('/api/play', body: data);
    return result as Map<String, dynamic>;
  }

  late final notifications = NotificationService(_api);

  Future<List<PublicEvent>> publicEvents(String? sport) async {
    final data = await _api.get('/api/public/events', query: {'sport': ?sport});
    if (data is! List) throw ApiException('Liste de rencontres invalide.');
    try {
      return data
          .map(
            (row) => PublicEvent(
              row['title'] as String,
              row['location'] as String,
              DateTime.parse(row['startsAt'] as String),
              (row['availablePlaces'] as num).toInt(),
            ),
          )
          .toList();
    } on TypeError {
      throw ApiException('Données de rencontre invalides.');
    } on FormatException {
      throw ApiException('Date de rencontre invalide.');
    }
  }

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

  Future<List<EventMessage>> fetchMessages(int eventId) async {
    final data = await _api.get('/api/events/$eventId/messages');
    if (data is! List) {
      throw ApiException('La liste des messages reçue est invalide.');
    }
    return data.map(_decodeMessage).toList();
  }

  Future<EventMessage> postMessage(int eventId, String content) async {
    final message = await _api.post(
      '/api/events/$eventId/messages',
      body: {'content': content.trim()},
    );
    return _decodeMessage(message);
  }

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

  EventMessage _decodeMessage(dynamic data) {
    if (data is Map<String, dynamic>) {
      try {
        return EventMessage.fromJson(data);
      } on FormatException {
        throw ApiException('Date du message invalide.');
      } on TypeError {
        throw ApiException('Données du message invalides.');
      }
    }
    throw ApiException('Réponse du message invalide.');
  }
}

class PublicEvent {
  const PublicEvent(this.title, this.location, this.startsAt, this.free);
  final String title, location;
  final DateTime startsAt;
  final int free;
}
