import '../api/api_client.dart';

typedef UnreadChat = ({int eventId, String title, int count});
typedef EventAlert = ({
  int id,
  bool cancelled,
  String message,
  DateTime createdAt,
  bool read,
});

class NotificationInbox {
  const NotificationInbox(this.chats, this.alerts, this.unreadAlerts);

  final List<UnreadChat> chats;
  final List<EventAlert> alerts;
  final int unreadAlerts;
  int get total => chats.fold(unreadAlerts, (sum, chat) => sum + chat.count);
}

class NotificationService {
  NotificationService(this._api);
  final ApiClient _api;

  Future<NotificationInbox> load({required bool expanded}) async {
    final responses = await Future.wait([
      _api.get('/api/events/messages/unread'),
      _api.get(
        expanded ? '/api/notifications' : '/api/notifications/unread-count',
      ),
    ]);
    try {
      final chats = <UnreadChat>[];
      for (final item in responses.first as List) {
        final row = item as Map;
        final id = row['eventId'] as int;
        final count = row['unreadCount'] as int;
        if (count > 0) {
          chats.add((
            eventId: id,
            title: row['eventTitle'] as String? ?? 'Rencontre n° $id',
            count: count,
          ));
        }
      }
      if (!expanded) {
        final unread = (responses.last as Map)['unread'] as int;
        return NotificationInbox(chats, const [], unread);
      }
      final alerts = (responses.last as List).map((item) {
        final row = item as Map;
        return (
          id: row['id'] as int,
          cancelled: switch (row['type']) {
            'UPDATED' => false,
            'CANCELLED' => true,
            _ => throw const FormatException(),
          },
          message: row['message'] as String,
          createdAt: DateTime.parse(row['createdAt'] as String),
          read: row['read'] as bool,
        );
      }).toList();
      return NotificationInbox(
        chats,
        alerts,
        alerts.where((a) => !a.read).length,
      );
    } on TypeError {
      throw ApiException('Notifications invalides.');
    } on FormatException {
      throw ApiException('Notification invalide.');
    }
  }

  // Le serveur limite ces opérations aux alertes du compte connecté.
  Future<void> markRead({int? id}) async {
    await _api.post(
      id == null
          ? '/api/notifications/read-all'
          : '/api/notifications/$id/read',
    );
  }
}
