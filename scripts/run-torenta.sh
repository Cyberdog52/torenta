#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_DIR="${SCRIPT_DIR}/app"

if [ ! -d "${APP_DIR}" ]; then
  echo "Portable layout not found. Expected app/ next to this script."
  exit 1
fi

APP_JAR="${APP_DIR}/torenta.jar"
if [ ! -f "${APP_JAR}" ]; then
  echo "Backend jar not found at ${APP_JAR}."
  exit 1
fi

exec "${SCRIPT_DIR}/runtime/bin/java" -jar "${APP_JAR}"
