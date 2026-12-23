import 'package:intl/intl.dart' show DateFormat;
import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';
import '../models/activity_summary.dart';
import '../models/event.dart';

enum _HistoryStatus { loading, ready, error }

class HistoryScreen extends StatefulWidget {
  const HistoryScreen({super.key});

  @override
  State<HistoryScreen> createState() => _HistoryScreenState();
}

class _HistoryScreenState extends State<HistoryScreen> {
  _HistoryStatus _status = _HistoryStatus.loading;
  List<Event> _history = const [];
  ActivitySummary? _summary;
  String _error = '';
  bool _started = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started) return;
    _started = true;
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _status = _HistoryStatus.loading;
      _error = '';
    });
    try {
      final activity = Services.of(context).activity;
      final results = await Future.wait([
        activity.fetchHistory(),
        activity.fetchAnalytics(),
      ]);
      if (!mounted) return;
      setState(() {
        _history = results[0] as List<Event>;
        _summary = results[1] as ActivitySummary;
        _status = _HistoryStatus.ready;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.isUnauthorized) {
        await _sessionExpired();
        return;
      }
      setState(() {
        _error = e.message;
        _status = _HistoryStatus.error;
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

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Wordmark()),
      body: SafeArea(top: false, child: ContentWidth(child: _buildBody())),
    );
  }

  Widget _buildBody() {
    switch (_status) {
      case _HistoryStatus.loading:
        return const Center(child: CircularProgressIndicator());
      case _HistoryStatus.error:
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
      case _HistoryStatus.ready:
        return RefreshIndicator(
          onRefresh: _load,
          child: ListView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 24),
            children: [
              const SportBanner(
                title: 'Historique et statistiques',
                subtitle: 'Retrouve tes rencontres et ton activité.',
                photo: 'tennis',
                compact: true,
              ),
              const SizedBox(height: 18),
              Text('Mon activité', style: heading(22)),
              const SizedBox(height: 12),
              _Statistics(summary: _summary!),
              const SizedBox(height: 24),
              Text('Événements passés', style: heading(22)),
              const SizedBox(height: 12),
              if (_history.isEmpty)
                const Padding(
                  padding: EdgeInsets.symmetric(vertical: 24),
                  child: Text(
                    'Aucun événement passé.',
                    textAlign: TextAlign.center,
                    style: TextStyle(color: AppColors.inkSoft),
                  ),
                )
              else
                for (final event in _history) ...[
                  _HistoryEvent(event: event),
                  const SizedBox(height: 10),
                ],
            ],
          ),
        );
    }
  }
}

class _Statistics extends StatelessWidget {
  const _Statistics({required this.summary});

  final ActivitySummary summary;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        LayoutBuilder(
          builder: (context, box) {
            final columns =
                box.maxWidth >= 340 * MediaQuery.textScalerOf(context).scale(1)
                ? 3
                : 1;
            final width = (box.maxWidth - (columns - 1) * 8) / columns;
            return Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final (label, count) in [
                  ('Inscriptions', summary.joined),
                  ('Commencés', summary.completed),
                  ('Organisés', summary.created),
                ])
                  SizedBox(
                    width: width,
                    child: _StatCard(label: label, value: count),
                  ),
              ],
            );
          },
        ),
        const SizedBox(height: 10),
        const Text(
          'Une inscription ne confirme pas ta présence.',
          style: TextStyle(color: AppColors.inkSoft, fontSize: 13),
        ),
        if (summary.bySport.isNotEmpty) ...[
          const SizedBox(height: 20),
          _Distribution(title: 'Par sport', values: summary.bySport),
        ],
        if (summary.byMonth.isNotEmpty) ...[
          const SizedBox(height: 20),
          _Distribution(title: 'Par mois', values: summary.byMonth),
        ],
      ],
    );
  }
}

class _StatCard extends StatelessWidget {
  const _StatCard({required this.label, required this.value});

  final String label;
  final int value;

  @override
  Widget build(BuildContext context) {
    return Card(
      color: Colors.white,
      elevation: 0,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(14),
        side: const BorderSide(color: Color(0xFFDCE5DC)),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('$value', style: heading(28)),
            Text(
              label,
              style: const TextStyle(fontSize: 13, color: AppColors.inkSoft),
            ),
          ],
        ),
      ),
    );
  }
}

class _Distribution extends StatelessWidget {
  const _Distribution({required this.title, required this.values});

  final String title;
  final Map<String, int> values;

  String _label(String key) {
    if (title != 'Par mois') return key;
    final date = DateTime.tryParse('$key-01');
    return date == null ? key : DateFormat.yMMMM('fr').format(date);
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          title,
          style: const TextStyle(
            fontWeight: FontWeight.w700,
            color: AppColors.ink,
          ),
        ),
        const SizedBox(height: 8),
        for (final entry in values.entries)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 3),
            child: Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                Expanded(child: Text(_label(entry.key))),
                Text(
                  '${entry.value}',
                  style: const TextStyle(fontWeight: FontWeight.w700),
                ),
              ],
            ),
          ),
      ],
    );
  }
}

class _HistoryEvent extends StatelessWidget {
  const _HistoryEvent({required this.event});

  final Event event;

  @override
  Widget build(BuildContext context) {
    final date = event.startsAt;
    final time = sportTime(date);
    return Card(
      color: Colors.white,
      elevation: 0,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(14),
        side: const BorderSide(color: Color(0xFFDCE5DC)),
      ),
      child: ListTile(
        isThreeLine: true,
        leading: FittedBox(child: DateBadge(date)),
        title: Text(
          event.title,
          style: const TextStyle(fontWeight: FontWeight.w800),
        ),
        subtitle: Text(
          '${event.sport} · ${event.location} · '
          '${date.day}/${date.month}/${date.year} à $time',
        ),
      ),
    );
  }
}
