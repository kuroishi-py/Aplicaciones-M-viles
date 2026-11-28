#!/usr/bin/env bash
# Ejecuta las pruebas de los dos microservicios con informe de cobertura.
set -euo pipefail
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PYTHON="$RAIZ/.venv/bin/python"

for servicio in incidencias operaciones; do
  echo
  echo "=============== servicio-$servicio ==============="
  cd "$RAIZ/servicio-$servicio"
  "$PYTHON" -m pytest -q --cov=app --cov-report=term-missing
done
