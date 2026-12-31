import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';
import '../models/event_message.dart';

enum _ChatStatus { loading, ready, error }

class EventChatScreen extends StatefulWidget {
  const EventChatScreen({
    super.key,
    required this.eventId,
    required this.title,
  });

  final int eventId;
  final String title;

  @override
  State<EventChatScreen> createState() => _EventChatScreenState();
}

class _EventChatScreenState extends State<EventChatScreen> {
  final _controller = TextEditingController();
  final _scrollController = ScrollController();
  _ChatStatus _status = _ChatStatus.loading;
  List<EventMessage> _messages = const [];
  String _error = '';
  bool _sending = false;
  int? _me;
  bool _started = false;
  Timer? _timer;
  bool _refreshing = false;
  int _revision = 0;
  int _portraitRequest = 0;
  Set<int> _authors = {};
  DateTime? _checkedAt;
  Map<int, Uint8List> _portraits = {};

  // Per-conversation thumbnails, deduplicated by account, never stored on disk.
  Future<void> _loadPortraits(List<EventMessage> messages) async {
    final ids = messages.map((m) => m.authorId).toSet();
    if (ids.length == _authors.length &&
        ids.containsAll(_authors) &&
        _checkedAt != null &&
        DateTime.now().difference(_checkedAt!) < const Duration(minutes: 1)) {
      return;
    }
    _authors = ids;
    _checkedAt = DateTime.now();
    final request = ++_portraitRequest;
    final service = Services.of(context).events;
    final result = <int, Uint8List>{};
    for (var i = 0; i < ids.length; i += 12) {
      try {
        final batch = await service.portraits(ids.skip(i).take(12).toList());
        for (final row in batch.entries) {
          final bytes = _decodePortrait(row.value);
          if (bytes != null) result[int.parse(row.key)] = bytes;
        }
      } on ApiException {
        // A missing thumbnail must never prevent reading or sending.
      }
      if (!mounted || request != _portraitRequest) return;
    }
    if (mounted) setState(() => _portraits = result);
  }

