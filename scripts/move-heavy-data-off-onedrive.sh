#!/usr/bin/env bash
# Keeps source/docs in OneDrive; moves caches, JDK, DB, and build output to
# ~/Library/Application Support/digital-queue-system/ and symlinks back.
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LOCAL_ROOT="${HOME}/Library/Application Support/digital-queue-system"

mkdir -p "${LOCAL_ROOT}"

link_dir() {
  local rel="$1"
  local dest_name="$2"
  local src="${PROJECT_ROOT}/${rel}"
  local dest="${LOCAL_ROOT}/${dest_name}"

  mkdir -p "$(dirname "${src}")"

  if [[ -L "${src}" ]]; then
    echo "OK (already linked): ${rel}"
    return 0
  fi

  if [[ -d "${src}" ]]; then
    echo "Moving ${rel} -> ${dest}"
    mv "${src}" "${dest}"
  elif [[ ! -e "${src}" ]]; then
    mkdir -p "${dest}"
  else
    echo "Skip ${rel}: not a directory"
    return 0
  fi

  ln -s "${dest}" "${src}"
  echo "Linked ${rel} -> ${dest}"
}

export PATH="${HOME}/.docker/bin:/usr/local/bin:/opt/homebrew/bin:${PATH}"
if docker compose version &>/dev/null; then
  (cd "${PROJECT_ROOT}" && docker compose down) || true
fi

link_dir ".gradle-home" ".gradle-home"
link_dir "tools" "tools"
link_dir ".docker-data" ".docker-data"
link_dir "backend/build" "backend-build"
link_dir "backend/.gradle" "backend-dot-gradle"

echo ""
echo "Done. Heavy data lives at:"
echo "  ${LOCAL_ROOT}"
echo "OneDrive will only sync the symlink names (tiny), not the bulk data."
echo "Restart: docker compose up -d  (from project root)"