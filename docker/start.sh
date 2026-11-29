#!/bin/sh
set -eu

# Render supplies PORT. SERVER_PORT remains available for other environments.
app_port="${PORT:-${SERVER_PORT:-8080}}"
case "$app_port" in
  ''|*[!0-9]*) printf '%s\n' 'PORT/SERVER_PORT deve ser uma porta numérica.' >&2; exit 1 ;;
esac
if [ "${#app_port}" -gt 5 ] || [ "$app_port" -lt 1 ] || [ "$app_port" -gt 65535 ]; then
  printf '%s\n' 'PORT/SERVER_PORT deve estar entre 1 e 65535.' >&2
  exit 1
fi

exec java "-Dserver.port=$app_port" -jar /app/app.jar "$@"
