#!/usr/bin/env bash
# Starts two instances of the packaged jar on one PostgreSQL and runs the load test against them.
# Needs: a reachable database (LAB_DB_URL, LAB_DB_USER, LAB_DB_PASSWORD) and "mvn package" done.
set -euo pipefail
cd "$(dirname "$0")/.."
JAR=backend/target/concurrency-visual-lab.jar
[[ -f $JAR ]] || { echo "Build first: (cd backend && mvn package)" >&2; exit 1; }

LOGS=$(mktemp -d)
PIDS=()
cleanup() { kill "${PIDS[@]}" 2>/dev/null || true; }
trap cleanup EXIT

wait_until_healthy() {
  for _ in $(seq 60); do
    curl -fs "http://localhost:$1/actuator/health" >/dev/null 2>&1 && return
    sleep 0.5
  done
  echo "Instance on port $1 did not start:" >&2; tail -20 "$LOGS/$1.log" >&2; exit 1
}

for port in 8081 8082; do
  PORT=$port SPRING_PROFILES_ACTIVE=postgres java -jar "$JAR" >"$LOGS/$port.log" 2>&1 &
  PIDS+=($!)
done
wait_until_healthy 8081
wait_until_healthy 8082
java scripts/LoadTest.java http://localhost:8081,http://localhost:8082 "$@"
