import '../api/api_client.dart';
import '../models/activity_summary.dart';
import '../models/event.dart';

class ActivityService {
  ActivityService(this._api);

  final ApiClient _api;

  Future<AssistantAnswer> ask(
    String text,
    Map<String, dynamic>? context,
    List<String> previous,
  ) async {
    final data = await _api.post(
      '/api/assistant/chat',
      deadline: const Duration(seconds: 45),
      body: {'message': text, 'context': context, 'previous': previous},
    );
    try {
      return AssistantAnswer.fromJson(data as Map<String, dynamic>);
    } on TypeError {
      throw ApiException('Réponse de l’assistant invalide.');
    } on FormatException {
      throw ApiException('Données de rencontre invalides.');
    }
  }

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

typedef Suggestion = ({Event event, String reason});
typedef Totals = ({int total, int started, int upcoming});
typedef ActivityPeriod = ({
  DateTime first,
  DateTime last,
  Totals registered,
  Totals organized,
});

class AssistantAnswer {
  const AssistantAnswer(
    this.text,
    this.engine,
    this.context,
    this.matches,
    this.period,
  );
  final String text, engine;
  final Map<String, dynamic>? context;
  final List<Suggestion> matches;
  final ActivityPeriod? period;

  factory AssistantAnswer.fromJson(Map<String, dynamic> data) {
    Totals counts(Map<String, dynamic> c) => (
      total: c['total'] as int,
      started: c['started'] as int,
      upcoming: c['upcoming'] as int,
    );
    final activity = data['activity'] as Map<String, dynamic>?;
    final suggestions = data['events'] as List? ?? [];
    return AssistantAnswer(
      data['reply'] as String,
      data['engine'] as String? ?? '',
      data['context'] as Map<String, dynamic>?,
      suggestions
          .map(
            (s) => (
              event: Event.fromJson(s['event'] as Map<String, dynamic>),
              reason: s['reason'] as String,
            ),
          )
          .toList(),
      activity == null
          ? null
          : (
              first: DateTime.parse(activity['firstDay'] as String),
              last: DateTime.parse(activity['lastDay'] as String),
              registered: counts(
                activity['registered'] as Map<String, dynamic>,
              ),
              organized: counts(activity['organized'] as Map<String, dynamic>),
            ),
    );
  }
}
