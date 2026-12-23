import 'package:intl/intl.dart' show DateFormat;
import 'package:material_ui/material_ui.dart';

import '../app.dart';
import '../api/api_client.dart';
import '../services/activity_service.dart';

/// Durée de vie limitée au tableau de bord de la session courante.
class AssistantThread {
  final turns = <({String question, AssistantAnswer answer})>[];
  AssistantAnswer? get latest => turns.lastOrNull?.answer;
}

class AssistantLauncher extends StatelessWidget {
  const AssistantLauncher({
    super.key,
    required this.thread,
    required this.refresh,
    required this.expired,
  });
  final AssistantThread thread;
  final Future<void> Function() refresh, expired;

  @override
  Widget build(BuildContext context) => FloatingActionButton(
    shape: const CircleBorder(),
    tooltip: 'Assistant iSport',
    backgroundColor: AppColors.ink,
    foregroundColor: AppColors.gold,
    onPressed: () => showModalBottomSheet<void>(
      context: context,
      backgroundColor: Colors.white,
      useSafeArea: true,
      isScrollControlled: true,
      clipBehavior: Clip.antiAlias,
      constraints: const BoxConstraints(maxWidth: 560),
      builder: (sheet) => Padding(
        padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(sheet).bottom),
        child: FractionallySizedBox(
          heightFactor: .9,
          child: _Assistant(launcher: this),
        ),
      ),
    ),
    child: const CustomPaint(size: Size.square(28), painter: _Sparkles()),
  );
}

// Les deux étoiles du bouton du site, dans le même repère de 24 × 24.
class _Sparkles extends CustomPainter {
  const _Sparkles();
  @override
  void paint(Canvas canvas, Size size) {
    final stars = Path()
      ..moveTo(9.5, 4.5)
      ..cubicTo(10.8, 11.2, 11.8, 12.2, 18.5, 13.5)
      ..cubicTo(11.8, 14.8, 10.8, 15.8, 9.5, 22.5)
      ..cubicTo(8.2, 15.8, 7.2, 14.8, .5, 13.5)
      ..cubicTo(7.2, 12.2, 8.2, 11.2, 9.5, 4.5)
      ..close()
      ..moveTo(18.6, .5)
      ..cubicTo(19.3, 4.1, 19.9, 4.7, 23.5, 5.4)
      ..cubicTo(19.9, 6.1, 19.3, 6.7, 18.6, 10.3)
      ..cubicTo(17.9, 6.7, 17.3, 6.1, 13.7, 5.4)
      ..cubicTo(17.3, 4.7, 17.9, 4.1, 18.6, .5)
      ..close();
    canvas.save();
    canvas.scale(size.width / 24, size.height / 24);
    canvas.drawPath(stars, Paint()..color = AppColors.gold);
    canvas.restore();
  }

  @override
  bool shouldRepaint(_Sparkles oldDelegate) => false;
}

class _Assistant extends StatefulWidget {
  const _Assistant({required this.launcher});
  final AssistantLauncher launcher;
  @override
  State<_Assistant> createState() => _AssistantState();
}

class _AssistantState extends State<_Assistant> {
  final _input = TextEditingController();
  final _scroll = ScrollController();
  final _latest = GlobalKey();
  AssistantThread get _thread => widget.launcher.thread;
  String? _error, _notice, _pending;
  bool get _busy => _pending != null;

  @override
  void dispose() {
    _scroll.dispose();
    _input.dispose();
    super.dispose();
  }

