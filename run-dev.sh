#!/usr/bin/env bash
# Avana Gems — one-command dev startup.
# Starts the database (Docker), the backend (dev profile), and the website.
# Usage:  ./run-dev.sh
set -e
ROOT="$(cd "$(dirname "$0")" && pwd)"

echo "▶ 1/3  Starting PostgreSQL via Docker…"
( cd "$ROOT" && docker compose up -d )

echo "▶ 2/3  Starting the backend (dev profile, no secrets needed)…"
( cd "$ROOT/backend" && SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run ) &
BACKEND_PID=$!

echo "   waiting for the API on :8080…"
for i in $(seq 1 60); do
  if curl -sf http://localhost:8080/api/health >/dev/null 2>&1; then echo "   API is up."; break; fi
  sleep 2
done

echo "▶ 3/3  Starting the website on http://localhost:5173 …"
( cd "$ROOT/frontend" && (npm install >/dev/null 2>&1 || true) && npm run dev )

# When the website is stopped, also stop the backend.
kill "$BACKEND_PID" 2>/dev/null || true
