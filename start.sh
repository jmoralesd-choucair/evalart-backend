#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"

HEALTH_TIMEOUT="${HEALTH_TIMEOUT:-240}"
OPEN_BROWSER=1
for arg in "$@"; do
  case "$arg" in
    --no-browser) OPEN_BROWSER=0 ;;
    -h|--help)
      echo "Uso: ./start.sh [--no-browser]"
      exit 0
      ;;
    *) echo "Opción desconocida: $arg" >&2; exit 2 ;;
  esac
done

if [ -t 1 ]; then
  RED=$'\033[31m'; GREEN=$'\033[32m'; YELLOW=$'\033[33m'; BLUE=$'\033[34m'; BOLD=$'\033[1m'; RESET=$'\033[0m'
else
  RED=""; GREEN=""; YELLOW=""; BLUE=""; BOLD=""; RESET=""
fi

info() { echo "${BLUE}==>${RESET} $*"; }
ok()   { echo "${GREEN}[ok]${RESET} $*"; }
warn() { echo "${YELLOW}[aviso]${RESET} $*"; }
fail() { echo "${RED}[error]${RESET} $*" >&2; exit 1; }

check_docker() {
  info "Verificando Docker"
  command -v docker >/dev/null 2>&1 \
    || fail "Docker no está instalado. Instálalo desde https://docs.docker.com/get-docker/"
  docker info >/dev/null 2>&1 \
    || fail "El daemon de Docker no responde. Abre Docker Desktop o ejecuta: sudo systemctl start docker"
  docker compose version >/dev/null 2>&1 \
    || fail "Falta Docker Compose v2. Actualiza Docker Desktop o instala el plugin: https://docs.docker.com/compose/install/"
  ok "Docker $(docker version --format '{{.Server.Version}}' 2>/dev/null || echo '?') y Compose $(docker compose version --short)"
}

load_env() {
  if [ -f .env ]; then
    info "Cargando variables de .env"
    set -a
    # shellcheck disable=SC1091
    . ./.env
    set +a
  fi
}

port_in_use() {
  local port="$1"
  if command -v lsof >/dev/null 2>&1; then
    lsof -nP -iTCP:"$port" -sTCP:LISTEN >/dev/null 2>&1
  elif command -v ss >/dev/null 2>&1; then
    ss -ltn "sport = :$port" 2>/dev/null | tail -n +2 | grep -q .
  elif command -v nc >/dev/null 2>&1; then
    nc -z 127.0.0.1 "$port" >/dev/null 2>&1
  else
    (exec 3<>"/dev/tcp/127.0.0.1/$port") >/dev/null 2>&1
  fi
}

# Ports already chosen in this run, so two services never get the same fallback.
CHOSEN_PORTS=" "

resolve_port() {
  local var="$1" default="$2"
  local wanted="${!var:-$default}" port
  port="$wanted"
  while port_in_use "$port" || [[ "$CHOSEN_PORTS" == *" $port "* ]]; do
    port=$((port + 1))
    [ "$port" -le 65535 ] || fail "No se encontró un puerto libre para $var"
  done
  CHOSEN_PORTS+="$port "
  if [ "$port" != "$wanted" ]; then
    warn "$var: el puerto $wanted está ocupado, se usará $port"
  else
    ok "$var: puerto $port libre"
  fi
  export "$var=$port"
}

check_ports() {
  info "Verificando puertos del host"
  resolve_port APP_PORT 8080
  resolve_port MONGO_PORT 27017
  resolve_port REDIS_PORT 6379
  resolve_port MONGO_EXPRESS_PORT 8081
  resolve_port REDISINSIGHT_PORT 5540
}

wait_for_health() {
  local url="http://localhost:${APP_PORT}/actuator/health"
  local start now spinner=$'|/-\\' i=0
  start=$(date +%s)
  info "Esperando a que la aplicación esté lista (máx. ${HEALTH_TIMEOUT}s)"
  while true; do
    if curl -fsS "$url" 2>/dev/null | grep -q '"status":"UP"'; then
      [ -t 1 ] && printf '\r\033[K' || printf '\n'
      ok "Aplicación saludable"
      return 0
    fi
    now=$(date +%s)
    if [ $((now - start)) -ge "$HEALTH_TIMEOUT" ]; then
      printf '\n'
      echo "${RED}[error]${RESET} La aplicación no respondió a tiempo. Últimos logs:" >&2
      docker compose logs --tail=80 app >&2 || true
      exit 1
    fi
    if [ -t 1 ]; then
      printf '\r%s esperando... %ss' "${spinner:i++%4:1}" "$((now - start))"
    else
      printf '.'
    fi
    sleep 1
  done
}

print_summary() {
  local admin_user="${ADMIN_USERNAME:-admin}" admin_pass="${ADMIN_PASSWORD:-admin12345}"
  local me_user="${MONGO_EXPRESS_USER:-admin}" me_pass="${MONGO_EXPRESS_PASSWORD:-admin12345}"
  local base="http://localhost:${APP_PORT}"
  local admin_access="acceso abierto" me_access="acceso abierto"
  [ "${ADMIN_AUTH_ENABLED:-false}" = "true" ] && admin_access="usuario: $admin_user / clave: $admin_pass"
  [ "${MONGO_EXPRESS_BASICAUTH:-false}" = "true" ] && me_access="usuario: $me_user / clave: $me_pass"
  echo
  echo "${BOLD}${GREEN}Franchises API en ejecución${RESET}"
  echo "------------------------------------------------------------------"
  printf '%-22s %s\n' "API (es):"            "$base/api/v1/es/franquicias"
  printf '%-22s %s\n' "API (en):"            "$base/api/v1/en/franchises"
  printf '%-22s %s\n' "Swagger UI:"          "$base/swagger-ui.html"
  printf '%-22s %s\n' "Panel de admin:"      "$base/admin  ($admin_access)"
  printf '%-22s %s\n' "Mongo Express:"       "http://localhost:${MONGO_EXPRESS_PORT}  ($me_access)"
  printf '%-22s %s\n' "RedisInsight:"        "http://localhost:${REDISINSIGHT_PORT}"
  printf '%-22s %s\n' "MongoDB (Compass):"   "mongodb://localhost:${MONGO_PORT}/franchises"
  printf '%-22s %s\n' "Redis (redis-cli):"   "redis-cli -p ${REDIS_PORT}"
  printf '%-22s %s\n' "Actuator health:"     "$base/actuator/health"
  printf '%-22s %s\n' "Actuator metrics:"    "$base/actuator/metrics"
  echo "------------------------------------------------------------------"
  echo "Detener: ./stop.sh   (con --purge también borra los datos)"
}

open_browser() {
  local url="http://localhost:${APP_PORT}/swagger-ui.html"
  [ "$OPEN_BROWSER" -eq 1 ] || return 0
  if command -v open >/dev/null 2>&1; then
    open "$url" >/dev/null 2>&1 || true
  elif command -v xdg-open >/dev/null 2>&1 && [ -n "${DISPLAY:-}${WAYLAND_DISPLAY:-}" ]; then
    xdg-open "$url" >/dev/null 2>&1 || true
  elif command -v cmd.exe >/dev/null 2>&1; then
    cmd.exe /c start "" "$url" >/dev/null 2>&1 || true
  fi
}

check_docker
load_env
check_ports

info "Construyendo y levantando contenedores"
docker compose up -d --build

wait_for_health
print_summary
open_browser
