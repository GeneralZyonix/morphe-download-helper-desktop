#!/bin/sh
# Keep this file in the same folder as MorpheDownloadHelperDesktop-v*.jar.
DIR="$(cd "$(dirname "$0")" && pwd)"
JAR="$(ls -t "$DIR"/MorpheDownloadHelperDesktop*.jar 2>/dev/null | head -n 1)"

if [ -z "$JAR" ]; then
    echo "Could not find MorpheDownloadHelperDesktop*.jar next to this file."
    echo "Keep this file in the same folder as the helper jar."
    printf "Press Enter to close..."
    read _dummy
    exit 1
fi

if ! command -v java >/dev/null 2>&1; then
    echo "Java 17 or newer was not found."
    echo "Install Java from https://adoptium.net/ and try again."
    printf "Press Enter to close..."
    read _dummy
    exit 1
fi

exec java -Dawt.useSystemAAFontSettings=lcd -Dswing.aatext=true -Dsun.java2d.uiScale.enabled=true -jar "$JAR" "$@"
