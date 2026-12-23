
let credentials = null;

const loginSection = document.getElementById("loginSection");
const dashboardSection = document.getElementById("dashboardSection");
const claimsContainer = document.getElementById("claimsContainer");
const logoutButton = document.getElementById("logoutButton");

const MAX_FILE_SIZE = 10 * 1024 * 1024;
const ALLOWED_EXTENSIONS = [".pdf", ".jpg", ".jpeg", ".png"];

function showMessage(elementId, message, isError = false) {
    const element = document.getElementById(elementId);
    element.textContent = message;
    element.className = isError ? "message error" : "message success";
}

async function apiRequest(path, options = {}) {
    if (!credentials) {
        throw new Error("Please log in first.");
    }

    const headers = {
        Authorization: `Basic ${credentials}`,
        ...options.headers
    };

    // Do not set Content-Type manually for FormData.
    if (options.body && !(options.body instanceof FormData)) {
        headers["Content-Type"] = "application/json";
    }

    const response = await fetch(path, {
        ...options,
        headers
    });

    if (response.status === 401 || response.status === 403) {
        credentials = null;
        showLogin();
        throw new Error("Session expired or access denied. Please log in again.");
    }

    if (!response.ok) {
        const responseText = await response.text();
        let message = responseText || `Request failed: ${response.status}`;

        try {
            const body = JSON.parse(responseText);
            if (typeof body.detail === "string") {
                message = body.detail;
            } else if (body.detail?.message) {
                message = body.detail.message;
            } else if (body.message) {
                message = body.message;
            } else if (body.error) {
                message = body.error;
            }
        } catch {
            // Keep original response text.
        }

        throw new Error(message);
    }

    if (response.status === 204) {
        return null;
    }

    const text = await response.text();
    return text ? JSON.parse(text) : null;
}

function showLogin() {
    loginSection.hidden = false;
    dashboardSection.hidden = true;
    logoutButton.hidden = true;
}

function showDashboard() {
    loginSection.hidden = true;
    dashboardSection.hidden = false;
    logoutButton.hidden = false;
}

function escapeHtml(value) {
    return String(value ?? "").replace(/[&<>"']/g, character => ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        '"': "&quot;",
        "'": "&#039;"
    })[character]);
}

function getClaimId(claim) {
    return claim.id ?? claim.claimId;
}

function formatFileSize(bytes) {
    const size = Number(bytes);

    if (!Number.isFinite(size)) return "Unknown size";
    if (size < 1024) return `${size} bytes`;
    if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;

    return `${(size / (1024 * 1024)).toFixed(2)} MB`;
}

function formatDate(value) {
    if (!value) return "Unknown date";

    const date = new Date(value);

    return Number.isNaN(date.getTime())
        ? "Unknown date"
        : date.toLocaleString();
}

function createClaimCard(claim, isDraft) {
    const claimId = getClaimId(claim);
    const card = document.createElement("article");

    card.className = "claim-card";

    card.innerHTML = `
        <div class="claim-heading">
            <div>
                <h4>${escapeHtml(claim.title)}</h4>
                <p class="claim-number">
                    ${escapeHtml(claim.claimNumber)}
                </p>
            </div>

            <span class="status">
                ${escapeHtml(claim.status)}
            </span>
        </div>

        <div class="claim-meta">
            <strong>Claim total:</strong>
            ${escapeHtml(claim.totalAmount ?? 0)}
            ${escapeHtml(claim.currency)}
        </div>
    `;

    if (isDraft) {
        const expenseSection = document.createElement("section");
        expenseSection.className = "expense-section";

        expenseSection.innerHTML = `
            <h4>1. Expense Details</h4>
            <p class="section-description">
                Record the amount you spent. This amount contributes
                to your claim total.
            </p>

            <form class="expense-form" data-claim-id="${escapeHtml(claimId)}">

                <div class="expense-grid">
                    <div>
                        <label>Category</label>
                        <input name="category" maxlength="50"
                               placeholder="Travel, Food, Medical..."
                               required>
                    </div>

                    <div>
                        <label>Expense Date</label>
                        <input name="expenseDate" type="date" required>
                    </div>

                    <div class="full">
                        <label>Description</label>
                        <input name="description" maxlength="500"
                               placeholder="Describe the expense"
                               required>
                    </div>

                    <div>
                        <label>Amount</label>
                        <input name="amount" type="number"
                               min="0.01" step="0.01"
                               placeholder="0.00" required>
                    </div>

                    <div>
                        <label>Currency</label>
                        <input name="currency" maxlength="3"
                               pattern="[A-Z]{3}"
                               value="${escapeHtml(claim.currency || "USD")}"
                               required>
                    </div>
                </div>

                <button type="submit" class="primary-button">
                    Save Expense
                </button>

                <p class="expense-message message" aria-live="polite"></p>
            </form>
        `;

        card.appendChild(expenseSection);
    }

    const receiptSection = document.createElement("section");
    receiptSection.className = "receipt-section";

    receiptSection.innerHTML = `
        <h4>${isDraft ? "2." : ""} Receipts & Invoices</h4>

        <p class="section-description">
            ${isDraft
        ? "Attach a receipt or invoice as proof of your expense."
        : "Receipts attached to this claim."}
        </p>

        <div class="invoice-list" data-claim-id="${escapeHtml(claimId)}">
            Loading receipts...
        </div>
    `;

    if (isDraft) {
        const uploadForm = document.createElement("form");
        uploadForm.className = "invoice-form";
        uploadForm.dataset.claimId = claimId;

        uploadForm.innerHTML = `
            <label>Choose receipt</label>

            <input
                type="file"
                name="file"
                accept=".pdf,.jpg,.jpeg,.png"
                required
            >

            <p class="file-hint">
                PDF, JPG, JPEG or PNG. Maximum size: 10 MB.
            </p>

            <button type="submit" class="secondary-button">
                Attach Receipt
            </button>

            <p class="invoice-message message" aria-live="polite"></p>
        `;

        receiptSection.appendChild(uploadForm);
    }

    card.appendChild(receiptSection);

    if (isDraft) {
        const actions = document.createElement("div");
        actions.className = "claim-actions";

        actions.innerHTML = `
            <button type="button"
                    class="submit-claim"
                    data-claim-id="${escapeHtml(claimId)}">
                Submit Claim
            </button>
        `;

        card.appendChild(actions);
    } else {
        const note = document.createElement("p");
        note.className = "claim-readonly";
        note.textContent = "Submitted claim — editing is disabled.";
        card.appendChild(note);
    }

    return card;
}

