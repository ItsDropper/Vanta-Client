#!/usr/bin/env bash
set -uo pipefail
root=$PWD
game=$root/game
mkdir -p "$game/config" "$game/mods" "$root/shots"
ids=(coords speed clock session combo)
{
  printf '{"elements":{'
  sep=""
  for i in "${!ids[@]}"; do
    printf '%s"vantahud.%s":{"enabled":true,"showInChat":true,"anchorX":0,"anchorY":0,"x":4,"y":%d,"scale":1}' \
      "$sep" "${ids[$i]}" $((40 + i * 14))
    sep=","
  done
  printf '}}'
} > "$game/config/steinloader-hud.json"
printf 'pauseOnLostFocus:false\nsoundCategory_master:0.0\n' > "$game/options.txt"

Xvfb :99 -screen 0 1280x720x24 -noreset &
export DISPLAY=:99
( n=0; while sleep 15; do n=$((n+1)); import -window root "$root/shots/$n.png" 2>/dev/null; done ) &
shooter=$!

args="-Dsteinbridge.gfx.api=vulkan -Dsteinbridge.bench=true -Dsteinbridge.bench.modes=current"
args="$args -Dsteinbridge.bench.only=spawn_flyover -Dsteinbridge.bench.scale=2 -Dsteinbridge.bench.quit=true"
args="$args -Dsteinbridge.bench.size=1280x720 -Dsteinbridge.bench.external=false -Dsteinbridge.bench.jfr=false"
(cd loader && timeout 900 ./gradlew runClient -Pstein.mcDir="$root/bridge/build/mc" \
  -Pstein.gameDir="$game" -Pstein.mods="$root/mods" -Pstein.runLog="$root/run.log" \
  -Pstein.jvmArgs="$args")
status=$?
kill $shooter

echo "=====GAMELOG====="
grep -iE "vanta|vulkan|stein loader|exception|error|bench" "$root/run.log" | head -150
echo "=====ENDLOG====="
cat "$game"/stein-bench/*summary* 2>/dev/null | head -40

# Screenshots go to the log as small JPEGs.
i=0
for f in $(ls "$root"/shots/*.png | sort -V); do
  i=$((i+1))
  echo "=====SHOT $i====="
  convert "$f" -resize 640x -quality 70 jpg:- | base64 -w 200
  echo "=====ENDSHOT====="
done
exit $status
