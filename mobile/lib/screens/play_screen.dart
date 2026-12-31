import 'dart:async';

import 'package:flutter/services.dart' show Clipboard, ClipboardData;
import 'package:material_ui/material_ui.dart';

import '../app.dart';
import '../api/api_client.dart';

typedef _Row = Map<String, dynamic>;
const _formats = {
  'Football': 5,
  'Padel': 2,
  'Basketball': 3,
  'Tennis': 1,
  'Volley-ball': 6,
};
String _iso(DateTime d) => d.toIso8601String().substring(0, 16);
String _date(String s) =>
    '${s.substring(8, 10)}/${s.substring(5, 7)} · ${s.substring(11, 16)}';
String _fold(String s) => s
    .trim()
    .toLowerCase()
    .replaceAll(RegExp('[éèëê]'), 'e')
    .replaceAll(RegExp('[àâä]'), 'a')
    .replaceAll(RegExp('[ïî]'), 'i')
    .replaceAll(RegExp('[ôö]'), 'o')
    .replaceAll(RegExp('[üûù]'), 'u')
    .replaceAll('ç', 'c');
String _share(int id) => 'https://isport-equipe3-9498.pages.dev/?partie=$id';

class PlayBanner extends StatelessWidget {
  const PlayBanner({super.key, required this.welcome});
  final String welcome;
  @override
  Widget build(BuildContext context) => Container(
    decoration: BoxDecoration(
      color: AppColors.forest,
      borderRadius: BorderRadius.circular(22),
      image: const DecorationImage(
        image: AssetImage('assets/home/football.webp'),
        fit: BoxFit.cover,
      ),
    ),
    clipBehavior: Clip.antiAlias,
    child: DecoratedBox(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          colors: [Color(0xff062f28), Color(0xe5063529), Color(0x41072b22)],
          stops: [0, .49, 1],
        ),
      ),
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              welcome,
              style: const TextStyle(
                color: AppColors.gold,
                fontWeight: FontWeight.w800,
              ),
            ),
            Text('On joue ?', style: heading(32, color: Colors.white)),
            const Text(
              'Viens en solo ou avec tes amis.\nOn vous garde dans la même équipe.',
              style: TextStyle(color: Colors.white, fontSize: 14),
            ),
            const SizedBox(height: 10),
            FilledButton.icon(
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.gold,
                foregroundColor: AppColors.ink,
              ),
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute<void>(builder: (_) => const PlayScreen()),
              ),
              icon: const Icon(Icons.sports_soccer, size: 19),
              label: const Text('Jouer ce soir'),
            ),
          ],
        ),
      ),
    ),
  );
}

// Each cluster is one party. Outlines are places still available.
class _Pitch extends StatelessWidget {
  const _Pitch(this.game);
  final _Row game;
  @override
  Widget build(BuildContext context) {
    final teams = game['teams'] as List;
    final half = game['capacity'] ~/ 2;
    Widget team(int index) {
      final groups = (teams[index] as List).cast<int>();
      final total = groups.fold(0, (i, n) => i + n);
      final color = index == 0 ? AppColors.gold : Colors.white;
      return Expanded(
        child: Column(
          children: [
            Text(
              '${index == 0 ? 'A' : 'B'}  $total/$half',
              style: TextStyle(color: color, fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 6),
            Wrap(
              spacing: 5,
              runSpacing: 6,
              alignment: WrapAlignment.center,
              children: [
                for (final n in groups)
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 7,
                      vertical: 4,
                    ),
                    decoration: BoxDecoration(
                      color: color,
                      borderRadius: BorderRadius.circular(20),
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(
                          Icons.people_alt_outlined,
                          color: AppColors.ink,
                          size: 16,
                        ),
                        Text(
                          ' $n',
                          style: const TextStyle(
                            fontWeight: FontWeight.bold,
                            color: AppColors.ink,
                          ),
                        ),
                      ],
                    ),
                  ),
                for (int i = total; i < half; i++)
                  const Icon(
                    Icons.add_circle_outline,
                    color: Color(0xffc6e6d4),
                    size: 23,
                  ),
              ],
            ),
          ],
        ),
      );
    }

    return Container(
      padding: const EdgeInsets.all(7),
      decoration: BoxDecoration(
        gradient: const LinearGradient(
          colors: [AppColors.forest, AppColors.turf],
        ),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Container(
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(10),
          border: Border.all(color: Colors.white38),
        ),
        child: IntrinsicHeight(
          child: Row(
            children: [
              team(0),
              SizedBox(
                width: 29,
                height: 94,
                child: Stack(
                  alignment: Alignment.center,
                  children: [
                    const VerticalDivider(color: Colors.white38, width: 1),
                    Container(
                      width: 28,
                      height: 28,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        border: Border.all(color: Colors.white38),
                      ),
                    ),
                  ],
                ),
              ),
              team(1),
            ],
          ),
        ),
      ),
    );
  }
}

