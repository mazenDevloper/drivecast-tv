#!/usr/bin/env bash
# DriveCast TV (the folder given) and this site player, pushed to «get-try»: the app fetches the player from a made-up release and puts it on by itself (tools/get-test.sh of main). Nothing of it is released
set -e; M=$(cd "$1" && pwd); cd "$(dirname "$0")/.."; W=$(mktemp -d); mkdir "$W/site"; (cd "$M" && git ls-files -co --exclude-standard | tar c -T - ) | tar x -C "$W"; git ls-files -co --exclude-standard | tar c -T - | tar x -C "$W/site"; R=$(git remote get-url origin); cd "$W"
find .github/workflows -type f ! -name get-test.yml -delete; rm -rf site/.github; sed -i 's/geckoview-armeabi-v7a:/geckoview-x86_64:/' site/app/build.gradle; sed -i "s/versionCode((System.getenv('GITHUB_RUN_NUMBER') ?: '1') as int)/versionCode 99/" site/app/build.gradle; grep -q 'versionCode 99' site/app/build.gradle
sed -i 's#SITEREL = "[^"]*"#SITEREL = "http://10.0.2.2:8098/site.apk"#' app/src/main/java/app/drivecast/tv/Update.java; grep -q '10.0.2.2:8098' app/src/main/java/app/drivecast/tv/Update.java
git init -q -b get-try; git add -A; git -c user.name=Claude -c user.email=noreply@anthropic.com commit -q -m "${2:-get-try}"; git push -q -f "$R" get-try; echo pushed; rm -rf "$W"
