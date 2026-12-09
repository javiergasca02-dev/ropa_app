#!/bin/bash
# Sube lo pendiente, espera a que GitHub Actions compile y muestra errores.
# Uso: tools/comprobar.sh "mensaje de commit"
set -e
cd "$(dirname "$0")/.."
git add -A
git diff --cached --quiet || git commit -qm "${1:-cambios}

Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>
Claude-Session: https://claude.ai/code/session_015JUZEbRrrJjf7JPB2FPPQb"
git push -q
SHA=$(git rev-parse HEAD)
REPO=javiergasca02-dev/ropa_app
for i in $(seq 1 55); do
  sleep 10
  r=$(curl -s -H "Accept: application/vnd.github.raw" "https://api.github.com/repos/$REPO/contents/estado.txt?ref=ci-log" || true)
  case "$r" in
    *$SHA*) echo "RESULTADO: $r"
      curl -s -H "Accept: application/vnd.github.raw" "https://api.github.com/repos/$REPO/contents/errores.txt?ref=ci-log" | head -${2:-60}
      exit 0;;
  esac
done
echo "Sin resultado a tiempo"
