#!/bin/sh
# Replaces FTC-Sim.app with the one in a downloaded zip and starts it. FTC-Sim runs this as it closes (MacUpdate):
#   replace-mac-app.sh <process id of FTC-Sim> <zip> <FTC-Sim.app>
# The old application is moved aside, not deleted, until the new one is in its place, so a failure leaves one that works.
pid=$1
zip=$2
app=$3
new="$app.new"
old="$app.old"

waited=0
while kill -0 "$pid" 2>/dev/null; do
    if [ "$waited" -ge 60 ]; then
        echo "FTC-Sim is still running, so it was not updated"
        exit 1
    fi
    waited=$((waited + 1))
    sleep 1
done

# A run that was cut short between the two moves left only the old one.
if [ ! -e "$app" ] && [ -e "$old" ]; then
    mv "$old" "$app"
fi
rm -rf "$new" "$old"

if mkdir "$new" && ditto -x -k "$zip" "$new" && [ -x "$new/FTC-Sim.app/Contents/MacOS/FTC-Sim" ]; then
    if mv "$app" "$old"; then
        if mv "$new/FTC-Sim.app" "$app"; then
            rm -rf "$old"
            echo "FTC-Sim was updated"
        else
            mv "$old" "$app"
            echo "the new FTC-Sim could not be put in place; the old one was kept"
        fi
    else
        echo "the old FTC-Sim could not be moved; it was kept"
    fi
else
    echo "the new FTC-Sim could not be unpacked; the old one was kept"
fi
rm -rf "$new"
open "$app"
