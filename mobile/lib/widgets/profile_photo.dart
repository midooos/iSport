import 'dart:typed_data';

import 'package:image_picker/image_picker.dart';
import 'package:material_ui/material_ui.dart';

import '../api/api_client.dart';
import '../services/profile_service.dart';
import 'brand.dart';

class ProfilePhoto extends StatefulWidget {
  const ProfilePhoto({
    super.key,
    required this.login,
    required this.service,
    required this.onUnauthorized,
    this.pickPhoto,
  });

  final String login;
  final ProfileService service;
  final Future<void> Function() onUnauthorized;
  final Future<XFile?> Function()? pickPhoto;

  @override
  State<ProfilePhoto> createState() => _ProfilePhotoState();
}

class _ProfilePhotoState extends State<ProfilePhoto> {
  Uint8List? _image;
  bool _busy = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _run(widget.service.fetchPhoto);
  }

  Future<void> _run(Future<Uint8List?> Function() action) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final data = await action();
      if (mounted) setState(() => _image = data);
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.isUnauthorized) {
        await widget.onUnauthorized();
      } else {
        setState(() => _error = e.message);
      }
    } on Exception {
      if (mounted) {
        setState(() => _error = 'Impossible de lire cette photo. Réessaie.');
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<Uint8List?> _choose() async {
    final file =
        await (widget.pickPhoto?.call() ??
            ImagePicker().pickImage(
              source: ImageSource.gallery,
              requestFullMetadata: false,
            ));
    if (file == null || !mounted) return _image;
    if (await file.length() > ProfileService.photoLimit) {
      throw ApiException('La photo ne doit pas dépasser 5 Mo.');
    }
    final bytes = await file.readAsBytes();
    if (!mounted) return null;
    return widget.service.savePhoto(bytes);
  }

  Future<Uint8List?> _remove() async {
    await widget.service.deletePhoto();
    return null;
  }

  @override
  Widget build(BuildContext context) {
    final photo = _image;
    final action = photo == null ? 'Ajouter une photo' : 'Changer la photo';
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Semantics(
              label: 'Photo de profil',
              image: true,
              child: CircleAvatar(
                backgroundColor: AppColors.gold,
                radius: 30,
                backgroundImage: photo == null ? null : MemoryImage(photo),
                child: photo == null
                    ? Text(
                        widget.login.isEmpty
                            ? ''
                            : widget.login.characters.first.toUpperCase(),
                        style: heading(22),
                      )
                    : null,
              ),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Mon compte', style: heading(21)),
                  const Text(
                    'JPEG ou PNG, 5 Mo maximum',
                    style: TextStyle(color: AppColors.inkSoft),
                  ),
                ],
              ),
            ),
          ],
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            OutlinedButton.icon(
              onPressed: _busy ? null : () => _run(_choose),
              icon: const Icon(Icons.photo_library_outlined),
              label: Text(action),
            ),
            if (photo != null)
              IconButton(
                tooltip: 'Supprimer la photo',
                onPressed: _busy ? null : () => _run(_remove),
                icon: const Icon(Icons.delete_outline),
              ),
          ],
        ),
        if (_busy) const LinearProgressIndicator(),
        if (_error != null)
          Semantics(
            liveRegion: true,
            child: Text(
              _error!,
              style: const TextStyle(color: AppColors.ember),
            ),
          ),
      ],
    );
  }
}
