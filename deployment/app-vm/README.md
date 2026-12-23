# APP-VM Deployment Guide

## 1. Overview

APP-VM hosts the application components of the Expense Management POC.

| Component | Technology | Listening address |
|---|---|---|
| Reverse proxy | Nginx | TCP 80 initially; HTTPS 443 after TLS setup |
| Main application | Spring Boot | `127.0.0.1:8080` |
| Invoice processing | Python FastAPI | `127.0.0.1:8000` |
| Invoice storage | DB-VM Samba share | `/mnt/invoices` |

### Network communication

| Source | Destination | Port | Purpose |
|---|---|---:|---|
| Users | APP-VM | 443 | HTTPS application access |
| APP-VM | DB-VM | 5432 | PostgreSQL |
| APP-VM | DB-VM | 445 | SMB invoice storage |
| Spring Boot | FastAPI | 8000 | Local invoice processing |

PostgreSQL, SMB and FastAPI must not be publicly exposed.

## 2. Prerequisites

- Ubuntu Server 24.04 LTS.
- Java 17.
- Maven.
- Python 3 and virtual environment support.
- Nginx.
- Git.
- CIFS utilities.
- Access to the GitHub repository.
- DB-VM private IP and PostgreSQL credentials.
- Samba share and credentials from DB-VM.

Repository:

`https://github.com/aman-sheoran07/expense-management-poc.git`

## 3. Clone the repository

Clone the repository before running `install.sh`, because the installation script prepares the application directory.

```bash
sudo git clone \
  https://github.com/aman-sheoran07/expense-management-poc.git \
  /opt/expense-management-poc
```

## 4. Install APP-VM dependencies

Run the installation script from the cloned repository:

```bash
cd /opt/expense-management-poc

sudo bash deployment/app-vm/install.sh
```

Verify the installed software:

```bash
java -version
mvn -version
python3 --version
nginx -v
```

The current installation script targets Ubuntu 24.04 and uses its default Python runtime. Validate the existing Python dependencies and tests on that runtime before deployment.

## 5. Configure application environment

Create the configuration directory and copy the example:

```bash
sudo install -d -o root -g root -m 0750 /etc/expense-management

sudo install \
  -o root \
  -g root \
  -m 0600 \
  deployment/app-vm/app.env.example \
  /etc/expense-management/app.env
```

Edit the production configuration:

```bash
sudo nano /etc/expense-management/app.env
```

Update at least:

```bash
DATABASE_HOST=<DB_VM_PRIVATE_IP>
DATABASE_PORT=5432
DATABASE_NAME=expense_management
DATABASE_USERNAME=expense_app
DATABASE_PASSWORD=<ACTUAL_DATABASE_PASSWORD>
```

Keep the FastAPI URL local:

```bash
PYTHON_SERVICE_URL=http://127.0.0.1:8000
```

Set permissions:

```bash
sudo chown root:root /etc/expense-management/app.env
sudo chmod 600 /etc/expense-management/app.env
```

Never commit actual passwords or credentials to GitHub.

## 6. Configure invoice storage

FastAPI stores invoice files on the Samba share exported by DB-VM.

Expected mount point:

```text
/mnt/invoices
```

Create a dedicated Samba credentials file:

```bash
sudo install -d -o root -g root -m 0750 /etc/samba

sudo nano /etc/samba/expense-storage.cred
```

Contents:

```ini
username=<SAMBA_USERNAME>
password=<SAMBA_PASSWORD>
```

Secure the credentials:

```bash
sudo chown root:root /etc/samba/expense-storage.cred
sudo chmod 600 /etc/samba/expense-storage.cred
```

Add the following entry to `/etc/fstab`, replacing the DB-VM private IP and share name with the actual values:

```fstab
//<DB_VM_PRIVATE_IP>/invoices /mnt/invoices cifs credentials=/etc/samba/expense-storage.cred,vers=3.1.1,iocharset=utf8,uid=expenseapp,gid=expenseapp,file_mode=0640,dir_mode=0750,_netdev,nofail,x-systemd.automount 0 0
```

Load and test the mount:

```bash

# Reload systemd after modifying /etc/fstab.
sudo systemctl daemon-reload

# Start the automount unit.
sudo systemctl start mnt-invoices.automount

# Accessing the directory triggers the CIFS mount.
ls -la /mnt/invoices

# Verify that the actual filesystem is CIFS.
findmnt --target /mnt/invoices --types cifs

# Verify write access as the application service account.
sudo -u expenseapp touch /mnt/invoices/app-vm-write-test
sudo rm /mnt/invoices/app-vm-write-test

```

Verify that the mounted filesystem is the intended remote CIFS share, not just the local directory.

Test write access:

```bash
sudo -u expenseapp touch /mnt/invoices/app-vm-write-test
sudo rm /mnt/invoices/app-vm-write-test
```

Do not start FastAPI unless the intended Samba share is mounted and writable.

## 7. Build Spring Boot

```bash
cd /opt/expense-management-poc/spring-expense-service

sudo mvn clean verify
```

Verify the executable JAR:

```bash
ls -lh target/spring-expense-service-0.1.0-SNAPSHOT.jar
```

The JAR name must match the `ExecStart` path in `spring-expense.service`.

## 8. Prepare FastAPI

