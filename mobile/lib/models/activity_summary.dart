class ActivitySummary {
  const ActivitySummary({
    required this.joined,
    required this.completed,
    required this.created,
    required this.bySport,
    required this.byMonth,
  });

  final int joined;
  final int completed;
  final int created;
  final Map<String, int> bySport;
  final Map<String, int> byMonth;

  factory ActivitySummary.fromJson(Map<String, dynamic> json) {
    return ActivitySummary(
      joined: (json['joined'] as num).toInt(),
      completed: (json['completed'] as num).toInt(),
      created: (json['created'] as num).toInt(),
      bySport: _counts(json['bySport']),
      byMonth: _counts(json['byMonth']),
    );
  }

  static Map<String, int> _counts(dynamic data) {
    if (data is! Map) {
      throw const FormatException('Répartition statistique invalide.');
    }
    return {
      for (final entry in data.entries)
        entry.key as String: (entry.value as num).toInt(),
    };
  }
}
