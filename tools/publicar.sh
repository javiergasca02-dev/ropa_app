#!/bin/bash
# Publica una versión: actualiza versionName/versionCode, hace commit y lo sube.
# GitHub Actions (release.yml, al cambiar versionName) compila y crea la etiqueta y la Release con el APK y las notas de CHANGELOG.md.
# Uso: tools/publicar.sh 0.5.0   (antes hay que añadir la sección "## [0.5.0]" a CHANGELOG.md)
set -e
cd "$(dirname "$0")/.."
VER="$1"; [ -z "$VER" ] && { echo "Falta la versión"; exit 1; }
grep -q "^## \[$VER\]" CHANGELOG.md || { echo "Añade primero '## [$VER]' a CHANGELOG.md"; exit 1; }
CODE=$(grep -o 'versionCode = [0-9]*' app/build.gradle.kts | grep -o '[0-9]*$')
sed -i "s/versionCode = $CODE/versionCode = $((CODE+1))/; s/versionName = \".*\"/versionName = \"$VER\"/" app/build.gradle.kts
git add -A
git commit -qm "Versión $VER

Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>
Claude-Session: https://claude.ai/code/session_015JUZEbRrrJjf7JPB2FPPQb"
git push -q origin main
echo "Versión $VER subida. GitHub Actions crea la etiqueta v$VER y la Release con el APK: https://github.com/javiergasca02-dev/ropa_app/releases/tag/v$VER"
