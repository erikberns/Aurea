#!/usr/bin/env sh
# OWASP ZAP contra el sistema levantado con docker compose (eje D: 0 alertas High).
#   MODO=baseline  escaneo pasivo de la tienda (rápido, se usa en el CI)
#   MODO=completo  escaneo activo de la tienda (ataca formularios y parámetros; ~15-30 min)
#   MODO=api       escaneo activo de la API a partir del contrato OpenAPI (/v3/api-docs)
# Variables: OBJETIVO (tienda, por defecto http://localhost:5173), API (backend, http://localhost:8080),
#            RED (host en Linux; en Windows/Mac usar RED=bridge con OBJETIVO=http://host.docker.internal:5173
#            y API=http://host.docker.internal:8080).
# Escaneo activo autenticado (Clase 15, eje D): con ADMIN_EMAIL y ADMIN_PASSWORD (los del .env), los modos completo y
# api inician sesión como administrador y ZAP manda el JWT en cada pedido (cabecera Authorization). Ataca la API
# con permisos reales y genera datos: correrlo sobre una base descartable, nunca sobre la de la demo (DEF-25).
set -u
MODO="${MODO:-baseline}"
OBJETIVO="${OBJETIVO:-http://localhost:5173}"
API="${API:-http://localhost:8080}"
RED="${RED:-host}"
# Git Bash (Windows) convierte rutas tipo /zap/wrk en C:/Program Files/Git/...: se desactiva y se usa la ruta de Windows.
export MSYS_NO_PATHCONV=1
CARPETA="$(cd "$(dirname "$0")/.." && (pwd -W 2>/dev/null || pwd))"
mkdir -p "$CARPETA/resultados/zap"
chmod 777 "$CARPETA/resultados/zap" 2>/dev/null || true

TOKEN=""
ADMIN_PASSWORD="$(printf '%s' "${ADMIN_PASSWORD:-}" | tr -d '\r')"
ADMIN_EMAIL="$(printf '%s' "${ADMIN_EMAIL:-admin@aurea.com}" | tr -d '\r')"
BASE_LOCAL="${LOCAL_URL:-http://localhost:8080}"
if [ "$MODO" != "baseline" ] && [ -n "$ADMIN_PASSWORD" ]; then
  # Mismo login que pruebas/contrato/schemathesis.sh: el token CSRF va en la cabecera y en la cookie.
  CSRF=$(curl -fsS "$BASE_LOCAL/api/csrf" | sed -E 's/.*"token":"([^"]+)".*/\1/')
  TOKEN=$(curl -sS -D - -o /dev/null -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $CSRF" \
    -H "Cookie: XSRF-TOKEN=$CSRF" \
    -d "{\"email\":\"$ADMIN_EMAIL\",\"contrasena\":\"$ADMIN_PASSWORD\"}" \
    "$BASE_LOCAL/api/usuarios/autenticar" | tr -d '\r' | sed -n 's/^[Aa]uthorization: Bearer //p')
  if [ -z "$TOKEN" ]; then
    echo "No se pudo iniciar sesión como administrador (revisar ADMIN_EMAIL y ADMIN_PASSWORD): se corta para no escanear a medias."
    exit 1
  fi
  # ZAP agrega esta cabecera a todos los pedidos (variables de los escaneos empaquetados de ZAP).
  export ZAP_AUTH_HEADER="Authorization"
  export ZAP_AUTH_HEADER_VALUE="Bearer $TOKEN"
  echo "Escaneo autenticado como administrador."
fi
NOMBRE="zap-$MODO${TOKEN:+-autenticado}"

case "$MODO" in
  baseline) set -- zap-baseline.py -t "$OBJETIVO" -m 3 ;;
  completo) set -- zap-full-scan.py -t "$OBJETIVO" -m 5 ;;
  api)
    if [ -n "$TOKEN" ]; then
      # Sin las operaciones que cerrarían la sesión o cambiarían al administrador en medio del escaneo.
      curl -fsS "$BASE_LOCAL/v3/api-docs" -o "$CARPETA/resultados/zap/openapi.json" || exit 1
      node "$CARPETA/zap/preparar-openapi.mjs" "$CARPETA/resultados/zap/openapi.json" "$API" || exit 1
      set -- zap-api-scan.py -t /zap/wrk/openapi.json -f openapi
    else
      set -- zap-api-scan.py -t "$API/v3/api-docs" -f openapi
    fi ;;
  *) echo "MODO desconocido: $MODO"; exit 2 ;;
esac

# -I: no cortar por advertencias (Medium/Low); la condición de la entrega se evalúa abajo (solo High).
# ${TOKEN:+...}: solo en el modo autenticado se pasan las variables (el valor no se imprime).
docker run --rm --network "$RED" ${TOKEN:+-e ZAP_AUTH_HEADER -e ZAP_AUTH_HEADER_VALUE} \
  -v "$CARPETA/resultados/zap:/zap/wrk:rw" ghcr.io/zaproxy/zaproxy:stable \
  "$@" -I -r "$NOMBRE.html" -J "$NOMBRE.json" -w "$NOMBRE.md"

node "$CARPETA/zap/sin-alertas-altas.mjs" "$CARPETA/resultados/zap/$NOMBRE.json"