async function loadInvoicesForClaim(claimId) {
    // Find the element after the card has been added to the DOM.
    const invoiceList = Array.from(
        claimsContainer.querySelectorAll(".invoice-list")
    ).find(element => element.dataset.claimId === claimId);

    if (!invoiceList) return;

    try {
        const result = await apiRequest(
            `/api/v1/claims/${encodeURIComponent(claimId)}/invoices`
        );

        if (!invoiceList.isConnected) return;

        const invoices = Array.isArray(result)
            ? result
            : result?.content ?? result?.data ?? [];

        invoiceList.replaceChildren();

        if (!invoices.length) {
            const empty = document.createElement("p");
            empty.className = "empty-invoices";
            empty.textContent = "No receipts attached yet.";
            invoiceList.appendChild(empty);
            return;
        }

        invoices.forEach(invoice => {
            const item = document.createElement("div");
            item.className = "invoice-item";

            const name = document.createElement("strong");
            name.textContent = invoice.originalFilename || "Receipt";

            const details = document.createElement("p");
            details.textContent =
                `${formatFileSize(invoice.fileSize)} · ` +
                `${invoice.processingStatus || "Unknown"} · ` +
                `${formatDate(invoice.uploadedAt)}`;

            item.append(name, details);
            invoiceList.appendChild(item);
        });
    } catch (error) {
        if (invoiceList.isConnected) {
            invoiceList.textContent = `Unable to load receipts: ${error.message}`;
        }
    }
}

function renderClaims(data) {
    const claims = Array.isArray(data)
        ? data
        : data?.content ?? data?.data ?? [];

    claimsContainer.replaceChildren();

    const drafts = claims.filter(claim => claim.status === "DRAFT");
    const submitted = claims.filter(claim => claim.status !== "DRAFT");

    const invoiceClaimIds = [];

    function createGroup(title, groupClaims, isDraft) {
        const section = document.createElement("section");
        section.className = "claims-section";

        const heading = document.createElement("h3");
        heading.textContent = `${title} (${groupClaims.length})`;
        section.appendChild(heading);

        if (!groupClaims.length) {
            const empty = document.createElement("p");
            empty.className = "empty";
            empty.textContent = `No ${title.toLowerCase()} found.`;
            section.appendChild(empty);
            return section;
        }

        groupClaims.forEach(claim => {
            const id = getClaimId(claim);
            if (!id) return;

            section.appendChild(createClaimCard(claim, isDraft));
            invoiceClaimIds.push(String(id));
        });

        return section;
    }

    claimsContainer.appendChild(
        createGroup("Draft Claims", drafts, true)
    );

    claimsContainer.appendChild(
        createGroup("Submitted Claims", submitted, false)
    );

    // Important: load invoices only after cards are attached to the page.
    invoiceClaimIds.forEach(id => loadInvoicesForClaim(id));
}

async function loadClaims() {
    claimsContainer.textContent = "Loading claims...";

    try {
        const claims = await apiRequest("/api/v1/claims/my");
        renderClaims(claims);
    } catch (error) {
        claimsContainer.textContent = error.message;
    }
}

