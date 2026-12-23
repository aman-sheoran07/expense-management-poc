
#!/usr/bin/env bash
set -Eeuo pipefail

# APP-VM bootstrap for Ubuntu Server 24.04 LTS.
# Run after cloning the repository to /opt/expense-management-poc:
# sudo bash /opt/expense-management-poc/deployment/app-vm/install.sh

readonly APP_USER="expenseapp"
readonly APP_GROUP="expenseapp"
readonly APP_DIR="/opt/expense-management-poc"
readonly CONFIG_DIR="/etc/expense-management"
readonly INVOICE_MOUNT="/mnt/invoices"

log() {
    printf '[%s] %s\n' "$(date -u '+%Y-%m-%dT%H:%M:%SZ')" "$*"
}

fail() {
    log "ERROR: $*"
    exit 1
}

# Must run as root.
if [[ "${EUID}" -ne 0 ]]; then
    fail "Run this script with sudo or as root."
fi

# Verify operating system.
if [[ ! -f /etc/os-release ]]; then
    fail "Cannot identify operating system."
fi

# shellcheck source=/dev/null
source /etc/os-release

if [[ "${ID:-}" != "ubuntu" || "${VERSION_ID:-}" != "24.04" ]]; then
    fail "Ubuntu Server 24.04 LTS is required. Detected: ${PRETTY_NAME:-unknown}"
fi

# Verify repository before installing packages.
if [[ ! -f "${APP_DIR}/spring-expense-service/pom.xml" ]]; then
    fail "Repository not found or incomplete at ${APP_DIR}. Clone the repository there first."
fi

if [[ ! -f "${APP_DIR}/invoice-processing-service/requirements.txt" ]]; then
    fail "FastAPI requirements file is missing from the repository."
fi

log "Updating Ubuntu package indexes..."
apt-get update

log "Installing required packages..."
DEBIAN_FRONTEND=noninteractive apt-get install -y \
    ca-certificates \
    curl \
    git \
    openjdk-17-jdk-headless \
    maven \
    python3 \
    python3-venv \
    python3-pip \
    nginx \
    cifs-utils \
    rsync

log "Creating application service group..."

if ! getent group "${APP_GROUP}" >/dev/null; then
    groupadd --system "${APP_GROUP}"
fi

log "Creating application service account..."

if ! id "${APP_USER}" >/dev/null 2>&1; then
    useradd \
        --system \
        --gid "${APP_GROUP}" \
        --home-dir "${APP_DIR}" \
        --no-create-home \
        --shell /usr/sbin/nologin \
        "${APP_USER}"
else
    existing_group="$(id -gn "${APP_USER}")"

    if [[ "${existing_group}" != "${APP_GROUP}" ]]; then
        fail "Existing ${APP_USER} account has primary group ${existing_group}; expected ${APP_GROUP}."
    fi
fi

log "Preparing application and configuration directories..."

install -d -o root -g "${APP_GROUP}" -m 0750 "${APP_DIR}"
install -d -o root -g root -m 0750 "${CONFIG_DIR}"
install -d -o root -g root -m 0755 "${INVOICE_MOUNT}"

log "Checking installed runtimes..."

java -version
mvn -version
python3 --version
nginx -v

log "APP-VM base installation completed successfully."
log "Next: configure application environment, SMB mount, and systemd services."
