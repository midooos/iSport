import 'dart:async';

import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';
import '../screens/event_chat_screen.dart';
import '../services/notification_service.dart';

class NotificationBell extends StatefulWidget {
  const NotificationBell({
    super.key,
    required this.expired,
    required this.refreshEvents,
  });
  final Future<void> Function() expired;
  final Future<void> Function() refreshEvents;

  @override
  State<NotificationBell> createState() => _NotificationBellState();
}

class _NotificationBellState extends State<NotificationBell>
    with WidgetsBindingObserver {
  final _feed = ValueNotifier<NotificationInbox?>(null);
  final _error = ValueNotifier<String?>(null);
  Timer? _timer;
  bool _expanded = false;
  bool _active = true;
  int _request = 0;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _timer = Timer.periodic(const Duration(seconds: 30), (_) => _load());
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    // Une discussion peut avoir été lue sur l’écran qui vient de se fermer.
    if (ModalRoute.isCurrentOf(context) == true && !_expanded) _load();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _timer?.cancel();
    _feed.dispose();
    _error.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    _active = state == AppLifecycleState.resumed;
    if (_active) _load();
  }

  Future<void> _load() async {
    if (!mounted ||
        !_active ||
        (!_expanded && ModalRoute.isCurrentOf(context) != true)) {
      return;
    }
    final request = ++_request;
    try {
      final result = await Services.of(context).events.notifications
          .load(expanded: _expanded);
      if (!mounted || request != _request) return;
      _error.value = null;
      _feed.value = result;
    } on ApiException catch (e) {
      if (!mounted || request != _request) return;
      if (e.isUnauthorized) return widget.expired();
      _error.value = e.message;
    }
  }

  Future<void> _open() async {
    _expanded = true;
    _feed.value = null;
    _error.value = null;
    _load();
    final chat = await Navigator.of(context).push<UnreadChat>(
      MaterialPageRoute(
        builder: (_) => _InboxPage(
          feed: _feed,
          error: _error,
          refresh: _load,
          expired: widget.expired,
        ),
      ),
    );
    if (!mounted) return;
    _expanded = false;
    _request++;
    if (chat != null) {
      await Navigator.of(context).push<void>(
        MaterialPageRoute(
          builder: (_) =>
              EventChatScreen(eventId: chat.eventId, title: chat.title),
        ),
      );
    }
    if (!mounted || ModalRoute.isCurrentOf(context) != true) return;
    _load();
    await widget.refreshEvents();
  }

  @override
  Widget build(BuildContext context) {
    return ValueListenableBuilder(
      valueListenable: _feed,
      builder: (_, inbox, _) {
        final count = inbox?.total ?? 0;
        return IconButton(
          tooltip: 'Notifications',
          onPressed: _open,
          icon: Badge(
            backgroundColor: const Color(0xffbe2e29),
            textColor: Colors.white,
            isLabelVisible: count > 0,
            label: Text(count > 99 ? '99+' : '$count'),
            child: const Icon(Icons.notifications_outlined),
          ),
        );
      },
    );
  }
}

class _InboxPage extends StatefulWidget {
  const _InboxPage({
    required this.feed,
    required this.error,
    required this.refresh,
    required this.expired,
  });
  final ValueNotifier<NotificationInbox?> feed;
  final ValueNotifier<String?> error;
  final Future<void> Function() refresh;
  final Future<void> Function() expired;

  @override
  State<_InboxPage> createState() => _InboxPageState();
}

class _InboxPageState extends State<_InboxPage> {
  bool _busy = false;

  Future<void> _mark([int? id]) async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      await Services.of(context).events.notifications.markRead(id: id);
      if (mounted) await widget.refresh();
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.isUnauthorized) return widget.expired();
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: Text('Notifications', style: heading(22)),
        actions: [
          IconButton(
            tooltip: 'Actualiser',
            onPressed: widget.refresh,
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),
      body: SafeArea(
        child: ContentWidth(
          child: RefreshIndicator(
            onRefresh: widget.refresh,
            child: ListenableBuilder(
              listenable: Listenable.merge([widget.feed, widget.error]),
              builder: (context, _) {
                final inbox = widget.feed.value;
                final error = widget.error.value;
                return ListView(
                  physics: const AlwaysScrollableScrollPhysics(),
                  padding: const EdgeInsets.all(16),
                  children: [
                    if (error != null) FeedbackBox(error, error: true),
                    if (inbox == null && error == null)
                      const LinearProgressIndicator(),
                    if (inbox != null) ...[
                      if (inbox.chats.isEmpty && inbox.alerts.isEmpty)
                        const Text('Aucune notification pour le moment.'),
                      if (inbox.chats.isNotEmpty)
                        Text('Messages non lus', style: heading(18)),
                      for (final chat in inbox.chats)
                        Card(
                          child: ListTile(
                            leading: const Icon(Icons.chat_bubble_outline),
                            title: Text(chat.title),
                            subtitle: Text(
                              chat.count == 1
                                  ? '1 nouveau message'
                                  : '${chat.count} nouveaux messages',
                            ),
                            trailing: const Icon(Icons.chevron_right),
                            onTap: () => Navigator.of(context).pop(chat),
                          ),
                        ),
                      if (inbox.alerts.isNotEmpty) ...[
                        const SizedBox(height: 16),
                        Text(
                          'Modifications et annulations',
                          style: heading(18),
                        ),
                        if (inbox.unreadAlerts > 0)
                          TextButton(
                            onPressed: _busy ? null : () => _mark(),
                            child: const Text(
                              'Marquer toutes les alertes comme lues',
                            ),
                          ),
                        for (final alert in inbox.alerts) _alert(alert),
                      ],
                    ],
                  ],
                );
              },
            ),
          ),
        ),
      ),
    );
  }

  Widget _alert(EventAlert alert) {
    final local = MaterialLocalizations.of(context);
    final date = local.formatShortDate(alert.createdAt);
    final time = local.formatTimeOfDay(
      TimeOfDay.fromDateTime(alert.createdAt),
      alwaysUse24HourFormat: true,
    );
    return Card(
      color: alert.read ? Colors.white : AppColors.turfBg,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              alert.cancelled ? 'Rencontre annulée' : 'Rencontre modifiée',
              style: const TextStyle(fontWeight: FontWeight.bold),
            ),
            Text(
              '$date · $time',
              style: const TextStyle(color: AppColors.inkSoft),
            ),
            const SizedBox(height: 6),
            Text(alert.message),
            if (!alert.read)
              TextButton(
                onPressed: _busy ? null : () => _mark(alert.id),
                child: const Text('Marquer comme lue'),
              ),
          ],
        ),
      ),
    );
  }
}
