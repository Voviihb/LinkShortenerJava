#!/bin/sh
set -eu

image=$1
engine=${CONTAINER_ENGINE:-docker}
work_dir=$(mktemp -d)
name="link-shortener-check-$$"
target=https://example.com/article

cleanup() {
    "$engine" rm -f "$name" >/dev/null 2>&1 || true
    "$engine" volume rm "$name" >/dev/null 2>&1 || true
    rm -rf "$work_dir"
}
trap cleanup EXIT

start_container() {
    "$engine" run -d --name "$name" -p 127.0.0.1::8080 -v "$name:/app/data" "$image" >/dev/null
    base_url="http://$("$engine" port "$name" 8080/tcp)"
    health=$(curl --fail --silent --show-error --retry 10 --retry-all-errors --retry-delay 1 \
        --max-time 3 "$base_url/health")
    test "$health" = OK
}

check_redirect() {
    response=$(curl --silent --show-error --max-time 5 --output /dev/null \
        --write-out '%{http_code} %{redirect_url}' "$base_url$code")
    test "$response" = "302 $target"
}

"$engine" volume create "$name" >/dev/null
start_container
status=$(curl --silent --show-error --max-time 5 --data-binary "$target" \
    --output "$work_dir/code" --write-out '%{http_code}' "$base_url/links")
test "$status" = 201
code=$(cat "$work_dir/code")
printf '%s\n' "$code" | grep -Eq '^/[a-f0-9]{8}$'
check_redirect
echo 'Link created and redirects to the original URL.'

"$engine" rm -f "$name" >/dev/null
start_container
check_redirect
echo 'The same link works after recreating the container.'
