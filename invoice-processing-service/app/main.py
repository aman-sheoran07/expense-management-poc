
import logging
import os
from contextlib import asynccontextmanager

from fastapi import FastAPI, File, UploadFile

from app.services.invoice_service import save_invoice

SERVICE_NAME = "invoice-processing-service"

logging.basicConfig(
    level=os.getenv("LOG_LEVEL", "INFO").upper(),
    format="%(asctime)s %(levelname)s %(name)s %(message)s",
)

logger = logging.getLogger(SERVICE_NAME)


@asynccontextmanager
async def lifespan(_: FastAPI):
    logger.info("service_started")
    yield
    logger.info("service_stopped")


app = FastAPI(
    title="Invoice Processing Service",
    description="Invoice validation, storage and duplicate detection.",
    version="0.2.0",
    lifespan=lifespan,
)


@app.get("/health", tags=["operations"])
def health() -> dict[str, str]:
    return {"status": "UP", "service": SERVICE_NAME}


@app.post("/api/v1/invoices/upload", tags=["invoices"])
async def upload_invoice(file: UploadFile = File(...)) -> dict:
    metadata = await save_invoice(file)

    return {
        "message": "Invoice uploaded successfully.",
        "invoice": metadata,
    }
