#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"

PURGE=0
for arg in "$@"; do
  case "$arg" in
    --purge) PURGE=1 ;;
    -h|--help)
      echo "Uso: ./stop.sh [--purge]   (--purge elimina también los volúmenes de datos)"
      exit 0
      ;;
    *) echo "Opción desconocida: $arg" >&2; exit 2 ;;
  esac
done

if [ "$PURGE" -eq 1 ]; then
  echo "Deteniendo contenedores y eliminando volúmenes de datos..."
  docker compose down --volumes
else
  echo "Deteniendo contenedores (los datos se conservan)..."
  docker compose down
fi
echo "Listo."
