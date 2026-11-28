#!/usr/bin/env bash
set -e
ZIP="${1:-Yoru-Music-8_4_6.zip}"

sudo apt-get update
sudo apt-get install -y openjdk-21-jdk unzip wget adb
export JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(which javac)")")")"

unzip -qo "$ZIP"

export ANDROID_HOME="$HOME/android-sdk"
mkdir -p "$ANDROID_HOME/cmdline-tools"
if [ ! -d "$ANDROID_HOME/cmdline-tools/latest" ]; then
  wget -q https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip -O /tmp/cmdtools.zip
  unzip -q /tmp/cmdtools.zip -d "$ANDROID_HOME/cmdline-tools"
  mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
fi
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

yes | sdkmanager --licenses > /dev/null || true
sdkmanager "platform-tools" "platforms;android-37" "platforms;android-36" "ndk;27.0.12077973"

cd Mochy-Music-mochy-8.4.6
echo "sdk.dir=$ANDROID_HOME" > local.properties
chmod +x build.sh gradlew
./build.sh --debug

echo "Listo. El APK está en: $(pwd)/apk-generated/"
