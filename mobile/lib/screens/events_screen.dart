import 'dart:typed_data';

import 'play_screen.dart';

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
  final _selected = <String>{};
  Set<int>? _saved;
  bool _updating = false;
  int _saveRevision = 0;
  bool _openOnly = false, _agenda = false, _favorites = false, _evening = false;
  bool get _filtered =>
      _date != null ||
      _location.isNotEmpty ||
      _openOnly ||
      _agenda ||
      _favorites ||
      _evening ||
      _selected.length > 1;
  static String _fold(String s) => s
      .toLowerCase()
      .replaceAll(RegExp('[éèêë]'), 'e')
      .replaceAll(RegExp('[àâä]'), 'a')
      .replaceAll(RegExp('[ïî]'), 'i')
      .replaceAll(RegExp('[ôö]'), 'o')
      .replaceAll(RegExp('[ûùü]'), 'u')
      .replaceAll('ç', 'c');
  List<Event> _visible() {
    final words = _fold(_location).split(RegExp(r'\s+'));
    return _events.where((e) {
      if (_selected.isNotEmpty && !_selected.contains(e.sport)) return false;
      if (_evening && e.startsAt.hour < 18) return false;
      if (_openOnly && (e.isFull || e.remainingPlaces == 0)) return false;
      if (_favorites && !(_saved?.contains(e.id) ?? false)) return false;
      if (_agenda &&
          !e.joined &&
          (_user == null || e.organizerId != _user!.id)) {
        return false;
      }
      final alias = e.sport == 'Running'
          ? 'course jogging footing'
          : e.sport == 'Football'
          ? 'soccer'
          : e.sport == 'Volley-ball'
          ? 'volleyball'
          : '';
      final haystack = _fold(
        [e.sport, e.location, e.title, e.organizerLogin ?? '', alias].join(' '),
      );
      return words.every(haystack.contains);
    }).toList();
  }

  Future<void> _loadSaved([int? id]) async {
    if (_updating) return;
    final request = ++_saveRevision;
    if (id != null) _updating = true;
    try {
      final next = await Services.of(context).events
          .saved(id: id, value: !(_saved?.contains(id) ?? false));
      if (mounted && request == _saveRevision) setState(() => _saved = next);
    } on ApiException catch (e) {
      if (mounted && id != null) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (id != null) _updating = false;
    }
  }

  // Numéro de la dernière demande : si l'utilisateur change de sport pendant un chargement,
  // on ignore l'ancienne réponse pour ne pas afficher la mauvaise liste.
  int _request = 0;
  int _profileRequest = 0;
  User? _user;
  bool _started = false;
  Uint8List? _avatar;
  int _version = 0;
  Future<void> _photo() async {
    final revision = ++_version;
    try {
      final bytes = await Services.of(context).profile.fetchPhoto();
      if (mounted && revision == _version) setState(() => _avatar = bytes);
    } on ApiException {
      /* Le menu reste disponible. */
    }
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started) return;
    _started = true;
    _photo();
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
    if (mounted) {
      _photo();
      await _refreshProfile();
    }
  }

  Future<void> _load({bool showSpinner = true}) async {
    if (!mounted) return;
    if (!showSpinner || _saved == null) _loadSaved();
    final request = ++_request;
    if (showSpinner) {
      setState(() {
        _status = _Status.loading;
        _error = '';
      });
    }

    try {
      final events = await Services.of(context).events
          .fetchUpcoming(sport: _sport, date: _date);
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
    _selected.clear();
    _sport = '';
    _agenda = _evening = _openOnly = _favorites = false;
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
    setState(() {
      if (sport.isEmpty) {
        _selected.clear();
      } else if (!_selected.add(sport)) {
        _selected.remove(sport);
      }
      _sport = _selected.length == 1 ? _selected.single : '';
    });
    _load();
  }

  final _conversation = AssistantThread();

  @override
  Widget build(BuildContext context) {
    final shown = _visible();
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
          PopupMenuButton<String>(
            tooltip: 'Mon compte',
            icon: CircleAvatar(
              radius: 16,
              backgroundColor: AppColors.gold,
              backgroundImage: _avatar == null ? null : MemoryImage(_avatar!),
              child: _avatar == null
                  ? const Icon(
                      Icons.person_outline,
                      color: AppColors.ink,
                      size: 21,
                    )
                  : null,
            ),
            onSelected: (s) {
              if (s == 'profile') {
                _openProfile();
              } else {
                _logout();
              }
            },
            itemBuilder: (_) => const [
              PopupMenuItem(value: 'profile', child: Text('Mon profil')),
              PopupMenuItem(value: 'out', child: Text('Déconnexion')),
            ],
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
              itemCount: 1 + (_status == _Status.ready ? shown.length : 0),
              itemBuilder: (context, index) {
                if (index == 0) return _header(shown.length);
                final event = shown[index - 1];
                return Padding(
                  key: ValueKey(event.id),
                  padding: const EdgeInsets.only(bottom: 12),
                  child: EventCard(
                    event: event,
                    saved: _saved?.contains(event.id) ?? false,
                    onSave: _saved == null ? null : () => _loadSaved(event.id),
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

  Widget _header(int count) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        WelcomeText(
          login: _user?.login,
          builder: (message) => PlayBanner(welcome: message),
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
        _SportFilter(selected: _selected, onSelected: _selectSport),
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            spacing: 7,
            children: [
              if (_saved != null)
                FilterChip(
                  label: const Text('Favoris'),
                  selected: _favorites,
                  onSelected: (v) => setState(() => _favorites = v),
                ),
              FilterChip(
                label: const Text('Mon agenda'),
                selected: _agenda,
                onSelected: (v) => setState(() => _agenda = v),
              ),
              FilterChip(
                label: const Text('Places libres'),
                selected: _openOnly,
                onSelected: (v) => setState(() => _openOnly = v),
              ),
              FilterChip(
                label: const Text('Dès 18 h'),
                selected: _evening,
                onSelected: (v) => setState(() => _evening = v),
              ),
            ],
          ),
        ),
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
      title: const Text('Trouver une rencontre'),
      scrollable: true,
      content: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          TextField(
            controller: _location,
            decoration: const InputDecoration(
              labelText: 'Sport, ville ou joueur',
              hintText: 'Ex. foot Ariana',
            ),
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

  final Set<String> selected;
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
              selected: sport.isEmpty
                  ? selected.isEmpty
                  : selected.contains(sport),
              onSelected: (_) => onSelected(sport),
            ),
        ],
      ),
    );
  }
}
