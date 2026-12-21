#!/usr/bin/env bash
# Fetch a portable Android build toolchain into a temp folder.
# No admin rights, no system-wide changes.
#
# Usage:  bash ferrum-navee/android/scripts/fetch-toolchain.sh
# Env:    FERRUM_TC   target folder (default: /tmp/ferrum-tc)
#
# After this script:
#   export JAVA_HOME="$FERRUM_TC/jdk"
#   export ANDROID_HOME="$FERRUM_TC/sdk"
#   export ANDROID_NDK_HOME="$FERRUM_TC/sdk/ndk/27.2.12479018"
#   export PATH="$JAVA_HOME/bin:$FERRUM_TC/gradle/bin:$PATH"
set -euo pipefail

TC="${FERRUM_TC:-/tmp/ferrum-tc}"
mkdir -p "$TC"
cd "$TC"

if [ ! -x jdk/bin/java.exe ] && [ ! -x jdk/bin/java ]; then
  echo "== JDK 17 =="
  curl -fL --retry 3 -o jdk.zip \
    "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse?project=jdk"
  rm -rf jdk jdk-tmp
  mkdir jdk-tmp
  unzip -q jdk.zip -d jdk-tmp
  mv jdk-tmp/* jdk
  rm -rf jdk-tmp jdk.zip
fi
export JAVA_HOME="$TC/jdk"
export PATH="$JAVA_HOME/bin:$PATH"

if [ ! -x sdk/cmdline-tools/latest/bin/sdkmanager.bat ]; then
  echo "== Android command line tools =="
  curl -fL --retry 3 -o cmdline.zip \
    "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
  rm -rf sdk/cmdline-tools
  mkdir -p sdk/cmdline-tools
  unzip -q cmdline.zip -d sdk/cmdline-tools
  mv sdk/cmdline-tools/cmdline-tools sdk/cmdline-tools/latest
  rm cmdline.zip
fi

export ANDROID_HOME="$TC/sdk"
export ANDROID_SDK_ROOT="$TC/sdk"

echo "== SDK packages =="
yes | sdk/cmdline-tools/latest/bin/sdkmanager.bat --licenses >/dev/null || true
sdk/cmdline-tools/latest/bin/sdkmanager.bat \
  "platform-tools" \
  "platforms;android-35" \
  "build-tools;35.0.0" \
  "ndk;27.2.12479018"

if [ ! -x gradle/bin/gradle ]; then
  echo "== Gradle =="
  curl -fL --retry 3 -o gradle.zip "https://services.gradle.org/distributions/gradle-8.11.1-bin.zip"
  rm -rf gradle gradle-tmp
  mkdir gradle-tmp
  unzip -q gradle.zip -d gradle-tmp
  mv gradle-tmp/gradle-8.11.1 gradle
  rm -rf gradle-tmp gradle.zip
fi

echo "== done =="
"$JAVA_HOME/bin/java" -version
echo "JAVA_HOME=$JAVA_HOME"
echo "ANDROID_HOME=$ANDROID_HOME"
ls "$ANDROID_HOME/ndk"
