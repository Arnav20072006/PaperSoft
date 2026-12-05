#!/usr/bin/env bash
set -euo pipefail

sdk_root="${RUNNER_TEMP}/papersoft-android-sdk"
archive="${RUNNER_TEMP}/papersoft-android-tools.zip"
version=15859902
checksum=4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583

curl --fail --silent --show-error --location --retry 3 \
  "https://dl.google.com/android/repository/commandlinetools-linux-${version}_latest.zip" \
  --output "$archive"
printf '%s  %s\n' "$checksum" "$archive" | sha256sum --check

mkdir -p "$sdk_root/cmdline-tools"
unzip -q "$archive" -d "$sdk_root/cmdline-tools"
mv "$sdk_root/cmdline-tools/cmdline-tools" "$sdk_root/cmdline-tools/latest"

sdkmanager="$sdk_root/cmdline-tools/latest/bin/sdkmanager"
"$sdkmanager" --sdk_root="$sdk_root" --licenses < <(yes) > /dev/null
"$sdkmanager" --sdk_root="$sdk_root" "platforms;android-37.0" "build-tools;36.0.0" "platform-tools" "$@"

printf 'ANDROID_HOME=%s\nANDROID_SDK_ROOT=%s\n' "$sdk_root" "$sdk_root" >> "$GITHUB_ENV"
printf '%s\n' "$sdk_root/cmdline-tools/latest/bin" "$sdk_root/platform-tools" \
  "$sdk_root/emulator" >> "$GITHUB_PATH"
