#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

MODE="full"
if [[ "${1:-}" == "--fast" ]]; then
    MODE="fast"
elif [[ "${1:-}" == "--full" || -z "${1:-}" ]]; then
    MODE="full"
else
    echo "Usage: $0 [--fast|--full]" >&2
    exit 2
fi

if [[ -x "/tmp/gradle-8.11.1/bin/gradle" ]]; then
    GRADLE_BIN="/tmp/gradle-8.11.1/bin/gradle"
elif [[ -x "$ROOT_DIR/gradlew" ]]; then
    GRADLE_BIN="$ROOT_DIR/gradlew"
else
    GRADLE_BIN="$(command -v gradle)"
fi

echo "==> Running i18n parity check across 13 locales..."
python3 "$ROOT_DIR/scripts/i18n_sync.py" check

if [[ "$MODE" == "fast" ]]; then
    echo "==> Running fast Gradle verification ($GRADLE_BIN compileDebugKotlin testDebugUnitTest --no-daemon)..."
    "$GRADLE_BIN" compileDebugKotlin testDebugUnitTest --no-daemon
else
    echo "==> Running full Gradle verification ($GRADLE_BIN compileDebugKotlin compileReleaseKotlin testDebugUnitTest lintRelease --no-daemon)..."
    "$GRADLE_BIN" compileDebugKotlin compileReleaseKotlin testDebugUnitTest lintRelease --no-daemon
fi

python3 - "$MODE" << 'PY'
import glob
import sys
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path

mode = sys.argv[1]
tests = failures = errors = skipped = 0
for xp in sorted(glob.glob("app/build/test-results/testDebugUnitTest/TEST-*.xml")):
    r = ET.parse(xp).getroot()
    tests += int(r.attrib.get("tests", 0))
    failures += int(r.attrib.get("failures", 0))
    errors += int(r.attrib.get("errors", 0))
    skipped += int(r.attrib.get("skipped", 0))
print(f"Unit Tests: {tests} run, {failures} failures, {errors} errors, {skipped} skipped")

if mode == "full":
    lxml = Path("app/build/reports/lint-results-release.xml")
    if lxml.exists():
        c = Counter(iss.attrib.get("severity", "Unknown") for iss in ET.parse(lxml).getroot().findall("issue"))
        print(f"Lint Release: Error={c.get('Error', 0)}, Warning={c.get('Warning', 0)}, Hint/Info={c.get('Hint', 0) + c.get('Information', 0)}")
PY
