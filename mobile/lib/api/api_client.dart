import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:http/http.dart' as http;

import 'token_storage.dart';

/// Erreur renvoyée par l'API (ou réseau indisponible), avec un message lisible.
/// [status] vaut null quand le serveur n'a pas pu être joint.
class ApiException implements Exception {
  ApiException(this.message, {this.status});

  final String message;
  final int? status;

  bool get isUnauthorized => status == 401;

  @override
  String toString() => message;
}

/// Client HTTP vers l'API REST Spring Boot (les micro-services du Sprint 1).
///
/// - ajoute l'en-tête `Authorization: Bearer <token>` quand l'utilisateur est connecté ;
/// - envoie et lit du JSON ;
/// - transforme les erreurs `{ "message": "..." }` du back en [ApiException].
class ApiClient {
  ApiClient({
    required this.baseUrl,
    required this.tokenStorage,
    http.Client? httpClient,
    this.timeout = const Duration(seconds: 10),
  }) : _http = httpClient ?? http.Client();

  final String baseUrl;
  final TokenStorage tokenStorage;
  final Duration timeout;
  final http.Client _http;

  Future<dynamic> get(String path, {Map<String, String>? query}) {
    return _send('GET', path, query: query);
  }

  Future<dynamic> post(String path, {Object? body, Duration? deadline}) {
    return _send('POST', path, body: body, deadline: deadline);
  }

  Future<dynamic> put(String path, {Object? body}) {
    return _send('PUT', path, body: body);
  }

  Future<dynamic> _send(
    String method,
    String path, {
    Map<String, String>? query,
    Object? body,
    Duration? deadline,
  }) async {
    final uri = Uri.parse(
      '$baseUrl$path',
    ).replace(queryParameters: (query == null || query.isEmpty) ? null : query);

    final request = http.Request(method, uri);
    request.headers['Accept'] = 'application/json';
    if (body != null) {
      request.headers['Content-Type'] = 'application/json';
      request.body = jsonEncode(body);
    }
    return _json(await _transmit(request, deadline: deadline));
  }

  Future<Uint8List?> requestPhoto(
    String method,
    String path, {
    Uint8List? bytes,
  }) async {
    final uri = Uri.parse('$baseUrl$path');
    final http.BaseRequest request;
    if (bytes == null) {
      request = http.Request(method, uri);
    } else {
      request = http.MultipartRequest(method, uri)
        ..files.add(
          http.MultipartFile.fromBytes('photo', bytes, filename: 'photo'),
        );
    }
    request.headers['Accept'] = 'image/png, application/json';
    final response = await _transmit(
      request,
      deadline: const Duration(seconds: 30),
    );
    if (response.statusCode == 204) return null;
    final data = response.bodyBytes;
    if (response.headers['content-type']?.split(';').first != 'image/png' ||
        data.length < 8 ||
        data[0] != 137 ||
        data[1] != 80 ||
        data[2] != 78 ||
        data[3] != 71) {
      throw ApiException('La photo reçue est invalide.');
    }
    return data;
  }

  Future<http.Response> _transmit(
    http.BaseRequest request, {
    Duration? deadline,
  }) async {
    final token = await tokenStorage.read();
    if (token != null && token.isNotEmpty) {
      request.headers['Authorization'] = 'Bearer $token';
    }

    final http.Response response;
    try {
      response = await _http
          .send(request)
          .then(http.Response.fromStream)
          .timeout(deadline ?? timeout);
    } on TimeoutException {
      throw ApiException('Le serveur met trop de temps à répondre. Réessaie.');
    } on SocketException {
      throw ApiException(
        'Impossible de joindre le serveur. Vérifie ta connexion et que le backend est démarré.',
      );
    } on http.ClientException {
      throw ApiException(
        'Impossible de joindre le serveur. Vérifie ta connexion et que le backend est démarré.',
      );
    }

    if (response.statusCode < 200 || response.statusCode >= 300) {
      final data = _json(response);
      final message = data is Map && data['message'] is String
          ? data['message'] as String
          : _defaultMessage(response.statusCode);
      throw ApiException(message, status: response.statusCode);
    }
    return response;
  }

  static dynamic _json(http.Response response) {
    try {
      return jsonDecode(utf8.decode(response.bodyBytes));
    } on FormatException {
      return null;
    }
  }

  static String _defaultMessage(int status) {
    switch (status) {
      case 400:
        return 'Les informations envoyées sont invalides.';
      case 401:
        return 'Ta session a expiré. Reconnecte-toi.';
      case 404:
        return 'La ressource demandée est introuvable.';
      case 409:
        return "Cette action est en conflit avec l'état actuel. Réessaie.";
      case 413:
        return 'La photo ne doit pas dépasser 5 Mo.';
      default:
        return status >= 500
            ? 'Le serveur est indisponible (HTTP $status).'
            : 'Erreur inattendue (HTTP $status).';
    }
  }
}
