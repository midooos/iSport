/// Objet événement tel que décrit dans docs/api-contract.md.
class Event {
  const Event({
    required this.id,
    required this.title,
    required this.sport,
    required this.startsAt,
    required this.location,
    required this.maxParticipants,
    required this.participantsCount,
    required this.isFull,
    required this.joined,
    this.organizerId,
    this.organizerLogin,
  });

  final int id;
  final String title;
  final String sport;
  final DateTime startsAt;
  final String location;
  final int maxParticipants;
  final int participantsCount;
  final bool isFull;
  final bool joined;
  final int? organizerId;
  final String? organizerLogin;

  int get remainingPlaces =>
      (maxParticipants - participantsCount).clamp(0, maxParticipants);

  /// Le back envoie la date ("2026-12-05") et l'heure ("18:00") séparément.
  factory Event.fromJson(Map<String, dynamic> json) {
    final organizer = json['organizer'];
    return Event(
      id: (json['id'] as num).toInt(),
      title: json['title'] as String,
      sport: json['sport'] as String,
      startsAt: DateTime.parse('${json['date']}T${json['time']}'),
      location: json['location'] as String,
      maxParticipants: (json['maxParticipants'] as num).toInt(),
      participantsCount: (json['participantsCount'] as num? ?? 0).toInt(),
      isFull: json['status'] == 'COMPLET',
      joined: json['joined'] as bool? ?? false,
      organizerId: organizer is Map ? (organizer['id'] as num?)?.toInt() : null,
      organizerLogin: organizer is Map ? organizer['login'] as String? : null,
    );
  }
}
