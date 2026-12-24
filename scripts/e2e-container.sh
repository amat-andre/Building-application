#!/usr/bin/env bash
set -euo pipefail

image_ref="${1:?Usage: e2e-container.sh IMAGE [REPORT_FILE]}"
report_file="${2:-e2e-results.txt}"
container_name="wrong-parrot-e2e-$$"
base_url="http://127.0.0.1:18080"

cleanup() {
    docker rm -f "$container_name" >/dev/null 2>&1 || true
}
trap cleanup EXIT

docker run -d --name "$container_name" -p 127.0.0.1:18080:8080 "$image_ref" --server >/dev/null

health_response=""
for _ in $(seq 1 30); do
    if health_response="$(curl -fsS "$base_url/health" 2>/dev/null)"; then
        break
    fi
    sleep 1
done

if [[ "$health_response" != "OK" ]]; then
    echo "Health check failed" >&2
    exit 1
fi

home_page="$(curl -fsS "$base_url/")"
if [[ "$home_page" != *'id="parrot-form"'* ]]; then
    echo "The user form is missing" >&2
    exit 1
fi

api_response="$(curl -fsS -X POST --data-binary 'Привет' "$base_url/api/parrot")"
if [[ "$api_response" != "Попка-дурак!" ]]; then
    echo "Unexpected API response: $api_response" >&2
    exit 1
fi

{
    echo "Image: $image_ref"
    echo "GET /health: 200 OK"
    echo "GET /: user form found"
    echo "POST /api/parrot: $api_response"
    echo "Result: PASS"
} | tee "$report_file"
