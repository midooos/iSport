import 'package:material_ui/material_ui.dart';

import 'api/api_client.dart';
import 'api/token_storage.dart';
import 'app.dart';
import 'config.dart';
import 'services/auth_service.dart';
import 'services/event_service.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();

  final api = ApiClient(baseUrl: apiBaseUrl, tokenStorage: TokenStorage());

  runApp(IsportApp(
    auth: AuthService(api),
    events: EventService(api),
  ));
}
