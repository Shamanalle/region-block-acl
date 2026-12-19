#!/usr/bin/env bash
# Prints the GitHub and store release notes of one version: its CHANGELOG.md section (English, then
# Russian) followed by a pointer to compatibility and installation instructions in the README.
# Usage: release-notes.sh <version or tag>, e.g. 1.0.0 or v1.0.0. Fails when the section is missing.
set -euo pipefail

version="${1#v}"
changelog="$(dirname "$0")/../../CHANGELOG.md"

section="$(awk -v v="$version" '
  { sub(/\r$/, "") }
  index($0, "## [" v "]") == 1 { found = 1; next }
  found && /^## \[/ { exit }
  found { print }
' "$changelog")"

if [ -z "$(printf '%s' "$section" | tr -d '[:space:]')" ]; then
  echo "CHANGELOG.md has no section for ${version}" >&2
  exit 1
fi

printf '%s\n\n---\n\n' "$section"
cat <<'NOTES'
**Compatibility & installation:** See [Compatibility](https://github.com/Shamanalle/region-block-acl#compatibility) in the README (Paper, Spigot, Purpur, and Folia 1.20.4 – 26.4.1, requires WorldGuard).

**Совместимость и установка:** См. раздел [Совместимость](https://github.com/Shamanalle/region-block-acl/blob/main/README.ru.md#совместимость) в README (Paper, Spigot, Purpur и Folia 1.20.4 – 26.4.1, требуется WorldGuard).
NOTES
