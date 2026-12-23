import 'dart:async';
import 'dart:convert';
import 'dart:io';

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

    final headers = <String, String>{'Accept': 'application/json'};
    if (body != null) headers['Content-Type'] = 'application/json';
    final token = await tokenStorage.read();
    if (token != null && token.isNotEmpty) {
      headers['Authorization'] = 'Bearer $token';
    }

    final http.Response response;
    try {
      final request = http.Request(method, uri)..headers.addAll(headers);
      if (body != null) request.body = jsonEncode(body);
      response = await http.Response.fromStream(
        await _http.send(request).timeout(deadline ?? timeout),
      );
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

    final text = utf8.decode(response.bodyBytes);
    dynamic data;
    if (text.trim().isNotEmpty) {
      try {
        data = jsonDecode(text);
      } on FormatException {
        data = null;
      }
    }

    if (response.statusCode < 200 || response.statusCode >= 300) {
      final message = data is Map && data['message'] is String
          ? data['message'] as String
          : _defaultMessage(response.statusCode);
      throw ApiException(message, status: response.statusCode);
    }
    return data;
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
      default:
        return status >= 500
            ? 'Le serveur est indisponible (HTTP $status).'
            : 'Erreur inattendue (HTTP $status).';
    }
  }
}
