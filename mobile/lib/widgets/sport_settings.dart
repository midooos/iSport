import 'package:material_ui/material_ui.dart';

import '../app.dart';
import '../api/api_client.dart';
import '../services/event_service.dart';

/// Uniquement les préférences dont la personne demande la modification.
class SportSettings extends StatefulWidget {
  const SportSettings({super.key});
  @override
  State<SportSettings> createState() => _SportSettingsState();
}

class _SportSettingsState extends State<SportSettings> {
  Map<String, dynamic>? _original;
  final _city = TextEditingController();
  final _bio = TextEditingController();
  Map<String, dynamic> _form = {};
  bool _busy = false;
  String _error = '', _notice = '';
  @override
  void dispose() {
    _city.dispose();
    _bio.dispose();
    super.dispose();
  }

  void _bind(Map<String, dynamic> data) {
    _original = data;
    _form = {...data};
    _city.text = data['city'] ?? '';
    _bio.text = data['bio'] ?? '';
  }

  Future<void> _load() async {
    if (_busy || _original != null) return;
    setState(() {
      _busy = true;
      _error = '';
    });
    try {
      final data = await Services.of(context).profile.settings();
      if (mounted) setState(() => _bind(data));
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _change(String key, dynamic value) => setState(() {
    _form[key] = value;
    _notice = '';
  });
  Future<void> _save() async {
    final service = Services.of(context).profile;
    if (_busy || _original == null) return;
    if (_form['matches'] == true && _city.text.trim().isEmpty) {
      setState(() {
        _notice = '';
        _error = 'Indique ta ville pour activer les alertes locales.';
      });
      return;
    }
    setState(() {
      _busy = true;
      _notice = '';
      _error = '';
    });
    try {
      final changes = {
        ..._form,
        'city': _city.text.trim(),
        'bio': _bio.text.trim(),
      };
      changes.removeWhere((k, v) => v == _original![k]);
      final fresh = await service.settings();
      if (!mounted) return;
      final result = await service.settings({...fresh, ...changes});
      if (mounted) {
        setState(() {
          _bind(result);
          _notice = 'Préférences enregistrées sur ton compte.';
        });
      }
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _time() async {
    final t = (_form['hour'] as String).split(':');
    final time = await showTimePicker(
      context: context,
      initialTime: TimeOfDay(hour: int.parse(t[0]), minute: int.parse(t[1])),
    );
    if (mounted && time != null) {
      _change(
        'hour',
        '${time.hour.toString().padLeft(2, "0")}:${time.minute.toString().padLeft(2, "0")}',
      );
    }
  }

  Widget _switch(String key, String label) => SwitchListTile.adaptive(
    contentPadding: EdgeInsets.zero,
    title: Text(label),
    value: _form[key] == true,
    onChanged: (v) => _change(key, v),
  );
  Widget _select(String name, String label, List<String> options) =>
      DropdownButtonFormField<String>(
        key: ValueKey('$name-${_form[name]}'),
        initialValue: _form[name],
        isExpanded: true,
        decoration: InputDecoration(labelText: label),
        items: [
          for (final v in options)
            DropdownMenuItem(
              value: v,
              child: Text(v.isEmpty ? 'Tous les sports' : v),
            ),
        ],
        onChanged: (v) => _change(name, v),
      );
  @override
  Widget build(BuildContext context) {
    const labels = ['Dim', 'Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam'];
    final days = List<int>.from(_form['days'] ?? []);
    return Card(
      child: ExpansionTile(
        onExpansionChanged: (open) {
          if (open) _load();
        },
        leading: const Icon(Icons.tune),
        title: const Text(
          'Profil sportif',
          style: TextStyle(fontWeight: FontWeight.w800),
        ),
        subtitle: Text(
          _original == null
              ? 'Disponibilités et notifications'
              : [
                  _original!['sport'],
                  _original!['city'],
                  _original!['level'],
                ].where((s) => s != '').join(' · '),
        ),
        childrenPadding: const EdgeInsets.fromLTRB(14, 8, 14, 18),
        children: [
          if (_busy) const LinearProgressIndicator(),
          if (_original != null)
            AbsorbPointer(
              absorbing: _busy,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  TextField(
                    controller: _city,
                    decoration: const InputDecoration(
                      labelText: 'Ville ou quartier',
                    ),
                    maxLength: 55,
                    onChanged: (s) => _change('city', s),
                  ),
                  _select('sport', 'Sport préféré', ['', ...sports]),
                  const SizedBox(height: 14),
                  _select('level', 'Niveau', [
                    'Débutant',
                    'Loisir',
                    'Intermédiaire',
                    'Confirmé',
                    'Compétition',
                  ]),
                  const SizedBox(height: 14),
                  TextField(
                    controller: _bio,
                    maxLines: 3,
                    maxLength: 180,
                    decoration: const InputDecoration(
                      labelText: 'Quelques mots sur toi',
                    ),
                    onChanged: (s) => _change('bio', s),
                  ),
                  const Text(
                    'Mes disponibilités',
                    style: TextStyle(fontWeight: FontWeight.w800),
                  ),
                  Wrap(
                    spacing: 6,
                    children: [
                      for (final d in [1, 2, 3, 4, 5, 6, 0])
                        FilterChip(
                          label: Text(labels[d]),
                          selected: days.contains(d),
                          onSelected: (on) => _change(
                            'days',
                            on
                                ? [...days, d]
                                : days.where((v) => v != d).toList(),
                          ),
                        ),
                    ],
                  ),
                  OutlinedButton.icon(
                    onPressed: _time,
                    icon: const Icon(Icons.schedule),
                    label: Text("Dès ${_form['hour']}"),
                  ),
                  _switch(
                    'visible',
                    'Partager ma fiche et ma photo avec les membres, y compris dans le chat',
                  ),
                  if (_form['visible'] == true)
                    _switch('showAttendance', 'Partager mon assiduité'),
                  const Divider(),
                  const Text(
                    'Notifications dans iSport',
                    style: TextStyle(fontWeight: FontWeight.w800),
                  ),
                  _switch('messages', 'Messages'),
                  _switch('updates', 'Changements de rencontre'),
                  _switch('social', 'Amis et invitations'),
                  _switch('matches', 'Un joueur manque près de moi'),
                  FilledButton(
                    onPressed: _busy ? null : _save,
                    child: const Text('Enregistrer mes préférences'),
                  ),
                ],
              ),
            ),
          if (_notice.isNotEmpty) FeedbackBox(_notice),
          if (_error.isNotEmpty) FeedbackBox(_error, error: true),
          if (!_busy && _original == null)
            TextButton(onPressed: _load, child: const Text('Réessayer')),
        ],
      ),
    );
  }
}
