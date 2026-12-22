#!/bin/sh
# Turns NEON_URL (a Neon project's connection string) and DEMO_DB into the JDBC
# settings Spring Boot reads, then starts the API. Several demos share one Neon
# project, each in its own database.
set -eu
if [ -z "${DATABASE_URL:-}" ] && [ -n "${NEON_URL:-}" ]; then
  rest=${NEON_URL#*://}
  userinfo=${rest%%@*}
  hostpart=${rest#*@}
  host=${hostpart%%/*}
  query=""
  case "$hostpart" in *\?*) query="?${hostpart#*\?}" ;; esac
  DATABASE_USER=${userinfo%%:*}
  DATABASE_PASSWORD=${userinfo#*:}
  DATABASE_URL="jdbc:postgresql://${host}/${DEMO_DB:-rosterly}${query:-?sslmode=require}"
  export DATABASE_URL DATABASE_USER DATABASE_PASSWORD
fi
if [ -z "${ROSTERLY_DEV_SECRET:-}" ]; then
  ROSTERLY_DEV_SECRET=$(head -c 48 /dev/urandom | base64 | tr -d '\n')
  export ROSTERLY_DEV_SECRET
fi
exec java -jar /app/app.jar
