#!/usr/bin/env bash
set -e

if [ "$#" -ne 4 ]; then
  echo "usage: create-user.sh <MEMBER|LIBRARIAN> <email> <password> \"<full name>\"" >&2
  exit 1
fi

ROLE=$1
EMAIL=$2
PASSWORD=$3
FULL_NAME=$4

case "$ROLE" in
  MEMBER|LIBRARIAN) ;;
  *) echo "unknown role '$ROLE': use MEMBER or LIBRARIAN" >&2; exit 1 ;;
esac

FIRST_NAME=${FULL_NAME%% *}
LAST_NAME=${FULL_NAME#* }
if [ "$LAST_NAME" = "$FULL_NAME" ]; then
  LAST_NAME=$FIRST_NAME
fi

cd "$(dirname "$0")"
if [ -f .env ]; then
  set -a
  . ./.env
  set +a
fi
: "${KEYCLOAK_ADMIN:?set KEYCLOAK_ADMIN in .env}"
: "${KEYCLOAK_ADMIN_PASSWORD:?set KEYCLOAK_ADMIN_PASSWORD in .env}"
case "$KEYCLOAK_ADMIN_PASSWORD" in
  "<"*) echo "KEYCLOAK_ADMIN_PASSWORD is still the placeholder: set the real value in .env" >&2; exit 1 ;;
esac

REALM=online-library
KCADM=(docker compose exec -T keycloak /opt/keycloak/bin/kcadm.sh)
export MSYS_NO_PATHCONV=1

"${KCADM[@]}" config credentials --server http://localhost:8180 --realm master \
  --user "$KEYCLOAK_ADMIN" --password "$KEYCLOAK_ADMIN_PASSWORD" >/dev/null \
  || { echo "cannot log in to Keycloak: is it running and are KEYCLOAK_ADMIN / KEYCLOAK_ADMIN_PASSWORD from .env the right ones?" >&2; exit 1; }

USER_ID=$("${KCADM[@]}" get users -r "$REALM" -q "email=$EMAIL" -q exact=true --fields id --format csv --noquotes | tr -d '\r' | head -n 1)

if [ -z "$USER_ID" ]; then
  "${KCADM[@]}" create users -r "$REALM" \
    -s "username=$EMAIL" -s "email=$EMAIL" -s emailVerified=true -s enabled=true \
    -s "firstName=$FIRST_NAME" -s "lastName=$LAST_NAME" >/dev/null
  USER_ID=$("${KCADM[@]}" get users -r "$REALM" -q "email=$EMAIL" -q exact=true --fields id --format csv --noquotes | tr -d '\r' | head -n 1)
  echo "created user $EMAIL"
else
  "${KCADM[@]}" update "users/$USER_ID" -r "$REALM" \
    -s emailVerified=true -s enabled=true \
    -s "firstName=$FIRST_NAME" -s "lastName=$LAST_NAME" >/dev/null
  echo "user $EMAIL already exists, updated"
fi

"${KCADM[@]}" set-password -r "$REALM" --userid "$USER_ID" --new-password "$PASSWORD"
"${KCADM[@]}" add-roles -r "$REALM" --uid "$USER_ID" --rolename "$ROLE"

# Every new account gets the realm default role, which includes MEMBER (self-registration, F3b).
# A LIBRARIAN must have only the LIBRARIAN role, so the default role is removed; checked first so reruns are no-ops.
if [ "$ROLE" = "LIBRARIAN" ]; then
  DEFAULT_ROLE=default-roles-online-library
  # Read into a variable first: a failing kcadm must stop the script (set -e), not look like "role absent".
  ASSIGNED_ROLES=$("${KCADM[@]}" get "users/$USER_ID/role-mappings/realm" -r "$REALM" --fields name --format csv --noquotes) \
    || { echo "cannot read the realm roles of $EMAIL: the default role was not checked" >&2; exit 1; }
  if printf '%s\n' "$ASSIGNED_ROLES" | tr -d '\r' | grep -qx "$DEFAULT_ROLE"; then
    "${KCADM[@]}" remove-roles -r "$REALM" --uid "$USER_ID" --rolename "$DEFAULT_ROLE"
    echo "removed the default role $DEFAULT_ROLE from $EMAIL"
  fi
fi
echo "$EMAIL has the $ROLE role"
