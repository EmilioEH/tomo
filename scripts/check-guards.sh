#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

failures=0

fail() {
  echo "GUARD FAILED: $1" >&2
  failures=$((failures + 1))
}

# 1. Merged release manifest (and source manifests) must not contain INTERNET permission.
merged_manifest=""
if [[ -f "app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml" ]]; then
  merged_manifest="app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml"
else
  merged_manifest="$(find app/build/intermediates/merged_manifest/release -name 'AndroidManifest.xml' 2>/dev/null | head -n 1 || true)"
fi

if [[ -z "$merged_manifest" || ! -f "$merged_manifest" ]]; then
  fail "Merged release manifest not found under app/build/intermediates/merged_manifest/release/. Run ./gradlew :app:processReleaseMainManifest first."
else
  if matches="$(grep -n 'android\.permission\.INTERNET' "$merged_manifest" || true)" && [[ -n "$matches" ]]; then
    fail "INTERNET permission found in merged release manifest ($merged_manifest):"
    echo "$matches" >&2
  fi
fi

source_manifests="$(find app data -path '*/src/*/AndroidManifest.xml' -not -path '*/build/*' 2>/dev/null || true)"
if [[ -n "$source_manifests" ]]; then
  while IFS= read -r manifest; do
    if matches="$(grep -n 'android\.permission\.INTERNET' "$manifest" || true)" && [[ -n "$matches" ]]; then
      fail "INTERNET permission found in source manifest ($manifest):"
      echo "$matches" >&2
    fi
  done <<< "$source_manifests"
fi

# 2. No source file may reference UsbManager.
all_sources="$(find app core data -type f \( -name '*.kt' -o -name '*.java' \) -not -path '*/build/*' 2>/dev/null | sort || true)"
if [[ -n "$all_sources" ]]; then
  while IFS= read -r src; do
    if matches="$(grep -n 'UsbManager' "$src" || true)" && [[ -n "$matches" ]]; then
      fail "UsbManager reference found in $src:"
      echo "$matches" >&2
    fi
  done <<< "$all_sources"
fi

# 3. MidiInputPort may only appear inside data/midi/.
if [[ -n "$all_sources" ]]; then
  while IFS= read -r src; do
    case "$src" in
      data/midi/*) continue ;;
    esac
    if matches="$(grep -n 'MidiInputPort' "$src" || true)" && [[ -n "$matches" ]]; then
      fail "MidiInputPort reference found outside data/midi/ in $src:"
      echo "$matches" >&2
    fi
  done <<< "$all_sources"
fi

# 4. core/ modules must remain pure Kotlin (no android.* imports).
core_sources="$(find core -type f \( -name '*.kt' -o -name '*.java' \) -not -path '*/build/*' 2>/dev/null | sort || true)"
if [[ -n "$core_sources" ]]; then
  while IFS= read -r src; do
    if matches="$(grep -nE '^[[:space:]]*import[[:space:]]+android\.' "$src" || true)" && [[ -n "$matches" ]]; then
      fail "android.* import found in pure-Kotlin module file $src:"
      echo "$matches" >&2
    fi
  done <<< "$core_sources"
fi

# 5. No *.jks or *.keystore files may be tracked by git.
tracked_keystores="$(git ls-files | grep -E '\.(jks|keystore)$' || true)"
if [[ -n "$tracked_keystores" ]]; then
  fail "Tracked keystore file(s) found in git:"
  echo "$tracked_keystores" >&2
fi

if (( failures > 0 )); then
  echo "Guard checks failed ($failures violation group(s))." >&2
  exit 1
fi

echo "All guard checks passed."
