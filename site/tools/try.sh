#!/usr/bin/env bash
# the player as it is here, made for the emulator (another processor, the made-up site let in, opened from adb) and pushed to «site-try»; nothing of it is released
set -e; cd "$(dirname "$0")/.."; W=$(mktemp -d); git ls-files -co --exclude-standard | tar c -T - | tar x -C "$W"; R=$(git remote get-url origin); cd "$W"
sed -i 's/TEST = false/TEST = true/' app/src/main/java/app/drivecast/site/Main.java; sed -i 's#"https://\*/\*"#"https://*/*","http://10.0.2.2/*"#' app/src/main/assets/dc/manifest.json
sed -i 's/geckoview-armeabi-v7a:/geckoview-x86_64:/' app/build.gradle; sed -i 's/ android:permission="app.drivecast.SITE"//' app/src/main/AndroidManifest.xml; sed -i 's/registerReceiver(phone, q, "app.drivecast.SITE", null/registerReceiver(phone, q, null, null/g' app/src/main/java/app/drivecast/site/Main.java
git init -q -b site-try; git add -A; git -c user.name=Claude -c user.email=noreply@anthropic.com commit -q -m "${1:-site-try}"; git push -q -f "$R" site-try; echo pushed; rm -rf "$W"
