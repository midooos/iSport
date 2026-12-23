import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';
import '../models/event.dart';
import '../models/event_message.dart';

enum _ChatStatus { loading, ready, error }

class EventChatScreen extends StatefulWidget {
  const EventChatScreen({super.key, required this.event});

  final Event event;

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

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started) return;
    _started = true;
    _load();
    _identify();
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
    _controller.dispose();
    _scrollController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _status = _ChatStatus.loading;
      _error = '';
    });
    try {
      final messages = await Services.of(context).events
          .fetchMessages(widget.event.id);
      if (!mounted) return;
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

    setState(() => _sending = true);
    try {
      final message = await Services.of(context).events
          .postMessage(widget.event.id, content);
      if (!mounted) return;
      setState(() {
        _messages = [..._messages, message];
        _controller.clear();
      });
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
                  title: widget.event.title,
                  eyebrow: 'Coordination du match',
                  compact: true,
                ),
              )
            else
              Text(
                widget.event.title,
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
  const _MessageBubble({required this.message, required this.mine});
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
            Text(
              mine ? 'Vous' : message.authorLogin,
              style: const TextStyle(
                color: AppColors.court,
                fontWeight: FontWeight.w700,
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