// Login
document.getElementById("loginForm").addEventListener("submit", async event => {
    event.preventDefault();

    const username = document.getElementById("username").value.trim();
    const password = document.getElementById("password").value;

    credentials = btoa(`${username}:${password}`);

    try {
        await apiRequest("/api/v1/claims/my");
        showDashboard();
        await loadClaims();
    } catch (error) {
        showMessage("loginMessage", error.message, true);
        credentials = null;
    }
});

// Create claim
document.getElementById("claimForm").addEventListener("submit", async event => {
    event.preventDefault();

    const payload = {
        title: document.getElementById("claimTitle").value.trim(),
        description: document.getElementById("claimDescription").value.trim(),
        currency: document.getElementById("claimCurrency").value.trim()
    };

    try {
        await apiRequest("/api/v1/claims", {
            method: "POST",
            body: JSON.stringify(payload)
        });

        showMessage("claimMessage", "Claim created successfully.");
        event.target.reset();
        document.getElementById("claimCurrency").value = "USD";

        await loadClaims();
    } catch (error) {
        showMessage("claimMessage", error.message, true);
    }
});

// Handle expense and receipt forms.
claimsContainer.addEventListener("submit", async event => {
    const form = event.target;

    if (form.matches(".expense-form")) {
        event.preventDefault();

        const claimId = form.dataset.claimId;
        const formData = new FormData(form);
        const message = form.querySelector(".expense-message");
        const button = form.querySelector('button[type="submit"]');

        const payload = {
            category: formData.get("category").trim(),
            description: formData.get("description").trim(),
            expenseDate: formData.get("expenseDate"),
            amount: Number(formData.get("amount")),
            currency: formData.get("currency").trim()
        };

        button.disabled = true;
        button.textContent = "Saving...";

        try {
            await apiRequest(
                `/api/v1/claims/${encodeURIComponent(claimId)}/items`,
                {
                    method: "POST",
                    body: JSON.stringify(payload)
                }
            );

            message.textContent = "Expense saved successfully.";
            message.className = "expense-message message success";

            await loadClaims();
        } catch (error) {
            message.textContent = error.message;
            message.className = "expense-message message error";
            button.disabled = false;
            button.textContent = "Save Expense";
        }

        return;
    }

    if (form.matches(".invoice-form")) {
        event.preventDefault();

        const claimId = form.dataset.claimId;
        const fileInput = form.querySelector('input[type="file"]');
        const message = form.querySelector(".invoice-message");
        const button = form.querySelector('button[type="submit"]');
        const file = fileInput.files[0];

        message.textContent = "";

        if (!file) {
            message.textContent = "Please select a receipt.";
            message.className = "invoice-message message error";
            return;
        }

        const extension = file.name
            .slice(file.name.lastIndexOf("."))
            .toLowerCase();

        if (!ALLOWED_EXTENSIONS.includes(extension)) {
            message.textContent = "Unsupported file type.";
            message.className = "invoice-message message error";
            return;
        }

        if (file.size === 0 || file.size > MAX_FILE_SIZE) {
            message.textContent = "File must be greater than 0 and no larger than 10 MB.";
            message.className = "invoice-message message error";
            return;
        }

        const uploadData = new FormData();
        uploadData.append("file", file);

        button.disabled = true;
        button.textContent = "Uploading...";

        try {
            await apiRequest(
                `/api/v1/claims/${encodeURIComponent(claimId)}/invoices`,
                {
                    method: "POST",
                    body: uploadData
                }
            );

            message.textContent = "Receipt attached successfully.";
            message.className = "invoice-message message success";

            form.reset();
            await loadInvoicesForClaim(claimId);
        } catch (error) {
            message.textContent = `Upload failed: ${error.message}`;
            message.className = "invoice-message message error";
        } finally {
            button.disabled = false;
            button.textContent = "Attach Receipt";
        }
    }
});

// Submit claim
claimsContainer.addEventListener("click", async event => {
    const button = event.target.closest(".submit-claim");

    if (!button || button.disabled) return;

    if (!confirm("Are you sure you want to submit this claim?")) {
        return;
    }

    button.disabled = true;
    button.textContent = "Submitting...";

    try {
        await apiRequest(
            `/api/v1/claims/${encodeURIComponent(button.dataset.claimId)}/submit`,
            { method: "POST" }
        );

        await loadClaims();
    } catch (error) {
        alert(error.message);
        button.disabled = false;
        button.textContent = "Submit Claim";
    }
});

document.getElementById("refreshButton").addEventListener("click", loadClaims);

logoutButton.addEventListener("click", () => {
    credentials = null;
    document.getElementById("password").value = "";
    showLogin();
});

showLogin();
