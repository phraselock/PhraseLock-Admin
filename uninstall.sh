#!/bin/bash
# plp-admin uninstaller
#
# Usage:
#   bash /opt/phraselock/uninstall-plp-admin.sh
#
# The installer puts it there. By hand:
#   curl -fsSL https://raw.githubusercontent.com/phraselock/PhraseLock-Admin/main/uninstall.sh -o uninstall-plp-admin.sh
#   bash uninstall-plp-admin.sh
#
set -euo pipefail

# Root is checked here rather than assumed via a hardcoded "sudo" in the
# usage above. $0 is a real file here (never piped), so re-exec'ing through
# sudo needs no re-download.
if [[ "$(id -u)" -ne 0 ]]; then
  if command -v sudo >/dev/null 2>&1; then
    exec sudo bash "$0" "$@"
  else
    echo "Error: this uninstaller must run as root, and 'sudo' is not installed on this system. Log in as root directly and re-run." >&2
    exit 1
  fi
fi

INSTALL_DIR="/opt/phraselock/admin"
SERVICE_NAME="plp-admin"
SERVICE_FILE="/etc/systemd/system/${SERVICE_NAME}.service"
NGINX_CONF="/etc/nginx/phraselock.d/plp-admin.conf"
NGINX_WEBAUTHN="/etc/nginx/phraselock.d/plp-webauthn.conf"

# ---------------------------------------------------------------------------
# Dialog tool
# ---------------------------------------------------------------------------
DIALOG=$(command -v whiptail 2>/dev/null || command -v dialog 2>/dev/null || true)
if [[ -z "$DIALOG" ]]; then
  echo "Error: whiptail or dialog is required." >&2
  exit 1
fi

# A database outside of the install directory (db.file) is not removed
DB_FILE=$(grep "^db.file=" "$INSTALL_DIR/application.properties" 2>/dev/null | cut -d= -f2- | tr -d '\r' || true)
DB_NOTE=""
if [[ -n "$DB_FILE" && "$DB_FILE" != "$INSTALL_DIR"/* ]]; then
  DB_NOTE="\n\nThe database is kept:\n  ${DB_FILE}"
fi

# ---------------------------------------------------------------------------
# Confirmation
# ---------------------------------------------------------------------------
if ! "$DIALOG" --title "plp-admin Uninstall" --defaultno --yesno \
    "This will stop and remove the plp-admin service and all its files in:\n\n  ${INSTALL_DIR}\n\nThis includes application.properties, mqtt.properties,\nkeepass.properties, all databases with users, FIDO keys\nand issued SmartCard certificates, and the CRL.${DB_NOTE}\n\nContinue?" \
    20 65; then
  echo "Aborted." >&2
  exit 0
fi

# ---------------------------------------------------------------------------
# Stop and disable service
# ---------------------------------------------------------------------------
echo "Stopping plp-admin..."
systemctl stop    "$SERVICE_NAME" 2>/dev/null || true
systemctl disable "$SERVICE_NAME" 2>/dev/null || true

# ---------------------------------------------------------------------------
# Remove service file, nginx include and install directory
# ---------------------------------------------------------------------------
systemctl disable --now plp-mosquitto-restart.path 2>/dev/null || true
rm -f "$SERVICE_FILE" /etc/systemd/system/plp-mosquitto-restart.{path,service} /opt/phraselock/restart-mosquitto.sh
systemctl daemon-reload

if [[ -f "$NGINX_CONF" || -f "$NGINX_WEBAUTHN" ]]; then
  rm -f "$NGINX_CONF" "$NGINX_WEBAUTHN"
  nginx -t 2>/dev/null && systemctl reload nginx 2>/dev/null || true
fi

# Mosquitto does not start without the revocation list, which is removed with the directory
MOSQ_CONF="/etc/mosquitto/conf_8883.d/ssl.conf"
if grep -q "^crlfile[[:space:]]*${INSTALL_DIR}/" "$MOSQ_CONF" 2>/dev/null; then
  sed -i "\\|^crlfile[[:space:]]*${INSTALL_DIR}/|d" "$MOSQ_CONF"
  systemctl try-restart mosquitto || true
fi

rm -rf "$INSTALL_DIR"
rm -f /opt/phraselock/uninstall-plp-admin.sh

# ---------------------------------------------------------------------------
# Done
# ---------------------------------------------------------------------------
"$DIALOG" --title "plp-admin Uninstall — Done" --msgbox \
"plp-admin has been removed.

Removed:
  - systemd service (${SERVICE_NAME})
  - nginx includes (${NGINX_CONF},
    ${NGINX_WEBAUTHN}), if present
  - restart of Mosquitto by plp-admin, if present
  - ${INSTALL_DIR}

Kept: the 'phraselock' system user and the log
/var/log/plp-admin.log. The old services plp-backend and
plp-custom are not touched (they stay disabled).
Remove the user manually if no longer needed:
  userdel phraselock" 21 65
