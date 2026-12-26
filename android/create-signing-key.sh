#!/usr/bin/env bash
# Creates the permanent key that signs Hearth. Run it once, in your own terminal.
#
# Android only installs an update if it is signed with the same key as the app already on the phone.
# So keep a safe copy of the whole folder: without it, you can't update the app.
set -euo pipefail
umask 077 # only you can read the files

folder="${HEARTH_SIGNING:-$HOME/hearth-signing}"
if [ -e "$folder/hearth.jks" ]; then
    echo "There is already a key in $folder. Nothing was changed."
    exit 1
fi

read -rsp "Choose a password (at least 6 characters): " HEARTH_PASSWORD; echo
read -rsp "Type it again: " again; echo
if [ "$HEARTH_PASSWORD" != "$again" ] || [ "${#HEARTH_PASSWORD}" -lt 6 ]; then
    echo "The passwords don't match, or are too short. Nothing was created."
    exit 1
fi
export HEARTH_PASSWORD

mkdir -p "$folder"
keytool -genkeypair -keystore "$folder/hearth.jks" -storetype PKCS12 -alias hearth \
    -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Hearth" -storepass:env HEARTH_PASSWORD
printf '%s' "$HEARTH_PASSWORD" > "$folder/password.txt" # the build reads it from here

echo "Done. Now copy the folder $folder somewhere safe that isn't this computer."