class PlayScreen extends StatefulWidget {
  const PlayScreen({super.key});
  @override
  State<PlayScreen> createState() => _PlayState();
}

class _PlayState extends State<PlayScreen> {
  final _city = TextEditingController(),
      _budget = TextEditingController(text: '15'),
      _code = TextEditingController();
  final _scroll = ScrollController();
  _Row? board;
  int seats = 1, side = 5;
  int? invite;
  String sport = 'Football', error = '';
  bool mine = false, busy = false;
  Timer? timer;
  DateTime? when;
  int get budget => int.tryParse(_budget.text) ?? -1;
  List<_Row> rows(String key) => (board![key] as List).cast<_Row>();
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _load();
    });
    timer = Timer.periodic(const Duration(seconds: 25), (_) {
      if (mounted && ModalRoute.of(context)?.isCurrent == true && !busy) {
        _load();
      }
    });
  }

  @override
  void dispose() {
    timer?.cancel();
    _city.dispose();
    _budget.dispose();
    _code.dispose();
    _scroll.dispose();
    super.dispose();
  }

  void _note(String message) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(message)));
  }

  Future<void> _load([_Row? action]) async {
    if (busy) return;
    final api = Services.of(context).events;
    setState(() => busy = true);
    bool saved = false;
    try {
      if (action != null) {
        await api.play(action);
        saved = true;
        if (!mounted) return;
        mine = true;
        invite = null;
        _code.clear();
        _top();
        _note('Mise à jour enregistrée.');
      }
      final data = await api.play();
      if (!mounted) return;
      if (board == null) {
        final now = DateTime.parse(data['now']);
        final target = DateTime(now.year, now.month, now.day, 19);
        when = target.isAfter(now)
            ? target
            : now
                  .add(const Duration(hours: 1))
                  .copyWith(
                    minute: 0,
                    second: 0,
                    millisecond: 0,
                    microsecond: 0,
                  );
        _city.text = data['city'];
        if (_formats.containsKey(data['sport'])) sport = data['sport'];
        side = _formats[sport]!;
      }
      board = data;
      error = '';
    } on ApiException catch (e) {
      if (!mounted) return;
      error = saved
          ? 'Modification enregistrée. Actualise la liste.'
          : e.message;
      if (action != null && !saved) {
        _note(error);
        try {
          board = await api.play();
        } on ApiException {
          /* L’erreur reste visible. */
        }
      }
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  void _top() {
    if (_scroll.hasClients) _scroll.jumpTo(0);
  }

  Future<void> _confirm(String title, String message, _Row body) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title),
        content: Text(message),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Retour'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Confirmer'),
          ),
        ],
      ),
    );
    if (ok == true && mounted && !busy) await _load(body);
  }

  Future<void> _datePicker() async {
    final today = DateTime.parse(board!['now']);
    final d = await showDatePicker(
      context: context,
      firstDate: DateUtils.dateOnly(today),
      lastDate: today.add(const Duration(days: 30)),
      initialDate: when!.isBefore(today) ? today : when,
    );
    if (d == null || !mounted) return;
    final h = await showTimePicker(
      context: context,
      initialTime: TimeOfDay.fromDateTime(when!),
    );
    if (h != null && mounted) {
      setState(() => when = DateTime(d.year, d.month, d.day, h.hour, h.minute));
    }
  }

  void _again(_Row g) {
    var next = DateTime.parse(g['start']);
    do {
      next = next.add(const Duration(days: 7));
    } while (!next.isAfter(DateTime.parse(board!['now'])));
    if (next.difference(DateTime.parse(board!['now'])).inDays > 30) {
      _note('La prochaine date est à plus de 30 jours.');
      return;
    }
    setState(() {
      sport = g['sport'];
      side = g['capacity'] ~/ 2;
      _city.text = g['location'];
      _budget.text = g['budget'].toString();
      when = next;
      seats = 1;
      mine = false;
      invite = null;
      _code.clear();
    });
    _top();
    _note('Nouvelle date préparée. Confirme le nombre de joueurs et le lieu.');
  }

  void _create([_Row? slot]) {
    final place = slot?['location'] ?? _city.text.trim();
    final start = slot?['start'] ?? _iso(when!);
    if (place.length < 2 || budget < 0 || budget > 5000) {
      _note('Précise une ville et un budget de 0 à 5 000 DT.');
      return;
    }
    _confirm(
      'Lancer la partie ?',
      '$sport · ${_date(start)} · $place\n$side contre $side · $budget DT max. par personne.\nJe confirme $seats place(s) pour mon groupe. Le lieu sera visible des joueurs. Aucun terrain réservé à cette étape.',
      {
        'sport': sport,
        'start': start,
        'location': place,
        'capacity': side * 2,
        'seats': seats,
        'budget': budget,
        'slot': slot?['id'],
      },
    );
  }

  Widget _btn(String label, VoidCallback callback, {bool primary = false}) =>
      primary
      ? FilledButton(onPressed: busy ? null : callback, child: Text(label))
      : OutlinedButton(onPressed: busy ? null : callback, child: Text(label));
  Widget _choices(
    String label,
    int value,
    int max,
    ValueChanged<int> onChange,
  ) => Row(
    children: [
      Expanded(child: Text(label)),
      IconButton(
        tooltip: 'Réduire $label',
        onPressed: value <= 1 ? null : () => onChange(value - 1),
        icon: const Icon(Icons.remove_circle_outline),
      ),
      Text('$value', style: heading(18)),
      IconButton(
        tooltip: 'Augmenter $label',
        onPressed: value >= max ? null : () => onChange(value + 1),
        icon: const Icon(Icons.add_circle_outline),
      ),
    ],
  );
  Widget _form() => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      SingleChildScrollView(
        scrollDirection: Axis.horizontal,
        child: Row(
          spacing: 6,
          children: [
            for (final k in _formats.keys)
              ChoiceChip(
                label: Text(k),
                selected: sport == k,
                showCheckmark: false,
                onSelected: (_) => setState(() {
                  sport = k;
                  side = _formats[k]!;
                  if (seats > side) seats = side;
                }),
              ),
          ],
        ),
      ),
      const SizedBox(height: 10),
      TextField(
        controller: _city,
        onChanged: (_) => setState(() {}),
        decoration: const InputDecoration(
          labelText: 'Ville ou quartier',
          prefixIcon: Icon(Icons.location_on_outlined),
        ),
      ),
      const SizedBox(height: 10),
      Wrap(
        spacing: 8,
        children: [
          _btn(_date(_iso(when!)), _datePicker),
          const Text('Heure de Tunis · ± 1 h', style: TextStyle(height: 3)),
        ],
      ),
      const SizedBox(height: 8),
      TextField(
        controller: _budget,
        onChanged: (_) => setState(() {}),
        keyboardType: TextInputType.number,
        decoration: const InputDecoration(
          labelText: 'Budget max. par personne',
          suffixText: 'DT',
        ),
      ),
      _choices(
        'Joueurs par équipe',
        side,
        11,
        (n) => setState(() {
          side = n;
          if (seats > n) seats = n;
        }),
      ),
      _choices(
        'Nous sommes (moi inclus)',
        seats,
        side,
        (n) => setState(() => seats = n),
      ),
    ],
  );
  Widget _game(_Row g) {
    final id = g['id'] as int,
        cap = g['capacity'] as int,
        missing = cap - (g['joined'] as int);
    final yes = g['seats'] != null,
        lead = g['lead'] == true,
        active = g['past'] == false && g['cancelled'] == false,
        booked = g['booked'] == true;
    final start = g['start'] as String, place = g['location'] as String;
    final stamp = '${_date(start)} · $place';
    final status = g['cancelled']
        ? 'Annulée'
        : g['past']
        ? 'Terminée'
        : booked
        ? 'Terrain réservé'
        : g['lost']
        ? 'Créneau indisponible'
        : g['name'] != null
        ? 'Créneau proposé, non réservé'
        : 'Terrain à trouver';
    final pitches = rows('slots')
        .where(
          (s) =>
              s['start'] == start &&
              _fold(s['sport']) == _fold(g['sport']) &&
              _fold(s['location']).contains(_fold(place)) &&
              s['price'] <= cap * g['budget'] &&
              (g['slot_id'] == null || g['slot_id'] == s['id']),
        )
        .toList();
    final blocked =
        budget > 5000 ||
        seats > g['fits'] ||
        budget < g['budget'] ||
        g['lost'] == true;
    void change(String action, String title, String text) => _confirm(
      title,
      text,
      {'action': action, 'id': id, 'budget': budget, 'seats': seats},
    );
    return Card(
      margin: const EdgeInsets.only(top: 14),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 9,
          children: [
            Text('${g['sport']} · #$id', style: heading(20)),
            Text(
              g['end'] == null
                  ? stamp
                  : '$stamp · fin à ${g['end'].substring(11, 16)}',
            ),
            _Pitch(g),
            Text(
              missing == 0
                  ? 'Équipes complètes'
                  : '$missing places libres · groupe de ${g['fits']} max.',
              style: const TextStyle(fontWeight: FontWeight.w700),
            ),
            Text(g['name'] == null ? status : '$status · ${g['name']}'),
            Text(
              g['price'] == null || g['lost']
                  ? 'Plafond de ${g['budget']} DT / joueur'
                  : '${(g['price'] / cap).toStringAsFixed(3)} DT / joueur · ${g['price']} DT au total',
            ),
            if (yes)
              Text(
                'Équipe ${g['side']} · ${lead ? 'Capitaine' : 'Mon groupe'} · ${g['seats']} place(s) confirmée(s)',
              ),
            if (!yes && active && blocked)
              Text(
                g['lost']
                    ? 'Ce terrain n’est plus libre.'
                    : budget < g['budget']
                    ? 'Budget insuffisant.'
                    : 'Pas assez de places dans une même équipe.',
              ),
            if (!yes && active && !blocked)
              _btn(
                'Rejoindre à $seats',
                () => change(
                  'join',
                  'Confirmer ma présence ?',
                  '$stamp\nJe confirme les $seats places de mon groupe, jusqu’à ${g['budget']} DT par joueur. Aucun débit.',
                ),
                primary: true,
              ),
            if (lead && active && g['lost'])
              _btn(
                'Continuer sans ce terrain',
                () => change(
                  'detach',
                  'Continuer sans ce terrain ?',
                  'Le groupe reste ensemble et peut réserver un autre terrain.',
                ),
                primary: true,
              ),
            if (lead &&
                active &&
                !booked &&
                !g['lost'] &&
                missing == 0 &&
                pitches.isEmpty)
              const Text(
                'Aucun terrain disponible pour cet horaire. Réessaie plus tard ou propose une autre date.',
              ),
            if (lead && active && !booked && !g['lost'] && missing == 0)
              for (final s in pitches)
                _btn(
                  'Réserver · ${s['name']} · ${s['price']} DT',
                  () => _confirm(
                    'Réserver le terrain ?',
                    '${s['name']} · ${_date(start)} · ${s['location']}\n${s['price']} DT pour le groupe, règlement sur place.',
                    {
                      'action': 'book',
                      'id': id,
                      'slot': s['id'],
                      'price': s['price'],
                    },
                  ),
                  primary: true,
                ),
            if (lead && active && booked && !g['paid'])
              _btn(
                'Libérer le terrain',
                () => change(
                  'release',
                  'Libérer le terrain ?',
                  'Le groupe restera inscrit.',
                ),
              ),
            if (yes && active && !booked)
              _btn(
                lead ? 'Annuler la partie' : 'Quitter la partie',
                () => change(
                  lead ? 'cancel' : 'leave',
                  lead
                      ? 'Annuler pour tout le monde ?'
                      : 'Retirer tout mon groupe ?',
                  stamp,
                ),
              ),
            if (yes && active && missing > 0 && !g['lost'])
              _btn('Copier le lien d’invitation', () async {
                try {
                  await Clipboard.setData(ClipboardData(text: _share(id)));
                  if (mounted) _note('Lien copié · partie #$id');
                } catch (_) {
                  if (mounted) _note('Partage le numéro #$id');
                }
              }),
            if (yes) _btn('Rejouer la semaine suivante', () => _again(g)),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final games = board == null ? <_Row>[] : rows('games');
    bool match(_Row x) =>
        _fold(x['sport']) == _fold(sport) &&
        _fold(x['location']).contains(_fold(_city.text)) &&
        DateTime.parse(x['start']).difference(when!).inMinutes.abs() <= 60;
    final occupied = games
        .where((g) => g['seats'] != null && !g['cancelled'])
        .map((g) => g['start'])
        .toSet();
    final found = games
        .where(
          (g) => mine
              ? g['seats'] != null
              : invite != null
              ? g['id'] == invite
              : g['seats'] == null &&
                    !g['lost'] &&
                    !occupied.contains(g['start']) &&
                    match(g) &&
                    g['capacity'] == side * 2 &&
                    g['budget'] <= budget &&
                    g['fits'] >= seats,
        )
        .toList();
    final options = board == null
        ? <_Row>[]
        : rows('slots')
              .where(
                (s) =>
                    !occupied.contains(s['start']) &&
                    _fold(s['sport']) == _fold(sport) &&
                    _fold(s['location']).contains(_fold(_city.text)) &&
                    s['price'] <= budget * side * 2,
              )
              .toList();
    int gap(_Row s) =>
        DateTime.parse(s['start']).difference(when!).inMinutes.abs();
    options.sort((a, b) => gap(a).compareTo(gap(b)));
    final slots = board == null ? <_Row>[] : options.where(match).toList();
    return Scaffold(
      appBar: AppBar(
        title: Text('Match express', style: heading(20)),
        actions: [
          IconButton(
            onPressed: busy ? null : () => _load(),
            icon: const Icon(Icons.refresh),
            tooltip: 'Actualiser',
          ),
        ],
      ),
      body: SafeArea(
        child: ContentWidth(
          child: ListView(
            controller: _scroll,
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 64),
            children: [
              if (busy) const LinearProgressIndicator(),
              if (error != '')
                Text(error, style: const TextStyle(color: AppColors.ember)),
              if (board != null) ...[
                Text('Même équipe. Même terrain.', style: heading(25)),
                const Text(
                  'Un représentant confirme tout son groupe. Les équipes peuvent se rééquilibrer sans vous séparer.',
                ),
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  children: [
                    for (final b in [false, true])
                      ChoiceChip(
                        label: Text(b ? 'Mes parties' : 'Trouver'),
                        selected: b == mine,
                        showCheckmark: false,
                        onSelected: (_) => setState(() {
                          mine = b;
                          invite = null;
                          _code.clear();
                        }),
                      ),
                  ],
                ),
                if (!mine) ...[
                  TextField(
                    controller: _code,
                    decoration: InputDecoration(
                      labelText: 'Invitation · numéro ou lien',
                      suffixIcon: IconButton(
                        icon: Icon(
                          invite == null ? Icons.arrow_forward : Icons.close,
                        ),
                        onPressed: () {
                          if (invite != null) {
                            setState(() {
                              invite = null;
                              _code.clear();
                            });
                            return;
                          }
                          final n = int.tryParse(
                            RegExp(r'(\d+)$')
                                    .firstMatch(_code.text.trim())
                                    ?.group(1) ??
                                '',
                          );
                          if (n == null) {
                            _note('Entre un numéro de partie.');
                            return;
                          }
                          setState(() => invite = n);
                        },
                      ),
                    ),
                  ),
                  if (invite == null)
                    _form()
                  else ...[
                    _choices(
                      'Mon groupe',
                      seats,
                      11,
                      (n) => setState(() => seats = n),
                    ),
                    TextField(
                      controller: _budget,
                      keyboardType: TextInputType.number,
                      onChanged: (_) => setState(() {}),
                      decoration: const InputDecoration(
                        labelText: 'Budget max. par joueur en DT',
                      ),
                    ),
                  ],
                  const SizedBox(height: 12),
                ],
                if (mine)
                  for (final row in rows('owner'))
                    Text(
                      '${row['name']} · ${row['bookings']} réservation(s) Match express · ${row['amount']} DT réservés, dont ${row['settled']} DT déclarés réglés.',
                    ),
                if (found.isEmpty)
                  Padding(
                    padding: const EdgeInsets.symmetric(vertical: 12),
                    child: Text(
                      mine
                          ? 'Pas encore de partie. Lance la première depuis Trouver.'
                          : invite != null
                          ? 'Invitation indisponible ou expirée.'
                          : 'Aucune partie compatible. Lance la tienne et invite tes amis.',
                    ),
                  ),
                for (final g in found) _game(g),
                if (!mine && invite == null) ...[
                  const SizedBox(height: 12),
                  Text('Terrains libres', style: heading(20)),
                  if (slots.isEmpty)
                    const Text(
                      'Pas de créneau dans ce budget à cette heure. Tu peux former le groupe d’abord.',
                    ),
                  if (slots.isEmpty && options.isNotEmpty)
                    _btn(
                      'Autre horaire · ${_date(options.first['start'])} · ${options.first['name']}',
                      () {
                        setState(
                          () => when = DateTime.parse(options.first['start']),
                        );
                        _top();
                      },
                    ),
                  for (final s in slots)
                    _btn(
                      '${s['name']} · ${_date(s['start'])}–${s['end'].substring(11, 16)} · ${(s['price'] / (side * 2)).toStringAsFixed(3)} DT / joueur',
                      () => _create(s),
                    ),
                  const SizedBox(height: 10),
                  _btn('Lancer sans terrain', () => _create(), primary: true),
                ],
              ],
            ],
          ),
        ),
      ),
    );
  }
}
