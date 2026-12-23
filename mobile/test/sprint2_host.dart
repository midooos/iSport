import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import '../integration_test/sprint2_test.dart' as suite;

void main() {
  // Ce lanceur est réservé aux tests d'intégration avec Spring sur la machine locale.
  FlutterSecureStorage.setMockInitialValues({});
  suite.main();
}
