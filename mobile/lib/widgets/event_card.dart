import 'package:material_ui/material_ui.dart';

import '../app.dart';
import '../models/event.dart';

/// Une rencontre dans la liste : date, titre, sport, lieu, heure et places restantes.
class EventCard extends StatelessWidget {
  const EventCard({
    super.key,
    required this.event,
    required this.onParticipation,
    required this.onChat,
    this.saved = false,
    this.onSave,
    required this.busy,
  });

  final Event event;
  final VoidCallback? onParticipation;
  final VoidCallback? onChat;
  final bool busy;
  final bool saved;
  final VoidCallback? onSave;

  void _details(BuildContext context) {
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (sheet) => SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              SportBanner(
                title: event.title,
                subtitle: event.sport,
                compact: true,
              ),
              const SizedBox(height: 16),
              ListTile(
                leading: const Icon(Icons.calendar_month),
                title: Text(
                  MaterialLocalizations.of(context)
                      .formatFullDate(event.startsAt),
                ),
                subtitle: Text(sportTime(event.startsAt)),
              ),
              ListTile(
                leading: const Icon(Icons.place_outlined),
                title: const Text('Lieu'),
                subtitle: Text(event.location),
              ),
              if (event.organizerLogin != null)
                ListTile(
                  leading: const Icon(Icons.person_outline),
                  title: const Text('Organisateur'),
                  subtitle: Text(event.organizerLogin!),
                ),
              ListTile(
                leading: const Icon(Icons.groups_outlined),
                title: const Text('Participants'),
                subtitle: Text(
                  '${event.participantsCount} / ${event.maxParticipants}',
                ),
              ),
              if (onChat != null) ...[
                const SizedBox(height: 12),
                FilledButton(
                  onPressed: () {
                    Navigator.pop(sheet);
                    onChat!();
                  },
                  child: const Text('Ouvrir le chat'),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final date = event.startsAt;
    final time = sportTime(date);
    final remaining = event.remainingPlaces;
    final full = event.isFull || remaining == 0;

    return Card(
      color: Colors.white,
      elevation: 0,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: const BorderSide(color: Color(0xFFDCE5DC)),
      ),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                DateBadge(date),
                const SizedBox(width: 12),
                // Titre, sport, lieu
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Expanded(
                            child: Text(
                              event.title,
                              style: const TextStyle(
                                fontSize: 18,
                                fontWeight: FontWeight.w800,
                                letterSpacing: -.45,
                              ),
                            ),
                          ),
                          IconButton(
                            visualDensity: VisualDensity.compact,
                            tooltip: 'Détails de la rencontre',
                            onPressed: () => _details(context),
                            icon: const Icon(
                              Icons.info_outline,
                              color: AppColors.court,
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 3),
                      Text(
                        event.sport,
                        style: const TextStyle(
                          color: AppColors.court,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Icon(
                            Icons.place_outlined,
                            size: 17,
                            color: AppColors.inkSoft,
                          ),
                          const SizedBox(width: 4),
                          Expanded(
                            child: Text(
                              '${event.location}, à $time',
                              style: const TextStyle(color: AppColors.inkSoft),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 10),
                      Wrap(
                        spacing: 8,
                        runSpacing: 6,
                        children: [
                          full
                              ? const _Badge(
                                  text: 'Complet',
                                  color: AppColors.ember,
                                  background: AppColors.emberBg,
                                )
                              : _Badge(
                                  text: remaining > 1
                                      ? '$remaining places restantes'
                                      : '$remaining place restante',
                                  color: AppColors.turf,
                                  background: AppColors.turfBg,
                                ),
                          if (event.joined)
                            const _Badge(
                              text: 'Inscrit',
                              color: AppColors.ink,
                              background: AppColors.gold,
                            ),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
            const SizedBox(height: 8),
            Wrap(
              alignment: WrapAlignment.start,
              spacing: 8,
              runSpacing: 8,
              children: [
                if (onSave != null)
                  IconButton(
                    tooltip: saved
                        ? 'Retirer des favoris'
                        : 'Ajouter aux favoris',
                    onPressed: onSave,
                    icon: Icon(
                      saved ? Icons.bookmark : Icons.bookmark_border,
                      color: AppColors.forest,
                    ),
                  ),
                if (event.joined)
                  OutlinedButton(
                    onPressed: onParticipation,
                    child: Text(busy ? 'En cours…' : 'Quitter'),
                  )
                else
                  FilledButton(
                    onPressed: full ? null : onParticipation,
                    child: Text(busy ? 'En cours…' : 'Rejoindre'),
                  ),
                if (onChat != null)
                  OutlinedButton.icon(
                    onPressed: onChat,
                    icon: const Icon(Icons.chat_bubble_outline),
                    label: const Text('Chat'),
                  ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _Badge extends StatelessWidget {
  const _Badge({
    required this.text,
    required this.color,
    required this.background,
  });

  final String text;
  final Color color;
  final Color background;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        text,
        style: TextStyle(
          color: color,
          fontSize: 13,
          fontWeight: FontWeight.w600,
        ),
      ),
    );
  }
}