  void _updatePortrait(int id, Uint8List? bytes) {
    if (!mounted) return;
    _portraitRequest++;
    setState(() {
      if (bytes == null) {
        _portraits.remove(id);
      } else {
        _portraits[id] = bytes;
      }
    });
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started) return;
    _started = true;
    _load();
    _identify();
    _timer = Timer.periodic(const Duration(seconds: 4), (_) => _refresh());
  }

  Future<void> _identify() async {
    try {
      final user = await Services.of(context).profile.fetch();
      if (mounted) setState(() => _me = user.id);
    } on ApiException {
      // La lecture reste possible même si le nom du compte est indisponible.
    }
  }

  @override
  void dispose() {
    _timer?.cancel();
    _controller.dispose();
    _scrollController.dispose();
    super.dispose();
  }

  Future<void> _refresh() async {
    if (!mounted || _refreshing || _sending || _status != _ChatStatus.ready) {
      return;
    }
    if (WidgetsBinding.instance.lifecycleState != AppLifecycleState.resumed ||
        ModalRoute.of(context)?.isCurrent != true) {
      return;
    }
    final revision = _revision;
    _refreshing = true;
    try {
      final messages = await Services.of(context).events
          .fetchMessages(widget.eventId);
      if (!mounted || _revision != revision) return;
      unawaited(_loadPortraits(messages));
      if (messages.length == _messages.length &&
          messages.indexed.every(
            (item) =>
                item.$2.id == _messages[item.$1].id &&
                item.$2.authorLogin == _messages[item.$1].authorLogin,
          )) {
        return;
      }
      final follow =
          !_scrollController.hasClients ||
          _scrollController.position.extentAfter < 100;
      setState(() => _messages = messages);
      if (follow) {
        WidgetsBinding.instance.addPostFrameCallback((_) => _scrollToEnd());
      }
    } on ApiException catch (e) {
      if (!mounted || _revision != revision) return;
      if (e.isUnauthorized) {
        await _sessionExpired();
      } else if (e.status == 403 || e.status == 404) {
        setState(() {
          _messages = const [];
          _status = _ChatStatus.error;
          _error = e.message;
        });
      }
    } finally {
      _refreshing = false;
    }
  }

  Future<void> _load() async {
    _revision++;
    setState(() {
      _status = _ChatStatus.loading;
      _error = '';
    });
    try {
      final messages = await Services.of(context).events
          .fetchMessages(widget.eventId);
      if (!mounted) return;
      unawaited(_loadPortraits(messages));
      setState(() {
        _messages = messages;
        _status = _ChatStatus.ready;
      });
      WidgetsBinding.instance.addPostFrameCallback((_) => _scrollToEnd());
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.isUnauthorized) {
        await _sessionExpired();
        return;
      }
      setState(() {
        _error = e.message;
        _status = _ChatStatus.error;
      });
    }
  }

  Future<void> _sessionExpired() async {
    await Services.of(context).auth.logout();
    if (!mounted) return;
    Navigator.of(context).pushNamedAndRemoveUntil(
      AppRoutes.login,
      (_) => false,
      arguments: 'Ta session a expiré. Reconnecte-toi.',
    );
  }

  Future<void> _send() async {
    final content = _controller.text.trim();
    if (content.isEmpty || _sending) return;

    _revision++;
    setState(() => _sending = true);
    try {
      final message = await Services.of(context).events
          .postMessage(widget.eventId, content);
      if (!mounted) return;
      setState(() {
        _messages = [..._messages, message];
        _controller.clear();
      });
      unawaited(_loadPortraits(_messages));
      WidgetsBinding.instance.addPostFrameCallback((_) => _scrollToEnd());
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.isUnauthorized) {
        await _sessionExpired();
        return;
      }
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  void _scrollToEnd() {
    if (!_scrollController.hasClients) return;
    _scrollController.animateTo(
      _scrollController.position.maxScrollExtent,
      duration: const Duration(milliseconds: 250),
      curve: Curves.easeOut,
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Wordmark()),
      body: ContentWidth(
        child: Column(
          children: [
            if (MediaQuery.viewInsetsOf(context).bottom == 0 &&
                MediaQuery.sizeOf(context).height > 420)
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 4, 16, 6),
                child: SportBanner(
                  title: widget.title,
                  eyebrow: 'Coordination du match',
                  compact: true,
                ),
              )
            else
              Text(
                widget.title,
                style: heading(18),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: 16, vertical: 5),
              child: Align(
                alignment: Alignment.centerLeft,
                child: Text(
                  'Messages',
                  style: TextStyle(fontSize: 17, fontWeight: FontWeight.w800),
                ),
              ),
            ),
            Expanded(child: _buildMessages()),
            _MessageInput(
              controller: _controller,
              sending: _sending,
              onSend: _send,
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildMessages() {
    switch (_status) {
      case _ChatStatus.loading:
        return const Center(child: CircularProgressIndicator());
      case _ChatStatus.error:
        return Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  _error,
                  textAlign: TextAlign.center,
                  style: const TextStyle(color: AppColors.ember),
                ),
                const SizedBox(height: 16),
                OutlinedButton(
                  onPressed: _load,
                  child: const Text('Réessayer'),
                ),
              ],
            ),
          ),
        );
      case _ChatStatus.ready:
        if (_messages.isEmpty) {
          return const Center(
            child: Text(
              'Aucun message. Lance la discussion !',
              style: TextStyle(color: AppColors.inkSoft),
            ),
          );
        }
        return ListView.separated(
          controller: _scrollController,
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
          itemCount: _messages.length,
          separatorBuilder: (_, _) => const SizedBox(height: 10),
          itemBuilder: (_, index) => _MessageBubble(
            message: _messages[index],
            mine: _messages[index].authorId == _me,
            portrait: _portraits[_messages[index].authorId],
            onPortrait: _updatePortrait,
          ),
        );
    }
  }
}

class _MessageInput extends StatelessWidget {
  const _MessageInput({
    required this.controller,
    required this.sending,
    required this.onSend,
  });

  final TextEditingController controller;
  final bool sending;
  final VoidCallback onSend;

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
        child: Row(
          children: [
            Expanded(
              child: TextField(
                key: const Key('chat-message'),
                controller: controller,
                maxLength: 500,
                textInputAction: TextInputAction.send,
                onSubmitted: (_) => onSend(),
                decoration: const InputDecoration(
                  labelText: 'Votre message',
                  hintText: 'Écris un message…',
                  counterText: '',
                ),
              ),
            ),
            const SizedBox(width: 8),
            IconButton.filled(
              key: const Key('chat-send'),
              tooltip: 'Envoyer',
              onPressed: sending ? null : onSend,
              icon: sending
                  ? const SizedBox.square(
                      dimension: 20,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.send),
            ),
          ],
        ),
      ),
    );
  }
}

class _MessageBubble extends StatelessWidget {
  const _MessageBubble({
    required this.message,
    required this.mine,
    required this.portrait,
    required this.onPortrait,
  });
  final Uint8List? portrait;
  final void Function(int, Uint8List?) onPortrait;
  final bool mine;

  final EventMessage message;

