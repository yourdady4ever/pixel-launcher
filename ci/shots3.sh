#!/bin/bash
# JostinOS 3 · Prisma: instala, recorre cada pantalla y toma capturas para revisar el diseño.
set -x
PKG=com.jostin.prisma
OUT=shots3
mkdir -p "$OUT"
adb install -r JostinOS3.apk
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb shell cmd package set-home-activity $PKG/.Home || true
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell appwidget grantbind --package $PKG --user 0 || true
adb shell cmd notification allow_listener $PKG/$PKG.Dots || true
adb shell "cmd notification post -S bigtext -t 'Mamá' recado 'No se te olvide pasar por las tortillas'" || true
adb logcat -c

start() { adb shell am start -n $PKG/.Home "$@"; }
snap() { sleep "${2:-4}"; adb exec-out screencap -p > "$OUT/$1.png"; }

adb shell input keyevent KEYCODE_HOME; snap 01_inicio 10
adb shell dumpsys meminfo $PKG | grep -E "TOTAL|Java Heap|Native Heap|Graphics" > "$OUT/memoria.txt" || true
start --es shot drawer; snap 02_cajon_color 4
start --es shot drawer --ei sort 1; snap 03_cajon_az 4
start --es shot "search:azul" --ei sort 0; snap 04_buscar_azul 4
start --es shot home --es palette atardecer --ei icons 1; snap 05_atardecer_prisma 6
start --es shot menu; snap 06_menu 3
start --es shot home --es palette neon --ei icons 2; snap 07_neon_cristal 6
start --es shot picker --es palette oceano --ei icons 0; snap 08_widgets 6
start --es shot home --es palette caramelo; snap 09_caramelo 6
adb shell am start -n $PKG/.Ajustes; snap 10_ajustes 4
adb shell input swipe 540 1900 540 500 300; snap 11_ajustes2 2

# Fluidez: páginas y cajón
start --es shot home --es palette auto; sleep 3
adb shell dumpsys gfxinfo $PKG reset > /dev/null
for i in 1 2 3; do
  adb shell input swipe 150 1200 900 1200 180; sleep 0.8
  adb shell input swipe 540 1700 540 500 200; sleep 1.2
  adb shell input keyevent KEYCODE_BACK; sleep 1.2
done
adb shell dumpsys gfxinfo $PKG | grep -E "Total frames|Janky|percentile" > "$OUT/fluidez.txt" || true
adb logcat -d | grep -E "AndroidRuntime|FATAL" -A12 | head -80 > "$OUT/errores.txt" || true
