#!/usr/bin/env bash
# Release gate for Pixel IMS X: checks one signed release APK before it is
# published. Runs in .github/workflows/release-gate.yml and by hand on a
# disposable emulator (never on a phone: it uninstalls the app and clears logcat).
#
#   bash scripts/release-apk-smoke.sh <dir with exactly one APK> <log dir>
#
# Works with the bash 3.2 that macOS ships. Exit status 0 means PASS.
set -Eeuo pipefail
export LC_ALL=C

pkg='io.github.bkaganovich_stack.pixelimsx'
component="$pkg/dev.bluehouse.enablevolte.HomeActivity"
candidate_dir="${1:?Pass the directory containing the signed APK}"
logs="${2:?Pass a directory for logs}"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${sdk:?Android SDK path is not set (ANDROID_HOME)}"
bt="$sdk/build-tools/${BUILD_TOOLS_VERSION:-36.0.0}"

die() {
  printf 'ERROR: %s\n' "$*" >&2
  exit 1
}
sha256() {
  if command -v sha256sum > /dev/null; then sha256sum "$1"; else shasum -a 256 "$1"; fi
}

mkdir -p "$logs"
[[ -d "$candidate_dir" ]] || die "APK directory not found: $candidate_dir"
for tool in apksigner aapt2 dexdump; do
  [[ -x "$bt/$tool" ]] || die "Missing $bt/$tool"
done

# Exactly one APK, so the gate can never check a different file than the one published.
apk=''
count=0
while IFS= read -r -d '' f; do
  apk=$f
  count=$((count + 1))
done < <(find "$candidate_dir" -type f -name '*.apk' -print0)
((count == 1)) || die "Expected exactly one APK in $candidate_dir, got $count"

# --- Static checks: no emulator needed --------------------------------------
sha256 "$apk" | tee "$logs/apk-sha256.txt"
"$bt/apksigner" verify --print-certs "$apk" | tee "$logs/signature.txt" ||
  die "APK is not signed or the signature is invalid"
"$bt/aapt2" dump badging "$apk" > "$logs/badging.txt"
grep -Fq "package: name='$pkg'" "$logs/badging.txt" || die "Wrong application ID"
if grep -q '^application-debuggable' "$logs/badging.txt"; then
  die "APK is debuggable"
fi

tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT
unzip -q -j "$apk" 'classes*.dex' -d "$tmp" || die "APK contains no DEX files"
: > "$logs/platform-classes.txt"
for dex in "$tmp"/classes*.dex; do
  [[ -f "$dex" ]] || die "APK contains no DEX files"
  "$bt/dexdump" "$dex" > "$tmp/dexdump.txt"
  # Class definitions (not references) of packages Android already ships.
  # 2.3.0 bundled org.json this way and failed bytecode verification at launch.
  awk '/Class descriptor/ && /L(org\/json|org\/apache\/http|org\/xmlpull)\//' \
    "$tmp/dexdump.txt" >> "$logs/platform-classes.txt"
done

if [[ "${STATIC_ONLY:-0}" == 1 ]]; then
  if [[ -s "$logs/platform-classes.txt" ]]; then
    cat "$logs/platform-classes.txt" >&2
    die "APK bundles definitions of platform classes"
  fi
  echo "Static release checks passed for $pkg"
  exit 0
fi

# --- Runtime checks on a disposable emulator ---------------------------------
qemu="$(adb shell getprop ro.boot.qemu | tr -d '\r')$(adb shell getprop ro.kernel.qemu | tr -d '\r')"
[[ "$qemu" == *1* ]] || die "adb target is not an emulator; refusing to uninstall the app or clear logcat"

# Start from a clean install even on a reused AVD.
adb uninstall "$pkg" > /dev/null 2>&1 || true
adb install "$apk" | tee "$logs/install.txt"
grep -qE '^Success[[:space:]]*$' "$logs/install.txt" || die "APK installation failed"
adb logcat -b all -c
compile_status=0
adb shell cmd package compile -m verify -f "$pkg" | tee "$logs/compile.txt" || compile_status=$?
# All tags: some ART builds log under a versioned dex2oat tag.
adb logcat -d -v brief -b all > "$logs/compile-logcat.txt"
launch_status=0
adb shell am start -W -n "$component" | tee "$logs/launch.txt" || launch_status=$?
sleep 5
adb logcat -d -b crash -v brief > "$logs/crash.txt"
adb logcat -d -v brief -b all > "$logs/launch-logcat.txt"
pid_status=0
adb shell pidof "$pkg" > "$logs/pid.txt" || pid_status=$?
adb exec-out screencap -p > "$logs/screen.png" 2> /dev/null || true

failed=0
if [[ -s "$logs/platform-classes.txt" ]]; then
  cat "$logs/platform-classes.txt" >&2
  echo 'FAIL: APK bundles definitions of platform classes' >&2
  failed=1
fi
if ((compile_status != 0)) || ! grep -qE '^Success[[:space:]]*$' "$logs/compile.txt"; then
  echo 'FAIL: forced ART verification did not succeed' >&2
  failed=1
fi
# "hiddenapi: ... denied" lines are expected (hidden APIs go through Shizuku) and do not match.
if grep -Ei '(dex2oat|[/ ]art\().*(failed to verify|verification error|VerifyError|Rejecting class)' \
  "$logs/compile-logcat.txt" >&2; then
  echo 'FAIL: ART reported a bytecode verification error' >&2
  failed=1
fi
if ((launch_status != 0 || pid_status != 0)) || [[ ! -s "$logs/pid.txt" ]] ||
  ! grep -qiE '^Status:[[:space:]]+ok[[:space:]]*$' "$logs/launch.txt"; then
  echo 'FAIL: HomeActivity did not start cleanly or the process exited' >&2
  failed=1
fi
# Only crashes of this app or its own subprocesses count.
if awk -v pkg="$pkg" '
  /Process: / {
    name = $0; sub(/^.*Process: /, "", name); sub(/,.*/, "", name)
    if (name == pkg || index(name, pkg ":") == 1) found = 1
  }
  END { exit !found }
' "$logs/crash.txt"; then
  echo 'FAIL: crash buffer contains a crash from Pixel IMS X' >&2
  failed=1
fi
((failed == 0)) || die "Release smoke test failed; see $logs"
echo "Release smoke test passed for $pkg"
