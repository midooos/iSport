import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';
import '../models/event.dart';
import '../services/event_service.dart';
import '../widgets/event_card.dart';
import '../widgets/welcome_text.dart';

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
  DateTime? _date;
  String _location = '';
  int? _pendingId;
  bool get _filtered => _date != null || _location.isNotEmpty;

  // Numéro de la dernière demande : si l'utilisateur change de sport pendant un chargement,
  // on ignore l'ancienne réponse pour ne pas afficher la mauvaise liste.
  int _request = 0;
  int _profileRequest = 0;
  String? _login;
  bool _started = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started) return;
    _started = true;
    final login = ModalRoute.of(context)?.settings.arguments;
    if (login is String) {
      _login = login;
    } else {
      _refreshLogin();
    }
    _load();
  }

  Future<void> _refreshLogin() async {
    final request = ++_profileRequest;
    String? login;
    try {
      login = (await Services.of(context).profile.fetch()).login;
    } on ApiException {
      // La liste reste accessible avec une salutation sans pseudo.
    }
    if (mounted && request == _profileRequest) setState(() => _login = login);
  }

  Future<void> _openProfile() async {
    await Navigator.of(context).pushNamed(AppRoutes.profile);
    if (mounted) await _refreshLogin();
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
      final events = await Services.of(context).events
          .fetchUpcoming(sport: _sport, date: _date, location: _location);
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

  Future<void> _participate(Event event) async {
    if (_pendingId != null) return;
    final service = Services.of(context).events;
    final initialRequest = _request;
    setState(() => _pendingId = event.id);
    try {
      final updated = event.joined
          ? await service.leave(event.id)
          : await service.join(event.id);
      if (!mounted) return;
      if (_request != initialRequest) {
        await _load(showSpinner: false);
      } else {
        setState(() {
          _events = [
            for (final item in _events) item.id == updated.id ? updated : item,
          ];
        });
      }
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.isUnauthorized) {
        await _sessionExpired();
        return;
      }
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(e.message)));
      if (e.status == 404 || e.status == 409) await _load(showSpinner: false);
    } finally {
      if (mounted) setState(() => _pendingId = null);
    }
  }

  void _openChat(Event event) {
    Navigator.of(context).pushNamed(AppRoutes.chat, arguments: event);
  }

  void _clearFilters() {
    _date = null;
    _location = '';
    _sport = '';
    _load();
  }

  Future<void> _filters() async {
    final result = await showDialog<({DateTime? day, String location})>(
      context: context,
      builder: (_) => _Filters(day: _date, location: _location),
    );
    if (!mounted || result == null) return;
    _date = result.day;
    _location = result.location;
    _load();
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
            tooltip: 'Filtrer par date et lieu',
            icon: Icon(
              _filtered ? Icons.filter_alt : Icons.filter_alt_outlined,
            ),
            onPressed: _filters,
          ),
          IconButton(
            tooltip: 'Historique et statistiques',
            icon: const Icon(Icons.history),
            onPressed: () => Navigator.of(context).pushNamed(AppRoutes.history),
          ),
          IconButton(
            tooltip: 'Mon profil',
            icon: const Icon(Icons.person),
            onPressed: _openProfile,
          ),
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
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
            child: WelcomeText(login: _login),
          ),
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
            child: _filtered
                ? _CenteredMessage(
                    text: 'Aucune rencontre pour ces filtres.',
                    actionLabel: 'Effacer les filtres',
                    onAction: _clearFilters,
                  )
                : _sport.isEmpty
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
                  '${_sport.isEmpty ? '' : ' · $_sport'}'
                  '${_date == null ? '' : ' · ${_formatDay(_date!)}'}'
                  '${_location.isEmpty ? '' : ' · $_location'}',
                  style: const TextStyle(color: AppColors.inkSoft),
                );
              }
              final event = _events[index - 1];
              return EventCard(
                key: ValueKey(event.id),
                event: event,
                busy: _pendingId == event.id,
                onParticipation: _pendingId != null
                    ? null
                    : () => _participate(event),
                onChat: () => _openChat(event),
              );
            },
          ),
        );
    }
  }
}

String _formatDay(DateTime day) => '${day.day}/${day.month}/${day.year}';

class _Filters extends StatefulWidget {
  const _Filters({required this.day, required this.location});
  final DateTime? day;
  final String location;

  @override
  State<_Filters> createState() => _FiltersState();
}

class _FiltersState extends State<_Filters> {
  late DateTime? _day = widget.day;
  late final _location = TextEditingController(text: widget.location);

  @override
  void dispose() {
    _location.dispose();
    super.dispose();
  }

  Future<void> _pick() async {
    final today = DateUtils.dateOnly(DateTime.now());
    final selected = await showDatePicker(
      context: context,
      initialDate: _day != null && !_day!.isBefore(today) ? _day : today,
      firstDate: today,
      lastDate: DateTime(today.year + 10, 12, 31),
      helpText: 'Date de la rencontre',
      cancelText: 'Annuler',
      confirmText: 'Choisir',
    );
    if (mounted && selected != null) setState(() => _day = selected);
  }

  void _apply() {
    Navigator.pop(context, (day: _day, location: _location.text.trim()));
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Date et lieu'),
      scrollable: true,
      content: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          TextField(
            controller: _location,
            decoration: const InputDecoration(labelText: 'Lieu'),
            textInputAction: TextInputAction.search,
            onSubmitted: (_) => _apply(),
          ),
          TextButton.icon(
            onPressed: _pick,
            icon: const Icon(Icons.calendar_today),
            label: Text(_day == null ? 'Choisir une date' : _formatDay(_day!)),
          ),
        ],
      ),
      actions: [
        TextButton(
          onPressed: () {
            _location.clear();
            setState(() => _day = null);
          },
          child: const Text('Effacer'),
        ),
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: const Text('Annuler'),
        ),
        FilledButton(onPressed: _apply, child: const Text('Rechercher')),
      ],
    );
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
                    style: const TextStyle(
                      color: AppColors.inkSoft,
                      fontSize: 16,
                    ),
                  ),
                  if (actionLabel != null && onAction != null) ...[
                    const SizedBox(height: 16),
                    OutlinedButton(
                      onPressed: onAction,
                      child: Text(actionLabel!),
                    ),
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