  void _bottom() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!_scroll.hasClients) return;
      final latest = _latest.currentContext;
      if (latest != null && _pending == null && _error == null) {
        Scrollable.ensureVisible(latest);
      } else {
        _scroll.jumpTo(_scroll.position.maxScrollExtent);
      }
    });
  }

  @override
  void initState() {
    super.initState();
    _bottom();
  }

  Future<void> _ask(String input, {Suggestion? join}) async {
    final text = input.trim();
    if (_busy || text.isEmpty) return;
    final services = Services.of(context);
    final previous = _thread.turns.reversed
        .take(3)
        .map((t) => t.question)
        .toList()
        .reversed
        .toList();
    final filters = _thread.latest?.context;
    final refresh = text == 'Actualiser' && filters != null;
    setState(() {
      _pending = text;
      _error = null;
      _notice = null;
    });
    _bottom();
    try {
      if (join != null) {
        final reload = widget.launcher.refresh;
        await services.events.join(join.event.id);
        await reload();
        if (!mounted) return;
        setState(() {
          _notice = 'Inscription confirmée pour ${join.event.title}.';
        });
      }
      final answer = await services.activity.ask(text, filters, previous);
      if (!mounted) return;
      setState(() {
        final question = refresh ? _thread.turns.removeLast().question : text;
        _thread.turns.add((question: question, answer: answer));
        if (_thread.turns.length > 12) _thread.turns.removeAt(0);
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.isUnauthorized) {
        Navigator.pop(context);
        await widget.launcher.expired();
        return;
      }
      setState(() {
        _error = e.message;
        if (!refresh && _input.text.isEmpty) _input.text = text;
      });
    } finally {
      if (mounted) {
        setState(() {
          _pending = null;
        });
        _bottom();
      }
    }
  }

  void _send() {
    if (_busy || _input.text.trim().isEmpty) return;
    final text = _input.text;
    _input.clear();
    _ask(text);
  }

  Widget _message(String text, {bool mine = false, Key? key}) => Align(
    key: key,
    alignment: mine ? Alignment.centerRight : Alignment.centerLeft,
    child: Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      margin: const EdgeInsets.only(top: 10),
      decoration: BoxDecoration(
        color: mine ? AppColors.forest : AppColors.chalk,
        borderRadius: BorderRadius.circular(15),
      ),
      child: Text(
        text,
        style: TextStyle(
          color: mine ? Colors.white : AppColors.ink,
          height: 1.4,
        ),
      ),
    ),
  );

  @override
  Widget build(BuildContext context) {
    final answer = _thread.latest;
    const periods = {
      'TODAY': 'Aujourd’hui',
      'WEEK': 'Cette semaine',
      'MONTH': 'Ce mois',
    };
    final keyboard = MediaQuery.viewInsetsOf(context).bottom > 0;
    return SafeArea(
      top: false,
      child: Column(
        children: [
          Padding(
            padding: const EdgeInsets.only(left: 18, right: 6),
            child: Row(
              children: [
                Expanded(
                  child: Text(
                    'Assistant iSport',
                    style: heading(20),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
                IconButton(
                  tooltip: 'Nouvelle conversation',
                  onPressed: _busy
                      ? null
                      : () => setState(() {
                          _thread.turns.clear();
                          _input.clear();
                          _error = null;
                          _notice = null;
                        }),
                  icon: const Icon(Icons.refresh),
                ),
                IconButton(
                  tooltip: 'Fermer l’assistant',
                  onPressed: () => Navigator.pop(context),
                  icon: const Icon(Icons.close),
                ),
              ],
            ),
          ),
          const Divider(height: 1),
          Expanded(
            child: SingleChildScrollView(
              controller: _scroll,
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text('On joue où ?', style: heading(25)),
                  const SizedBox(height: 6),
                  const Text(
                    'Dis-moi quel sport te tente, où et quand. Je peux aussi te montrer ton activité.',
                  ),
                  if (_thread.turns.isEmpty)
                    Align(
                      alignment: Alignment.centerLeft,
                      child: TextButton(
                        onPressed: _busy
                            ? null
                            : () => _ask('Padel à Ariana après 18h'),
                        child: const Text('Padel à Ariana après 18h'),
                      ),
                    ),
                  for (final t in _thread.turns) ...[
                    _message(
                      t.question,
                      mine: true,
                      key: t == _thread.turns.last ? _latest : null,
                    ),
                    _message(t.answer.text),
                    Text(
                      switch (t.answer.engine) {
                        'OLLAMA' => 'Ollama',
                        'GROK' => 'Grok',
                        'LOCAL' => 'Mode direct',
                        _ => '',
                      },
                      style: const TextStyle(
                        color: AppColors.inkSoft,
                        fontSize: 12,
                      ),
                    ),
                  ],
                  if (_pending != null) ...[
                    _message(_pending!, mine: true),
                    const LinearProgressIndicator(),
                  ],
                  if (_notice != null) FeedbackBox(_notice!),
                  if (_error != null) FeedbackBox(_error!, error: true),
                  if (!_busy && answer != null) ...[
                    if (answer.period != null) ...[
                      Wrap(
                        spacing: 4,
                        children: [
                          for (final p in periods.entries)
                            ChoiceChip(
                              selected: answer.context?['period'] == p.key,
                              onSelected: (_) =>
                                  _ask('Mon activité ${p.value.toLowerCase()}'),
                              label: Text(p.value),
                            ),
                        ],
                      ),
                      _Totals(answer.period!),
                    ],
                    if (_notice == null || _error == null)
                      for (final item in answer.matches)
                        Card(
                          margin: const EdgeInsets.only(top: 10),
                          child: Padding(
                            padding: const EdgeInsets.all(14),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(item.event.title, style: heading(18)),
                                Text(
                                  '${item.event.sport} · ${item.event.location}',
                                ),
                                Text(
                                  '${DateFormat.yMMMd('fr').format(item.event.startsAt)} à ${sportTime(item.event.startsAt)}',
                                ),
                                Text(
                                  item.reason,
                                  style: const TextStyle(
                                    color: AppColors.inkSoft,
                                  ),
                                ),
                                const SizedBox(height: 8),
                                FilledButton(
                                  onPressed:
                                      item.event.joined || item.event.isFull
                                      ? null
                                      : () => _ask('Actualiser', join: item),
                                  child: Text(
                                    item.event.joined ? 'Inscrit' : 'Rejoindre',
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                    if (answer.context != null)
                      TextButton.icon(
                        onPressed: () => _ask('Actualiser'),
                        icon: const Icon(Icons.refresh),
                        label: const Text('Actualiser'),
                      ),
                  ],
                ],
              ),
            ),
          ),
          if (!keyboard)
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(
                children: [
                  for (final label in ['Trouver une rencontre', 'Mon activité'])
                    TextButton(
                      onPressed: _busy ? null : () => _ask(label),
                      child: Text(label),
                    ),
                ],
              ),
            ),
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 4, 12, 10),
            child: Row(
              children: [
                Expanded(
                  child: TextField(
                    controller: _input,
                    enabled: !_busy,
                    maxLength: 400,
                    decoration: const InputDecoration(
                      hintText: 'Écris ton message…',
                      counterText: '',
                    ),
                    textInputAction: TextInputAction.send,
                    onSubmitted: (_) => _send(),
                  ),
                ),
                const SizedBox(width: 6),
                IconButton.filled(
                  tooltip: 'Envoyer',
                  onPressed: _busy ? null : _send,
                  icon: const Icon(Icons.send),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _Totals extends StatelessWidget {
  const _Totals(this.period);
  final ActivityPeriod period;
  @override
  Widget build(BuildContext context) {
    final date = DateFormat.yMMMd('fr');
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          period.first == period.last
              ? date.format(period.first)
              : '${date.format(period.first)} – ${date.format(period.last)}',
        ),
        for (final (label, count) in [
          ('Mes inscriptions', period.registered),
          ('J’organise', period.organized),
        ])
          ListTile(
            contentPadding: EdgeInsets.zero,
            title: Text(label),
            trailing: Text('${count.total}', style: heading(23)),
            subtitle: Text(
              '${count.started} déjà commencé${count.started <= 1 ? '' : 's'} · ${count.upcoming} à venir',
            ),
          ),
        const Text(
          'Une inscription ne confirme pas ta présence.',
          style: TextStyle(color: AppColors.inkSoft),
        ),
      ],
    );
  }
}
