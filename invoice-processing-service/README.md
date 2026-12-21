# Invoice Processing Service

Phase 1 establishes the FastAPI service process and health endpoint. It runs on APP-VM alongside Spring Boot and binds to loopback only.

```bash
python3.11 -m venv .venv
source .venv/bin/activate
python -m pip install --upgrade pip
pip install -r requirements.txt
pytest
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Check with `curl --fail http://127.0.0.1:8000/health`.

Invoice validation, checksum generation, duplicate detection and database integration are deferred to the invoice-processing phase.
