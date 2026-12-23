
from fastapi.testclient import TestClient

from app.main import app

PDF_CONTENT = b"%PDF-1.4\nTest invoice content\n%%EOF"


def test_upload_pdf_success(tmp_path, monkeypatch):
    monkeypatch.setenv("INVOICE_STORAGE_PATH", str(tmp_path))

    with TestClient(app) as client:
        response = client.post(
            "/api/v1/invoices/upload",
            files={"file": ("invoice.pdf", PDF_CONTENT, "application/pdf")},
        )

    assert response.status_code == 200

    invoice = response.json()["invoice"]

    assert invoice["original_filename"] == "invoice.pdf"
    assert invoice["content_type"] == "application/pdf"
    assert invoice["size_bytes"] == len(PDF_CONTENT)
    assert len(invoice["sha256"]) == 64

    assert (tmp_path / invoice["stored_filename"]).is_file()
    assert (tmp_path / f"{invoice['invoice_id']}.json").is_file()


def test_duplicate_upload_rejected(tmp_path, monkeypatch):
    monkeypatch.setenv("INVOICE_STORAGE_PATH", str(tmp_path))

    with TestClient(app) as client:
        first = client.post(
            "/api/v1/invoices/upload",
            files={"file": ("invoice.pdf", PDF_CONTENT, "application/pdf")},
        )

        second = client.post(
            "/api/v1/invoices/upload",
            files={"file": ("another-invoice.pdf", PDF_CONTENT, "application/pdf")},
        )

    assert first.status_code == 200
    assert second.status_code == 409
    assert "Duplicate invoice detected" in second.text


def test_unsupported_extension_rejected(tmp_path, monkeypatch):
    monkeypatch.setenv("INVOICE_STORAGE_PATH", str(tmp_path))

    with TestClient(app) as client:
        response = client.post(
            "/api/v1/invoices/upload",
            files={"file": ("invoice.exe", b"test", "application/octet-stream")},
        )

    assert response.status_code == 400


def test_invalid_file_signature_rejected(tmp_path, monkeypatch):
    monkeypatch.setenv("INVOICE_STORAGE_PATH", str(tmp_path))

    with TestClient(app) as client:
        response = client.post(
            "/api/v1/invoices/upload",
            files={"file": ("invoice.pdf", b"not a PDF", "application/pdf")},
        )

    assert response.status_code == 400


def test_empty_file_rejected(tmp_path, monkeypatch):
    monkeypatch.setenv("INVOICE_STORAGE_PATH", str(tmp_path))

    with TestClient(app) as client:
        response = client.post(
            "/api/v1/invoices/upload",
            files={"file": ("invoice.pdf", b"", "application/pdf")},
        )

    assert response.status_code == 400
