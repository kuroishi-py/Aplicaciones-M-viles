#!/usr/bin/env bash
# Levanta los dos microservicios de Saba Terreno en segundo plano.
#
#   ./iniciar.sh            escucha en todas las interfaces (el emulador y un
#                           teléfono en la misma red Wi-Fi pueden entrar)
#   ./iniciar.sh --detener  los apaga
#
# Logs:  backend/registros/incidencias.log  y  backend/registros/operaciones.log
set -euo pipefail

RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
VENV="$RAIZ/.venv"
REGISTROS="$RAIZ/registros"
PYTHON="$VENV/bin/python"

detener() {
  for servicio in incidencias operaciones; do
    archivo="$REGISTROS/$servicio.pid"
    if [[ -f "$archivo" ]]; then
      pid="$(cat "$archivo")"
      if kill -0 "$pid" 2>/dev/null; then
        kill "$pid" && echo "servicio-$servicio detenido (pid $pid)"
      fi
      rm -f "$archivo"
    fi
  done
}

if [[ "${1:-}" == "--detener" ]]; then
  detener
  exit 0
fi

if [[ ! -x "$PYTHON" ]]; then
  echo "No existe el entorno virtual. Créalo primero:"
  echo "  python3 -m venv backend/.venv"
  echo "  backend/.venv/bin/pip install -r backend/requirements.txt"
  exit 1
fi

detener
mkdir -p "$REGISTROS"

arrancar() {
  local servicio="$1" puerto="$2"
  cd "$RAIZ/servicio-$servicio"
  nohup "$PYTHON" -m uvicorn app.main:aplicacion --host 0.0.0.0 --port "$puerto" \
    > "$REGISTROS/$servicio.log" 2>&1 &
  echo $! > "$REGISTROS/$servicio.pid"
  echo "servicio-$servicio  ->  http://localhost:$puerto/docs   (pid $!)"
}

arrancar incidencias 8001
arrancar operaciones 8002

echo
echo "Esperando que respondan..."
for puerto in 8001 8002; do
  for _ in $(seq 30); do
    if curl -sf "http://localhost:$puerto/salud" > /dev/null; then
      echo "  puerto $puerto arriba"
      break
    fi
    sleep 0.3
  done
done
