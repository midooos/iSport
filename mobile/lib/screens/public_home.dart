import 'package:material_ui/material_ui.dart';

import '../app.dart';
import '../widgets/welcome_text.dart';
import '../services/event_service.dart';

const _sports = [
  ('Football', 'football', 'Football'),
  ('Tennis', 'tennis', 'Tennis'),
  ('Padel', 'padel', 'Padel'),
  ('Basket', 'basket', 'Basketball'),
];

class PublicHome extends StatefulWidget {
  const PublicHome({super.key});
  @override
  State<PublicHome> createState() => _PublicHomeState();
}

class _PublicHomeState extends State<PublicHome> {
  final _results = GlobalKey();
  Future<List<PublicEvent>>? _events;
  String? _filter;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _events ??= Services.of(context).events.publicEvents(null);
  }

  Future<void> _load(String? type, {bool scroll = false}) async {
    final next = Services.of(context).events.publicEvents(type);
    setState(() {
      _filter = type;
      _events = next;
    });
    if (scroll) {
      Scrollable.ensureVisible(
        _results.currentContext!,
        duration: const Duration(milliseconds: 300),
      );
    }
    try {
      await next;
    } on Exception {
      /* Le FutureBuilder propose de réessayer. */
    }
  }

  void _auth(String route) =>
      Navigator.pushNamedAndRemoveUntil(context, route, (_) => false);

  @override
  Widget build(BuildContext context) {
    final wide = MediaQuery.sizeOf(context).width >= 720;
    return Scaffold(
      body: SafeArea(
        child: ContentWidth(
          width: 1040,
          child: RefreshIndicator(
            onRefresh: () => _load(_filter),
            child: SingleChildScrollView(
              physics: const AlwaysScrollableScrollPhysics(),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Padding(
                    padding: const EdgeInsets.fromLTRB(16, 8, 12, 8),
                    child: Wrap(
                      alignment: WrapAlignment.spaceBetween,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        const Wordmark(),
                        TextButton(
                          onPressed: () => _auth(AppRoutes.login),
                          child: const Text('Connexion'),
                        ),
                        FilledButton(
                          onPressed: () => _auth(AppRoutes.register),
                          child: const Text(
                            'Créer un compte',
                            textAlign: TextAlign.center,
                          ),
                        ),
                      ],
                    ),
                  ),
                  Container(
                    decoration: const BoxDecoration(
                      color: AppColors.forest,
                      image: DecorationImage(
                        image: AssetImage('assets/home/court.webp'),
                        fit: BoxFit.cover,
                        alignment: Alignment(.6, 0),
                      ),
                    ),
                    child: Container(
                      padding: EdgeInsets.symmetric(
                        horizontal: wide ? 40 : 19,
                        vertical: wide ? 64 : 44,
                      ),
                      decoration: const BoxDecoration(
                        gradient: LinearGradient(
                          colors: [
                            Color(0xf4093a30),
                            Color(0xb4093a30),
                            Color(0x16093a30),
                          ],
                          stops: [0, .49, 1],
                        ),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Trouve ton sport.',
                            style: heading(wide ? 54 : 32, color: Colors.white),
                          ),
                          Text(
                            'Rejoins le jeu.',
                            style: heading(
                              wide ? 54 : 32,
                              color: AppColors.gold,
                            ),
                          ),
                          const SizedBox(height: 12),
                          WelcomeText(
                            builder: (message) => Text(
                              '$message Seul ou entre amis, trouvez les joueurs qui manquent et réservez votre terrain.',
                              style: const TextStyle(
                                color: Colors.white,
                                fontSize: 16,
                              ),
                            ),
                          ),
                          const SizedBox(height: 22),
                          FilledButton.icon(
                            style: FilledButton.styleFrom(
                              backgroundColor: AppColors.gold,
                              foregroundColor: AppColors.ink,
                            ),
                            onPressed: () => _auth(AppRoutes.register),
                            icon: const Icon(Icons.arrow_forward_rounded),
                            iconAlignment: IconAlignment.end,
                            label: const Text('Créer un compte pour commencer'),
                          ),
                        ],
                      ),
                    ),
                  ),
                  Padding(
                    key: _results,
                    padding: const EdgeInsets.fromLTRB(16, 26, 16, 20),
                    child: FutureBuilder<List<PublicEvent>>(
                      future: _events,
                      builder: (context, snap) {
                        final ready =
                            snap.connectionState == ConnectionState.done;
                        final events = ready ? snap.data : null;
                        return Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            Text(
                              events?.length == 3
                                  ? 'Les 3 prochains événements'
                                  : 'Les prochains événements',
                              style: heading(24),
                            ),
                            if (_filter != null)
                              Row(
                                children: [
                                  Expanded(
                                    child: Text(
                                      _filter!,
                                      style: const TextStyle(
                                        fontWeight: FontWeight.w800,
                                      ),
                                    ),
                                  ),
                                  TextButton(
                                    onPressed: () => _load(null),
                                    child: const Text('Tous les sports'),
                                  ),
                                ],
                              ),
                            const SizedBox(height: 12),
                            if (!ready)
                              const LinearProgressIndicator()
                            else if (snap.hasError) ...[
                              const Text(
                                'Rencontres indisponibles pour le moment.',
                              ),
                              TextButton(
                                onPressed: () => _load(_filter),
                                child: const Text('Réessayer'),
                              ),
                            ] else if (events == null || events.isEmpty)
                              Text(
                                _filter == null
                                    ? 'Aucune rencontre prévue pour le moment. Reviens bientôt !'
                                    : 'Aucune rencontre prévue pour ce sport. Essaie un autre sport.',
                              )
                            else
                              for (final e in events)
                                Padding(
                                  padding: const EdgeInsets.only(bottom: 8),
                                  child: Card(
                                    child: Padding(
                                      padding: const EdgeInsets.all(14),
                                      child: Row(
                                        children: [
                                          DateBadge(e.startsAt),
                                          const SizedBox(width: 14),
                                          Expanded(
                                            child: Column(
                                              crossAxisAlignment:
                                                  CrossAxisAlignment.start,
                                              children: [
                                                Text(
                                                  e.title,
                                                  style: const TextStyle(
                                                    fontSize: 17,
                                                    fontWeight: FontWeight.w800,
                                                  ),
                                                ),
                                                Text(
                                                  '${e.location} · ${sportTime(e.startsAt)}',
                                                  style: const TextStyle(
                                                    color: AppColors.inkSoft,
                                                  ),
                                                ),
                                                Text(
                                                  e.free == 0
                                                      ? 'Complet'
                                                      : e.free == 1
                                                      ? '1 place libre'
                                                      : '${e.free} places libres',
                                                  style: TextStyle(
                                                    color: e.free == 0
                                                        ? AppColors.ember
                                                        : AppColors.turf,
                                                    fontWeight: FontWeight.w700,
                                                  ),
                                                ),
                                              ],
                                            ),
                                          ),
                                        ],
                                      ),
                                    ),
                                  ),
                                ),
                          ],
                        );
                      },
                    ),
                  ),
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 16),
                    child: Text('Quel sport te tente ?', style: heading(24)),
                  ),
                  Padding(
                    padding: const EdgeInsets.fromLTRB(16, 14, 16, 26),
                    child: LayoutBuilder(
                      builder: (context, box) {
                        final cols = wide ? 4 : 2;
                        return Wrap(
                          spacing: 10,
                          runSpacing: 10,
                          children: [
                            for (final sport in _sports)
                              SizedBox(
                                width: (box.maxWidth - 10 * (cols - 1)) / cols,
                                child: Material(
                                  borderRadius: BorderRadius.circular(15),
                                  clipBehavior: Clip.antiAlias,
                                  child: Ink.image(
                                    image: AssetImage(
                                      'assets/home/${sport.$2}.webp',
                                    ),
                                    fit: BoxFit.cover,
                                    child: InkWell(
                                      onTap: () =>
                                          _load(sport.$3, scroll: true),
                                      child: Container(
                                        constraints: const BoxConstraints(
                                          minHeight: 138,
                                        ),
                                        padding: const EdgeInsets.all(10),
                                        alignment: Alignment.bottomCenter,
                                        decoration: const BoxDecoration(
                                          gradient: LinearGradient(
                                            begin: Alignment.topCenter,
                                            end: Alignment.bottomCenter,
                                            colors: [
                                              Colors.transparent,
                                              Color(0xf0083025),
                                            ],
                                          ),
                                        ),
                                        child: Row(
                                          children: [
                                            Expanded(
                                              child: Text(
                                                sport.$1,
                                                style: heading(
                                                  19,
                                                  color: Colors.white,
                                                ),
                                              ),
                                            ),
                                            const Icon(
                                              Icons.arrow_forward,
                                              color: AppColors.gold,
                                              size: 20,
                                            ),
                                          ],
                                        ),
                                      ),
                                    ),
                                  ),
                                ),
                              ),
                          ],
                        );
                      },
                    ),
                  ),
                  Container(
                    color: AppColors.turfBg,
                    padding: const EdgeInsets.all(22),
                    child: Column(
                      children: [
                        Text('Comment ça marche ?', style: heading(24)),
                        const SizedBox(height: 15),
                        for (final step in const [
                          (Icons.person_add_alt, 'Crée ton compte'),
                          (
                            Icons.calendar_month_outlined,
                            'Trouve une rencontre',
                          ),
                          (Icons.groups_outlined, 'Rejoins la partie'),
                        ])
                          ListTile(
                            leading: Icon(step.$1, color: AppColors.court),
                            title: Text(
                              step.$2,
                              style: const TextStyle(
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                        FilledButton(
                          onPressed: () => _auth(AppRoutes.register),
                          child: const Text('Créer un compte'),
                        ),
                      ],
                    ),
                  ),
                  const Padding(
                    padding: EdgeInsets.all(18),
                    child: Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [Wordmark(size: 29), Text('© iSport')],
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
