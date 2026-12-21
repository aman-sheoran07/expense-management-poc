-- Initial relational schema for Employee Expense & Invoice Management System.
-- PostgreSQL is the source of truth; application code owns workflow transitions.

CREATE TABLE departments (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL UNIQUE,
    cost_center VARCHAR(40) UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE users (
    id UUID PRIMARY KEY,
    username VARCHAR(80) NOT NULL UNIQUE,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(30) NOT NULL CHECK (role IN ('EMPLOYEE', 'MANAGER', 'FINANCE_ADMIN')),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE employees (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES users(id),
    employee_number VARCHAR(40) NOT NULL UNIQUE,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    department_id UUID REFERENCES departments(id),
    manager_id UUID REFERENCES employees(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT employees_manager_not_self CHECK (manager_id IS NULL OR manager_id <> id)
);

CREATE TABLE expense_claims (
    id UUID PRIMARY KEY,
    claim_number VARCHAR(40) NOT NULL UNIQUE,
    employee_id UUID NOT NULL REFERENCES employees(id),
    title VARCHAR(200) NOT NULL,
    description VARCHAR(2000),
    total_amount NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (total_amount >= 0),
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'SUBMITTED', 'UNDER_REVIEW', 'APPROVED', 'REJECTED', 'PROCESSING', 'REIMBURSED')),
    submitted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE expense_items (
    id UUID PRIMARY KEY,
    claim_id UUID NOT NULL REFERENCES expense_claims(id) ON DELETE CASCADE,
    category VARCHAR(50) NOT NULL,
    description VARCHAR(500) NOT NULL,
    expense_date DATE NOT NULL,
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE invoices (
    id UUID PRIMARY KEY,
    claim_id UUID NOT NULL REFERENCES expense_claims(id) ON DELETE CASCADE,
    original_filename VARCHAR(255) NOT NULL,
    stored_filename VARCHAR(100) NOT NULL UNIQUE,
    file_path VARCHAR(1000) NOT NULL UNIQUE,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL CHECK (file_size > 0),
    checksum VARCHAR(64) NOT NULL UNIQUE,
    processing_status VARCHAR(30) NOT NULL DEFAULT 'PENDING'
        CHECK (processing_status IN ('PENDING', 'VALIDATING', 'VALID', 'REJECTED', 'FAILED')),
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE approvals (
    id UUID PRIMARY KEY,
    claim_id UUID NOT NULL REFERENCES expense_claims(id) ON DELETE CASCADE,
    manager_id UUID NOT NULL REFERENCES employees(id),
    decision VARCHAR(20) NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED')),
    comments VARCHAR(2000),
    decided_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE audit_logs (
    id UUID PRIMARY KEY,
    entity_type VARCHAR(80) NOT NULL,
    entity_id UUID NOT NULL,
    action VARCHAR(100) NOT NULL,
    performed_by UUID REFERENCES users(id),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    details JSONB NOT NULL DEFAULT '{}'::jsonb
);

CREATE TABLE reimbursement_batches (
    id UUID PRIMARY KEY,
    batch_number VARCHAR(40) NOT NULL UNIQUE,
    status VARCHAR(30) NOT NULL DEFAULT 'CREATED'
        CHECK (status IN ('CREATED', 'PROCESSING', 'COMPLETED', 'FAILED')),
    created_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at TIMESTAMPTZ,
    file_path VARCHAR(1000),
    total_amount NUMERIC(16,2) NOT NULL DEFAULT 0 CHECK (total_amount >= 0)
);

CREATE TABLE reimbursement_items (
    id UUID PRIMARY KEY,
    batch_id UUID NOT NULL REFERENCES reimbursement_batches(id) ON DELETE CASCADE,
    claim_id UUID NOT NULL UNIQUE REFERENCES expense_claims(id),
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PROCESSING', 'REIMBURSED', 'FAILED')),
    processed_at TIMESTAMPTZ,
    failure_reason VARCHAR(1000)
);

CREATE INDEX idx_employees_department_id ON employees(department_id);
CREATE INDEX idx_employees_manager_id ON employees(manager_id);
CREATE INDEX idx_expense_claims_employee_created ON expense_claims(employee_id, created_at DESC);
CREATE INDEX idx_expense_claims_status_created ON expense_claims(status, created_at);
CREATE INDEX idx_expense_items_claim_id ON expense_items(claim_id);
CREATE INDEX idx_invoices_claim_id ON invoices(claim_id);
CREATE INDEX idx_approvals_claim_decided ON approvals(claim_id, decided_at DESC);
CREATE INDEX idx_audit_logs_entity ON audit_logs(entity_type, entity_id, occurred_at DESC);
CREATE INDEX idx_reimbursement_batches_status ON reimbursement_batches(status, created_at);
CREATE INDEX idx_reimbursement_items_batch_id ON reimbursement_items(batch_id);
