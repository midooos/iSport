class EventMessage {
  const EventMessage({
    required this.id,
    required this.content,
    required this.sentAt,
    required this.authorId,
    required this.authorLogin,
  });

  final int id;
  final String content;
  final DateTime sentAt;
  final int authorId;
  final String authorLogin;

  factory EventMessage.fromJson(Map<String, dynamic> json) {
    final author = json['author'] as Map<String, dynamic>;
    return EventMessage(
      id: (json['id'] as num).toInt(),
      content: json['content'] as String,
      sentAt: DateTime.parse(json['sentAt'] as String),
      authorId: (author['id'] as num).toInt(),
      authorLogin: author['login'] as String,
    );
  }
}
