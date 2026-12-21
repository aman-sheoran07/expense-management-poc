# Shared storage contract

The source application will use a filesystem path configured by `INVOICE_STORAGE_PATH`. In the VM environment, APP-VM and FINANCE-VM will mount a Samba share exported by DB-VM.

Phase 1 does not write files. The intended APP-VM mount point is `/mnt/invoices`; configure `INVOICE_STORAGE_PATH=/mnt/invoices` when the share is mounted.

Do not store invoice binaries in PostgreSQL. The database will store file metadata and relative paths in a later phase.