  @override
  Widget build(BuildContext context) {
    final time =
        '${message.sentAt.hour.toString().padLeft(2, '0')}:'
        '${message.sentAt.minute.toString().padLeft(2, '0')}';
    return Align(
      alignment: mine ? Alignment.centerRight : Alignment.centerLeft,
      child: Container(
        constraints: BoxConstraints(
          maxWidth: (MediaQuery.sizeOf(context).width * .78).clamp(0, 520),
        ),
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: mine ? AppColors.turfBg : Colors.white,
          borderRadius: BorderRadius.only(
            topLeft: Radius.circular(mine ? 16 : 0),
            topRight: Radius.circular(mine ? 0 : 16),
            bottomLeft: Radius.circular(16),
            bottomRight: Radius.circular(16),
          ),
          border: Border.all(color: AppColors.line),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            InkWell(
              onTap: () => _profileSheet(context, message.authorId, onPortrait),
              child: Padding(
                padding: const EdgeInsets.symmetric(vertical: 5),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    _avatar(message.authorLogin, portrait, 14),
                    const SizedBox(width: 7),
                    Flexible(
                      child: Text(
                        mine ? 'Vous' : message.authorLogin,
                        style: const TextStyle(
                          color: AppColors.court,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 4),
            Text(message.content),
            const SizedBox(height: 4),
            Text(
              time,
              style: const TextStyle(color: AppColors.inkSoft, fontSize: 12),
            ),
          ],
        ),
      ),
    );
  }
}

Uint8List? _decodePortrait(String? data) {
  if (data == null || data.isEmpty) return null;
  try {
    return base64Decode(data);
  } on FormatException {
    return null;
  }
}

Widget _avatar(String login, Uint8List? bytes, double radius) {
  final initial = CircleAvatar(
    radius: radius,
    backgroundColor: AppColors.gold,
    child: Text(
      login.isEmpty ? '?' : login.characters.first.toUpperCase(),
      style: TextStyle(
        fontSize: radius,
        fontWeight: FontWeight.bold,
        color: AppColors.ink,
      ),
    ),
  );
  if (bytes == null) return initial;
  return ClipOval(
    child: Image.memory(
      bytes,
      width: radius * 2,
      height: radius * 2,
      fit: BoxFit.cover,
      excludeFromSemantics: true,
      errorBuilder: (_, _, _) => initial,
    ),
  );
}

void _profileSheet(
  BuildContext context,
  int id,
  void Function(int, Uint8List?) onPortrait,
) {
  final service = Services.of(context).events;
  Future<Map<String, dynamic>> fetch() async {
    try {
      final data = await service.player(id);
      final bytes = _decodePortrait(data['portrait'] as String?);
      if (context.mounted) onPortrait(id, bytes);
      return {...data, 'portrait': bytes};
    } on ApiException catch (e) {
      if (e.status == 404) {
        if (context.mounted) onPortrait(id, null);
        throw ApiException(
          'Fiche indisponible. Chaque membre choisit de partager ou non son profil sportif.',
        );
      }
      rethrow;
    }
  }

  // Start only when FutureBuilder attaches, even for an immediate privacy denial.
  late final future = fetch();
  showModalBottomSheet<void>(
    context: context,
    useSafeArea: true,
    isScrollControlled: true,
    showDragHandle: true,
    builder: (ctx) => SafeArea(
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(22, 0, 22, 22),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            Text('Profil sportif', style: heading(17)),
            const SizedBox(height: 12),
            FutureBuilder<Map<String, dynamic>>(
              future: future,
              builder: (_, snap) {
                if (snap.hasError) {
                  return Text(
                    snap.error is ApiException
                        ? (snap.error as ApiException).message
                        : 'Profil indisponible.',
                  );
                }
                if (!snap.hasData) return const LinearProgressIndicator();
                final p = snap.data!;
                final days = (p['days'] as List)
                    .map(
                      (d) => const [
                        'Dim',
                        'Lun',
                        'Mar',
                        'Mer',
                        'Jeu',
                        'Ven',
                        'Sam',
                      ][d],
                    )
                    .join(' · ');
                return Column(
                  spacing: 8,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        _avatar(p['login'], p['portrait'], 32),
                        const SizedBox(width: 12),
                        Expanded(child: Text(p['login'], style: heading(26))),
                      ],
                    ),
                    Text(
                      [
                        p['sport'],
                        p['level'],
                        p['city'],
                      ].where((v) => v != '').join(' · '),
                    ),
                    if (p['bio'] != '') Text(p['bio']),
                    if (days.isNotEmpty) Text('$days dès ${p['hour']}'),
                    if (p['attendance'] != null)
                      Text(
                        'Présences signalées · ${p['attendance']['attended']} sur ${p['attendance']['total']}',
                      ),
                  ],
                );
              },
            ),
            const SizedBox(height: 16),
            FilledButton(
              onPressed: () => Navigator.pop(ctx),
              child: const Text('Fermer'),
            ),
          ],
        ),
      ),
    ),
  );
}
