# Employee Expense & Invoice Management System

Phase 1 establishes the cloud-neutral source application foundation for the updated three-workload-VM Azure migration POC.

## Updated source architecture

| VM | OS | Responsibility |
|---|---|---|
| APP-VM | Ubuntu Server | Spring Boot API and FastAPI invoice-processing service |
| DB-VM | Ubuntu Server | PostgreSQL and Samba shared storage |
| FINANCE-VM | Ubuntu Server | Java finance batch and cron scheduling (later phase) |

```text
Users --HTTPS--> APP-VM
                  |-- Spring Boot (8080)
                  |-- FastAPI (127.0.0.1:8000)
                  +-- PostgreSQL:5432 --> DB-VM
                  +-- SMB share: /mnt/invoices --> DB-VM
FINANCE-VM ---------------- PostgreSQL:5432 --> DB-VM
FINANCE-VM ---------------- SMB share -------> DB-VM
```

Spring Boot and FastAPI run together on APP-VM. Spring Boot calls FastAPI over loopback. Do not expose FastAPI port 8000 to users or the wider network.

## Phase 1 scope

- Spring Boot application foundation and Actuator health endpoint.
- PostgreSQL datasource configuration through environment variables.
- FastAPI service foundation and health endpoint.
- Basic tests and operational documentation.
- Phase 2 adds the initial relational schema, Flyway migration, JPA entity mappings, and repositories. Business workflows, authentication flow, invoice storage logic, finance batch logic, Docker, Kubernetes, and Azure-specific dependencies remain out of scope.

## Repository layout

```text
expense-management-poc/
├── spring-expense-service/
├── invoice-processing-service/
├── database/
├── storage/smb/
├── deployment/{app-vm,data-vm,finance-vm}/
├── docs/source-architecture.md
└── .env.example
```

## Prerequisites

- Ubuntu Server 22.04/24.04 or compatible
- JDK 17+
- Maven 3.9+
- Python 3.11+
- PostgreSQL reachable from APP-VM

## Configure the database on DB-VM

Create a dedicated application role and database. Do not use the PostgreSQL superuser from the application.

```sql
CREATE ROLE expense_app LOGIN PASSWORD 'REPLACE_WITH_A_STRONG_PASSWORD';
CREATE DATABASE expense_management OWNER expense_app;
```

Restrict PostgreSQL TCP/5432 to APP-VM and FINANCE-VM using host firewall rules and `pg_hba.conf`. Use SCRAM-SHA-256 authentication.

## Configure and run Spring Boot on APP-VM

```bash
export DATABASE_HOST="db-vm"
export DATABASE_PORT="5432"
export DATABASE_NAME="expense_management"
export DATABASE_USERNAME="expense_app"
read -rsp "Database password: " DATABASE_PASSWORD; echo
export DATABASE_PASSWORD

cd spring-expense-service
mvn clean verify
mvn spring-boot:run
```

Check:

```bash
curl --fail http://127.0.0.1:8080/actuator/health
```

The health endpoint hides component details. Its health status includes the PostgreSQL datasource indicator when the database is configured and reachable.

## Configure and run FastAPI on APP-VM

```bash
cd invoice-processing-service
python3.11 -m venv .venv
source .venv/bin/activate
python -m pip install --upgrade pip
pip install -r requirements.txt
pytest
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Check:

```bash
curl --fail http://127.0.0.1:8000/health
```

Expected:

```json
{"status":"UP","service":"invoice-processing-service"}
```

FastAPI binds to loopback because it is an internal service called by Spring Boot. Its interactive docs are at `http://127.0.0.1:8000/docs` from APP-VM.

## Source deployment notes

- Run both services under dedicated, unprivileged Linux service accounts.
- Use systemd in the deployment phase; do not run services in interactive shells in production.
- Put Nginx or another reverse proxy in front of Spring Boot for TLS termination on TCP/443.
- Bind FastAPI to `127.0.0.1`; do not expose TCP/8000 to users or other VMs.
- Keep PostgreSQL data and Samba shared files on separate volumes on DB-VM.
- Mount the Samba share on APP-VM at `/mnt/invoices` in the file-storage phase.
- Keep secrets out of Git and shell history. Use protected environment files or systemd credentials for deployment.
- Flyway is enabled in Phase 2. On the first successful Spring Boot startup, it creates the ten business tables and `flyway_schema_history`; Hibernate then validates the schema. Back up any non-disposable database before applying migrations.

## Verification status

The Python source and tests can be checked with `pytest`. Java verification requires Maven and a JDK. If Maven is unavailable on your workstation, run `mvn clean verify` on your development machine or APP-VM before treating the Java build as validated.
