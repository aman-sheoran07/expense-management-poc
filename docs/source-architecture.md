# Source architecture — updated Plan A

## Workload placement

- APP-VM (Ubuntu): Spring Boot and FastAPI on one VM.
- DB-VM (Ubuntu): PostgreSQL and Samba. Keep database files and shared invoice/report files on separate filesystems or volumes.
- FINANCE-VM (Ubuntu): Java batch application and cron. This workload is intentionally retained as a VM for the later rehost demonstration.

## Communication

| Source | Destination | Port / protocol | Purpose |
|---|---|---:|---|
| Users | APP-VM | TCP 443 HTTPS | User-facing entry point through reverse proxy |
| Reverse proxy | Spring Boot | TCP 8080 HTTP | Application upstream |
| Spring Boot | FastAPI | TCP 8000 HTTP | Loopback-only service call |
| APP-VM | DB-VM | TCP 5432 PostgreSQL | Application persistence |
| APP-VM | DB-VM | TCP 445 SMB | Invoice/report share (later phase) |
| FINANCE-VM | DB-VM | TCP 5432 PostgreSQL | Batch processing |
| FINANCE-VM | DB-VM | TCP 445 SMB | Finance exports/reports |

## Configuration contract

Remote hosts, credentials, ports and filesystem paths are configuration values. Never hard-code source VM IP addresses in application code. Use DNS names or environment variables.

## Source-to-target boundary

The source application remains cloud-neutral. It does not depend on Azure SDKs, Blob Storage, Key Vault, AKS, Docker, Kubernetes, or other Azure-specific services.
