import '../api/api_client.dart';
import '../models/activity_summary.dart';
import '../models/event.dart';

class ActivityService {
  ActivityService(this._api);

  final ApiClient _api;

  Future<List<Event>> fetchHistory() async {
    final data = await _api.get('/api/events/history');
    if (data is! List) {
      throw ApiException('La liste historique reçue est invalide.');
    }
    return data.map(_decodeEvent).toList();
  }

  Future<ActivitySummary> fetchAnalytics() async {
    final data = await _api.get('/api/assistant/analytics');
    if (data is! Map<String, dynamic>) {
      throw ApiException('Les statistiques reçues sont invalides.');
    }
    try {
      return ActivitySummary.fromJson(data);
    } on FormatException {
      throw ApiException('Les statistiques reçues sont invalides.');
    } on TypeError {
      throw ApiException('Les statistiques reçues sont invalides.');
    }
  }

  Event _decodeEvent(dynamic data) {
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
