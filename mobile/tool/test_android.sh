#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."

# L'API et la base en mémoire ne vivent que pendant ce test.
export JWT_SECRET="$(openssl rand -hex 32)"
java -Xmx512m -jar backend/target/isport-backend-*.jar \
  --spring.profiles.active=dev --server.address=127.0.0.1 --server.port=8080 \
  --app.ollama.enabled=false --app.xai.enabled=false --app.geocoding.enabled=false \
  > "$RUNNER_TEMP/isport-spring.log" 2>&1 &
api_pid=$!
trap 'kill "$api_pid" 2>/dev/null || true' EXIT
unset JWT_SECRET
for attempt in {1..90}; do
  kill -0 "$api_pid" || { echo "Échec du démarrage de Spring"; exit 1; }
  if curl -fs http://127.0.0.1:8080/api/health >/dev/null; then break; fi
  sleep 1
done
curl -fsS http://127.0.0.1:8080/api/health

device=$(adb devices | awk '/^emulator-[0-9]+[[:space:]]+device$/ {print $1; exit}')
test -n "$device"
adb -s "$device" shell getprop ro.build.version.release
adb -s "$device" reverse tcp:8080 tcp:8080
cd mobile
flutter test integration_test/sprint2_test.dart -d "$device" \
  --dart-define=API_URL=http://127.0.0.1:8080 --reporter expanded
