import 'package:material_ui/material_ui.dart';

import '../app.dart';
import '../models/event.dart';

const _months = [
  'janv.',
  'févr.',
  'mars',
  'avr.',
  'mai',
  'juin',
  'juil.',
  'août',
  'sept.',
  'oct.',
  'nov.',
  'déc.',
];

String _twoDigits(int n) => n.toString().padLeft(2, '0');

/// Une rencontre dans la liste : date, titre, sport, lieu, heure et places restantes.
class EventCard extends StatelessWidget {
  const EventCard({
    super.key,
    required this.event,
    required this.onParticipation,
    required this.onChat,
    required this.busy,
  });

  final Event event;
  final VoidCallback? onParticipation;
  final VoidCallback onChat;
  final bool busy;

  @override
  Widget build(BuildContext context) {
    final date = event.startsAt;
    final time = '${_twoDigits(date.hour)}:${_twoDigits(date.minute)}';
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
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            // Date
            Container(
              width: 56,
              padding: const EdgeInsets.symmetric(vertical: 8),
              decoration: BoxDecoration(
                color: AppColors.turfBg,
                borderRadius: BorderRadius.circular(8),
              ),
              child: Column(
                children: [
                  Text(
                    '${date.day}',
                    style: const TextStyle(
                      fontSize: 22,
                      fontWeight: FontWeight.w800,
                      color: AppColors.ink,
                    ),
                  ),
                  Text(
                    _months[date.month - 1],
                    style: const TextStyle(color: AppColors.inkSoft),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 16),
            // Titre, sport, lieu
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    event.title,
                    style: const TextStyle(
                      fontSize: 17,
                      fontWeight: FontWeight.w700,
                      color: AppColors.ink,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    event.sport,
                    style: const TextStyle(color: AppColors.court),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    '${event.location}, à $time',
                    style: const TextStyle(color: AppColors.inkSoft),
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
                          color: Colors.white,
                          background: AppColors.court,
                        ),
                    ],
                  ),
                  Wrap(
                    spacing: 8,
                    runSpacing: 8,
                    children: [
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
