#!/bin/bash
# ============================================================
# E-Hospital - Flyway Migration File Generator
# ============================================================
# Usage:
#   ./create-migration.sh <service-name> <migration-description>
#
# Examples:
#   ./create-migration.sh auth add_oauth_providers
#   ./create-migration.sh user add_department_table
#   ./create-migration.sh notification add_whatsapp_channel
# ============================================================

if [ $# -lt 2 ]; then
    echo ""
    echo "Usage: ./create-migration.sh <service-name> <migration-description>"
    echo ""
    echo "Available services:"
    echo "  auth           → auth-service"
    echo "  user           → user-service"
    echo "  notification   → notification-service"
    echo ""
    echo "Examples:"
    echo "  ./create-migration.sh auth add_oauth_providers"
    echo "  ./create-migration.sh user add_department_table"
    echo "  ./create-migration.sh notification add_whatsapp_channel"
    echo ""
    exit 1
fi

SERVICE_NAME=$1
DESCRIPTION=$2
TIMESTAMP=$(date +"%Y%m%d%H%M%S")

case $SERVICE_NAME in
    auth)
        SERVICE_DIR="auth-service"
        PREFIX="auth"
        ;;
    user)
        SERVICE_DIR="user-service"
        PREFIX="user"
        ;;
    notification)
        SERVICE_DIR="notification-service"
        PREFIX="notification"
        ;;
    *)
        echo "ERROR: Unknown service '${SERVICE_NAME}'"
        echo "Available services: auth, user, notification"
        exit 1
        ;;
esac

MIGRATION_DIR="${SERVICE_DIR}/src/main/resources/db/migration"
FILENAME="${PREFIX}_${TIMESTAMP}__${DESCRIPTION}.sql"
FILEPATH="${MIGRATION_DIR}/${FILENAME}"

mkdir -p "$MIGRATION_DIR"

cat > "$FILEPATH" << EOF
-- Migration: ${DESCRIPTION}
-- Service:   ${SERVICE_DIR}
-- Created:   $(date +"%Y-%m-%d %H:%M:%S")

-- Write your SQL migration below

EOF

echo ""
echo "Migration file created:"
echo "  ${FILEPATH}"
echo ""
