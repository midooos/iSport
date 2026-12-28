import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../app.dart';
import '../models/event.dart';
import '../models/user.dart';
import '../services/event_service.dart';
import '../widgets/event_card.dart';
import '../widgets/assistant.dart';
import '../widgets/notification_bell.dart';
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
  User? _user;
  bool _started = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started) return;
    _started = true;
    final account = ModalRoute.of(context)?.settings.arguments;
    if (account is User) {
      _user = account;
    } else {
      _refreshProfile();
    }
    _load();
  }

  Future<void> _refreshProfile() async {
    final request = ++_profileRequest;
    User? account;
    try {
      account = await Services.of(context).profile.fetch();
    } on ApiException {
      // La liste reste accessible sans pseudo.
    }
    if (mounted && request == _profileRequest) setState(() => _user = account);
  }

  Future<void> _openProfile() async {
    await Navigator.of(context).pushNamed(AppRoutes.profile);
    if (mounted) await _refreshProfile();
  }

  Future<void> _load({bool showSpinner = true}) async {
    if (!mounted) return;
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
    Navigator.of(context).pushNamedAndRemoveUntil(
      AppRoutes.login,
      (_) => false,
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

  final _conversation = AssistantThread();

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Wordmark(),
        actions: [
          NotificationBell(
            expired: _sessionExpired,
            refreshEvents: () => _load(showSpinner: false),
          ),
          IconButton(
            tooltip: 'Historique et statistiques',
            icon: const Icon(Icons.history),
            onPressed: () => Navigator.pushNamed(context, AppRoutes.history),
          ),
          IconButton(
            tooltip: 'Mon profil',
            icon: const Icon(Icons.account_circle_outlined),
            onPressed: _openProfile,
          ),
          IconButton(
            tooltip: 'Se déconnecter',
            icon: const Icon(Icons.logout),
            onPressed: _logout,
          ),
        ],
      ),
      floatingActionButton: AssistantLauncher(
        thread: _conversation,
        refresh: () => _load(showSpinner: false),
        expired: _sessionExpired,
      ),
      body: SafeArea(
        top: false,
        child: ContentWidth(
          child: RefreshIndicator(
            onRefresh: () => _load(showSpinner: false),
            child: ListView.builder(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.fromLTRB(16, 4, 16, 92),
              itemCount: 1 + (_status == _Status.ready ? _events.length : 0),
              itemBuilder: (context, index) {
                if (index == 0) return _header();
                final event = _events[index - 1];
                return Padding(
                  key: ValueKey(event.id),
                  padding: const EdgeInsets.only(bottom: 12),
                  child: EventCard(
                    event: event,
                    busy: _pendingId == event.id,
                    onParticipation: _pendingId != null
                        ? null
                        : () => _participate(event),
                    onChat:
                        event.joined ||
                            (_user != null && event.organizerId == _user!.id)
                        ? () => _openChat(event)
                        : null,
                  ),
                );
              },
            ),
          ),
        ),
      ),
    );
  }

  Widget _header() {
    final count = _events.length;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        WelcomeText(
          login: _user?.login,
          builder: (message) => SportBanner(
            title: 'On joue ?',
            eyebrow: message,
            subtitle: 'Des matchs proposés par les joueurs près de chez vous.',
          ),
        ),
        const SizedBox(height: 14),
        Row(
          children: [
            Expanded(
              child: Text('Les prochaines rencontres', style: heading(22)),
            ),
            IconButton.filled(
              tooltip: 'Filtrer par date et lieu',
              onPressed: _filters,
              style: IconButton.styleFrom(
                backgroundColor: _filtered ? AppColors.gold : AppColors.forest,
                foregroundColor: _filtered ? AppColors.ink : Colors.white,
              ),
              icon: Icon(_filtered ? Icons.filter_alt : Icons.tune),
            ),
          ],
        ),
        _SportFilter(selected: _sport, onSelected: _selectSport),
        const SizedBox(height: 7),
        if (_status == _Status.loading)
          const LinearProgressIndicator()
        else if (_status == _Status.error) ...[
          FeedbackBox(_error, error: true),
          TextButton(onPressed: _load, child: const Text('Réessayer')),
        ] else if (count == 0) ...[
          const SizedBox(height: 24),
          Text(
            _filtered
                ? 'Aucune rencontre pour ces filtres.'
                : _sport.isEmpty
                ? 'Aucun événement à venir.'
                : 'Aucun événement à venir pour ce sport.',
            textAlign: TextAlign.center,
            style: const TextStyle(color: AppColors.inkSoft),
          ),
          if (_filtered || _sport.isNotEmpty)
            TextButton(
              onPressed: _clearFilters,
              child: Text(
                _filtered ? 'Effacer les filtres' : 'Voir tous les sports',
              ),
            ),
        ] else
          Row(
            children: [
              Expanded(
                child: Text(
                  '$count ${count == 1 ? 'événement' : 'événements'}'
                  '${_sport.isEmpty ? '' : ' · $_sport'}'
                  '${_date == null ? '' : ' · ${_formatDay(_date!)}'}'
                  '${_location.isEmpty ? '' : ' · $_location'}',
                  style: const TextStyle(color: AppColors.inkSoft),
                ),
              ),
              if (_filtered)
                IconButton(
                  tooltip: 'Effacer les filtres',
                  icon: const Icon(Icons.close),
                  onPressed: _clearFilters,
                ),
            ],
          ),
        const SizedBox(height: 10),
      ],
    );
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
            decoration: const InputDecoration(labelText: 'Ville ou lieu'),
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
      padding: const EdgeInsets.symmetric(vertical: 4),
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
