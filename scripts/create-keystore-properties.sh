#!/usr/bin/env bash
set -euo pipefail

project_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
properties_file="$project_root/keystore.properties"
default_store="$HOME/.local/share/fittrack-signing/fittrack-release.jks"

store_file="${1:-$default_store}"
key_alias="${2:-fittrack}"

if [ ! -f "$store_file" ]; then
    printf 'Keystore not found: %s\n' "$store_file" >&2
    exit 1
fi

if [ -e "$properties_file" ]; then
    printf '%s already exists. Remove it before regenerating.\n' "$properties_file" >&2
    exit 1
fi

printf 'Keystore: %s\nKey alias: %s\n' "$store_file" "$key_alias" >&2

read -r -s -p "Keystore password: " store_password
printf '\n' >&2
read -r -s -p "Key password (leave empty if identical to the keystore password): " key_password
printf '\n' >&2

if [ -z "$store_password" ]; then
    printf 'The keystore password must not be empty.\n' >&2
    exit 1
fi

if [ -z "$key_password" ]; then
    key_password="$store_password"
fi

export FITTRACK_STORE_PASSWORD="$store_password"
export FITTRACK_KEY_PASSWORD="$key_password"

probe_dir="$(mktemp -d)"
trap 'rm -rf "$probe_dir"' EXIT
mkdir -p "$probe_dir/empty"
jar --create --file "$probe_dir/probe.jar" -C "$probe_dir/empty" .

if ! keytool -list -keystore "$store_file" -alias "$key_alias" \
    -storepass:env FITTRACK_STORE_PASSWORD >/dev/null 2>&1; then
    unset FITTRACK_STORE_PASSWORD FITTRACK_KEY_PASSWORD store_password key_password
    printf 'Could not open alias "%s" with that keystore password. Nothing was written.\n' \
        "$key_alias" >&2
    exit 1
fi

if ! jarsigner -keystore "$store_file" -storepass:env FITTRACK_STORE_PASSWORD \
    -keypass:env FITTRACK_KEY_PASSWORD "$probe_dir/probe.jar" "$key_alias" >/dev/null 2>&1; then
    unset FITTRACK_STORE_PASSWORD FITTRACK_KEY_PASSWORD store_password key_password
    printf 'Could not use the private key for alias "%s" with those passwords. Nothing was written.\n' \
        "$key_alias" >&2
    exit 1
fi

unset FITTRACK_STORE_PASSWORD FITTRACK_KEY_PASSWORD

umask 077
{
    printf 'storeFile=%s\n' "$store_file"
    printf 'storePassword=%s\n' "$store_password"
    printf 'keyAlias=%s\n' "$key_alias"
    printf 'keyPassword=%s\n' "$key_password"
} > "$properties_file"

chmod 600 "$properties_file"
unset store_password key_password

if git -C "$project_root" check-ignore -q keystore.properties; then
    printf 'Wrote %s (mode 600). It is git-ignored.\n' "$properties_file"
else
    printf 'Wrote %s (mode 600). Git does NOT ignore this file: do not commit it.\n' \
        "$properties_file" >&2
fi
