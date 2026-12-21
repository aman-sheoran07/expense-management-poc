# APP-VM (Ubuntu)

Phase 1 services:
- Spring Boot on TCP/8080 (behind a reverse proxy).
- FastAPI on 127.0.0.1:8000 only.

Expose HTTPS/443 through Nginx in the deployment phase. Do not expose TCP/8000 to users or other VMs. Configure PostgreSQL connection values through environment variables.
