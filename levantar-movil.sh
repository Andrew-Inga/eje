#!/usr/bin/env bash
# Arranca el cliente movil en el emulador de Android:
#   compila el APK, enciende el emulador, instala la app y la abre.
# Requiere Android Studio instalado (SDK + un emulador creado).
# Los nodos servidores se levantan aparte con: bash levantar.sh
#   bash levantar-movil.sh

cd "$(dirname "$0")"

SDK="$HOME/Library/Android/sdk"
ADB="$SDK/platform-tools/adb"
EMU="$SDK/emulator/emulator"
JBR="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# el emulador no ve 127.0.0.1 de la PC; para el emulador la PC es 10.0.2.2
echo "== nota: en la app, host = 10.0.2.2 (emulador) o la IP LAN de la PC (telefono real) =="

# 1. elegir un emulador
AVD=$("$EMU" -list-avds 2>/dev/null | head -1)
if [ -z "$AVD" ]; then
  echo "No hay emuladores. Crea uno en Android Studio (Device Manager)."
  exit 1
fi

# 2. encender el emulador si no hay ninguno conectado
if ! "$ADB" devices | grep -q "emulator-"; then
  echo "== encendiendo emulador $AVD =="
  "$EMU" -avd "$AVD" >/dev/null 2>&1 &
  echo "== esperando a que el emulador arranque (puede tardar 1-2 min) =="
  "$ADB" wait-for-device
  while [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]; do
    sleep 2
  done
fi
echo "== emulador listo =="

# 3. compilar el APK con el JDK de Android Studio (el Java del sistema no sirve)
echo "== compilando APK =="
( cd mobile && JAVA_HOME="$JBR" ./gradlew :app:assembleDebug ) || { echo "fallo el build"; exit 1; }

# 4. instalar y abrir
echo "== instalando y abriendo la app =="
"$ADB" install -r mobile/app/build/outputs/apk/debug/app-debug.apk
"$ADB" shell am start -n com.example.dogmessenger/.MainActivity

echo "== listo. En la app: host 10.0.2.2, puerto 8899, un id y una clave =="
