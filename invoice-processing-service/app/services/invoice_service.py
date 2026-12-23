
import hashlib
import json
import logging
import os
import tempfile
import uuid
from pathlib import Path

from fastapi import HTTPException, UploadFile, status

logger = logging.getLogger(__name__)

MAX_FILE_SIZE = 10 * 1024 * 1024
CHUNK_SIZE = 1024 * 1024

ALLOWED_EXTENSIONS = {
    ".pdf": "application/pdf",
    ".jpg": "image/jpeg",
    ".jpeg": "image/jpeg",
    ".png": "image/png",
}

FILE_SIGNATURES = {
    ".pdf": lambda data: data.startswith(b"%PDF-"),
    ".jpg": lambda data: data.startswith(b"\xff\xd8\xff"),
    ".jpeg": lambda data: data.startswith(b"\xff\xd8\xff"),
    ".png": lambda data: data.startswith(b"\x89PNG\r\n\x1a\n"),
}


def storage_directory() -> Path:
    configured_path = os.getenv("INVOICE_STORAGE_PATH", "./data/invoices")
    directory = Path(configured_path).expanduser().resolve()
    directory.mkdir(parents=True, exist_ok=True)
    return directory


def find_duplicate(directory: Path, file_hash: str) -> dict | None:
    for metadata_file in directory.glob("*.json"):
        try:
            metadata = json.loads(metadata_file.read_text(encoding="utf-8"))
            if metadata.get("sha256") == file_hash:
                return metadata
        except (OSError, json.JSONDecodeError):
            logger.warning("invalid_invoice_metadata file=%s", metadata_file.name)

    return None


async def save_invoice(upload: UploadFile) -> dict:
    original_name = Path(upload.filename or "").name
    extension = Path(original_name).suffix.lower()

    if not original_name or extension not in ALLOWED_EXTENSIONS:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Unsupported file extension. Allowed: PDF, JPG, JPEG, PNG.",
        )

    directory = storage_directory()
    temporary_path = None

    try:
        file_hash = hashlib.sha256()
        total_size = 0
        first_bytes = b""

        with tempfile.NamedTemporaryFile(
            mode="wb",
            dir=directory,
            prefix=".upload-",
            suffix=".tmp",
            delete=False,
        ) as temporary_file:
            temporary_path = Path(temporary_file.name)

            while chunk := await upload.read(CHUNK_SIZE):
                total_size += len(chunk)

                if total_size > MAX_FILE_SIZE:
                    raise HTTPException(
                        status_code=status.HTTP_413_REQUEST_ENTITY_TOO_LARGE,
                        detail="Maximum invoice size is 10 MB.",
                    )

                if len(first_bytes) < 8:
                    first_bytes += chunk[: 8 - len(first_bytes)]

                file_hash.update(chunk)
                temporary_file.write(chunk)

        if total_size == 0:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="Uploaded file is empty.",
            )

        if not FILE_SIGNATURES[extension](first_bytes):
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="File content does not match its extension.",
            )

        digest = file_hash.hexdigest()
        duplicate = find_duplicate(directory, digest)

        if duplicate:
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail={
                    "message": "Duplicate invoice detected.",
                    "existing_invoice_id": duplicate["invoice_id"],
                },
            )

        invoice_id = str(uuid.uuid4())
        stored_filename = f"{invoice_id}{extension}"

        final_file = directory / stored_filename
        metadata_file = directory / f"{invoice_id}.json"

        os.replace(temporary_path, final_file)
        temporary_path = None

        metadata = {
            "invoice_id": invoice_id,
            "original_filename": original_name,
            "stored_filename": stored_filename,
            "content_type": ALLOWED_EXTENSIONS[extension],
            "size_bytes": total_size,
            "sha256": digest,
        }

        try:
            with tempfile.NamedTemporaryFile(
                mode="w",
                encoding="utf-8",
                dir=directory,
                prefix=".metadata-",
                suffix=".tmp",
                delete=False,
            ) as metadata_temp:
                metadata_temp_path = Path(metadata_temp.name)
                json.dump(metadata, metadata_temp)

            os.replace(metadata_temp_path, metadata_file)

        except Exception:
            final_file.unlink(missing_ok=True)
            raise

        logger.info(
            "invoice_saved invoice_id=%s size_bytes=%s",
            invoice_id,
            total_size,
        )

        return metadata

    finally:
        if temporary_path is not None:
            temporary_path.unlink(missing_ok=True)

        await upload.close()
