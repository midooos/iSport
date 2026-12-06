import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';
import '../models/event.dart';
import '../services/event_service.dart';
import '../widgets/event_card.dart';

enum _Status { loading, ready, error }

/// Liste des événements à venir (GET /api/events), avec filtre par sport
/// et « tirer pour rafraîchir ».
class EventsScreen extends StatefulWidget {
  const EventsScreen({super.key});

  @override
  State<EventsScreen> createState() => _EventsScreenState();
}

class _EventsScreenState extends State<EventsScreen> {
  _Status _status = _Status.loading;
  List<Event> _events = const [];
  String _error = '';
  String _sport = '';

  // Numéro de la dernière demande : si l'utilisateur change de sport pendant un chargement,
  // on ignore l'ancienne réponse pour ne pas afficher la mauvaise liste.
  int _request = 0;
  bool _started = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started) return;
    _started = true;
    _load();
  }

  Future<void> _load({bool showSpinner = true}) async {
    final request = ++_request;
    if (showSpinner) {
      setState(() {
        _status = _Status.loading;
        _error = '';
      });
    }

    try {
      final events = await Services.of(context).events.fetchUpcoming(sport: _sport);
      if (!mounted || request != _request) return;
      setState(() {
        _events = events;
        _status = _Status.ready;
      });
    } on ApiException catch (e) {
      if (!mounted || request != _request) return;
      if (e.isUnauthorized) {
        await _sessionExpired();
        return;
      }
      setState(() {
        _error = e.message;
        _status = _Status.error;
      });
    }
  }

  Future<void> _sessionExpired() async {
    await Services.of(context).auth.logout();
    if (!mounted) return;
    Navigator.of(context).pushReplacementNamed(
      AppRoutes.login,
      arguments: 'Ta session a expiré. Reconnecte-toi.',
    );
  }

  Future<void> _logout() async {
    await Services.of(context).auth.logout();
    if (!mounted) return;
    Navigator.of(context).pushReplacementNamed(AppRoutes.login);
  }

  void _selectSport(String sport) {
    if (sport == _sport) return;
    setState(() => _sport = sport);
    _load();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text(
          'On joue ?',
          style: TextStyle(fontWeight: FontWeight.w800),
        ),
        actions: [
          IconButton(
            tooltip: 'Se déconnecter',
            icon: const Icon(Icons.logout),
            onPressed: _logout,
          ),
        ],
      ),
      body: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          _SportFilter(selected: _sport, onSelected: _selectSport),
          Expanded(child: _buildBody()),
        ],
      ),
    );
  }

  Widget _buildBody() {
    switch (_status) {
      case _Status.loading:
        return const Center(child: CircularProgressIndicator());

      case _Status.error:
        return _CenteredMessage(
          text: _error,
          actionLabel: 'Réessayer',
          onAction: _load,
        );

      case _Status.ready:
        if (_events.isEmpty) {
          return RefreshIndicator(
            onRefresh: () => _load(showSpinner: false),
            child: _sport.isEmpty
                ? const _CenteredMessage(text: 'Aucun événement à venir.')
                : _CenteredMessage(
                    text: 'Aucun événement à venir pour ce sport.',
                    actionLabel: 'Voir tous les sports',
                    onAction: () => _selectSport(''),
                  ),
          );
        }
        return RefreshIndicator(
          onRefresh: () => _load(showSpinner: false),
          child: ListView.separated(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
            itemCount: _events.length + 1,
            separatorBuilder: (_, _) => const SizedBox(height: 12),
            itemBuilder: (context, index) {
              if (index == 0) {
                final count = _events.length;
                return Text(
                  '$count ${count == 1 ? 'événement' : 'événements'}'
                  '${_sport.isEmpty ? '' : ' · $_sport'}',
                  style: const TextStyle(color: AppColors.inkSoft),
                );
              }
              final event = _events[index - 1];
              return EventCard(key: ValueKey(event.id), event: event);
            },
          ),
        );
    }
  }
}

class _SportFilter extends StatelessWidget {
  const _SportFilter({required this.selected, required this.onSelected});

  final String selected;
  final ValueChanged<String> onSelected;

  @override
  Widget build(BuildContext context) {
    final options = ['', ...sports];
    // Peu de sports : une simple rangée qui défile, tous les filtres sont construits d'un coup
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
      child: Row(
        spacing: 8,
        children: [
          for (final sport in options)
            ChoiceChip(
              label: Text(sport.isEmpty ? 'Tous les sports' : sport),
              selected: sport == selected,
              onSelected: (_) => onSelected(sport),
            ),
        ],
      ),
    );
  }
}

/// Message centré, qui reste « tirable » pour rafraîchir.
class _CenteredMessage extends StatelessWidget {
  const _CenteredMessage({required this.text, this.actionLabel, this.onAction});

  final String text;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (context, constraints) => SingleChildScrollView(
        physics: const AlwaysScrollableScrollPhysics(),
        child: ConstrainedBox(
          constraints: BoxConstraints(minHeight: constraints.maxHeight),
          child: Center(
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    text,
                    textAlign: TextAlign.center,
                    style: const TextStyle(color: AppColors.inkSoft, fontSize: 16),
                  ),
                  if (actionLabel != null && onAction != null) ...[
                    const SizedBox(height: 16),
                    OutlinedButton(onPressed: onAction, child: Text(actionLabel!)),
                  ],
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