```bash
cd /opt/expense-management-poc/invoice-processing-service

sudo python3 -m venv .venv

sudo .venv/bin/pip install --upgrade pip

sudo .venv/bin/pip install -r requirements.txt
```

Run tests:

```bash
sudo .venv/bin/python -m pytest -v
```

Only proceed if dependency installation and tests succeed.

## 9. Configure systemd services

Copy the service definitions:

```bash
sudo cp /opt/expense-management-poc/deployment/app-vm/spring-expense.service \
  /etc/systemd/system/

sudo cp /opt/expense-management-poc/deployment/app-vm/invoice-processing.service \
  /etc/systemd/system/
```

Reload systemd:

```bash
sudo systemctl daemon-reload
```

Start FastAPI first:

```bash
sudo systemctl enable --now invoice-processing.service
```

Check its status:

```bash
sudo systemctl status invoice-processing.service
```

Test locally:

```bash
curl http://127.0.0.1:8000/health
```

Expected response:

```json
{
  "status": "UP",
  "service": "invoice-processing-service"
}
```

Start Spring Boot:

```bash
sudo systemctl enable --now spring-expense.service
```

Check its status:

```bash
sudo systemctl status spring-expense.service
```

Test the Spring Boot health endpoint:

```bash
curl http://127.0.0.1:8080/actuator/health
```

## 10. Configure Nginx

Copy the Nginx configuration:

```bash
sudo cp /opt/expense-management-poc/deployment/app-vm/nginx/expense-app.conf \
  /etc/nginx/sites-available/expense-app
```

Enable the site:

```bash
sudo ln -s \
  /etc/nginx/sites-available/expense-app \
  /etc/nginx/sites-enabled/expense-app
```

Disable the default site if enabled:

```bash
sudo rm -f /etc/nginx/sites-enabled/default
```

Validate the configuration:

```bash
sudo nginx -t
```

If validation succeeds:

```bash
sudo systemctl enable nginx
sudo systemctl restart nginx
```

Test the application through Nginx:

```bash
curl -I http://127.0.0.1/
```

**TLS note:** The initial configuration listens on HTTP port 80. Before exposing the application for normal use, configure a DNS name and TLS certificate, enable HTTPS on port 443, and redirect HTTP to HTTPS.

## 11. Verify deployment

Check all three services:

```bash
sudo systemctl status spring-expense.service
sudo systemctl status invoice-processing.service
sudo systemctl status nginx
```

Check listening ports:

```bash
sudo ss -lntp

# Confirm application services are bound to localhost.
sudo ss -lntp | grep -E ':(80|443|8080|8000)\b'

# Confirm the invoice share is mounted as CIFS.
findmnt --target /mnt/invoices --types cifs
```

Expected application listeners:

- Spring Boot: `127.0.0.1:8080` or the configured local listener.
- FastAPI: `127.0.0.1:8000`.
- Nginx: TCP 80 initially; TCP 443 after TLS configuration.

Verify storage:

```bash
findmnt /mnt/invoices
```

Verify Spring Boot connectivity to PostgreSQL using the application health endpoint and logs.

## 12. Troubleshooting

### Spring Boot logs

```bash
sudo journalctl -u spring-expense.service -n 100 --no-pager
```

Follow logs:

```bash
sudo journalctl -u spring-expense.service -f
```

### FastAPI logs

```bash
sudo journalctl -u invoice-processing.service -n 100 --no-pager
```

Follow logs:

```bash
sudo journalctl -u invoice-processing.service -f
```

### Nginx logs

```bash
sudo tail -f /var/log/nginx/error.log
```

### Check service failures

```bash
sudo systemctl --failed
```

### Check PostgreSQL connectivity

```bash
nc -vz <DB_VM_PRIVATE_IP> 5432
```

### Check Samba connectivity

```bash
nc -vz <DB_VM_PRIVATE_IP> 445
```

### Check Nginx configuration

```bash
sudo nginx -t
```

## 13. Security considerations

- Run Spring Boot and FastAPI under the dedicated `expenseapp` account.
- Keep database and Samba credentials in protected files.
- Never expose PostgreSQL or SMB publicly.
- Bind FastAPI to `127.0.0.1`.
- Expose application access through Nginx only.
- Restrict SSH to authorized administrator IP addresses.
- Use Azure NSGs to restrict inbound and outbound traffic.
- Configure HTTPS before normal external access.
- Keep application logs in journald.
- Verify the SMB mount before allowing invoice processing.

## 14. Deployment completion criteria

APP-VM deployment is considered successful when:

- [ ] Java and Maven are installed.
- [ ] Python dependencies install and tests pass.
- [ ] Spring Boot starts successfully.
- [ ] FastAPI starts successfully.
- [ ] FastAPI health endpoint responds.
- [ ] Spring Boot health endpoint responds.
- [ ] PostgreSQL connectivity works over the private network.
- [ ] Samba share is mounted and writable.
- [ ] Invoice upload succeeds and files appear on DB-VM storage.
- [ ] Nginx proxies requests to Spring Boot.
- [ ] HTTPS is configured before normal external access.
- [ ] Both application services restart automatically after VM reboot.

---

**Note:** This guide documents the intended deployment procedure. Validate each step against the actual DB-VM configuration and the final Azure network settings before executing it.