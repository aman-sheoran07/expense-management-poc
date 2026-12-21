# DB-VM (Ubuntu)

Phase 1 requirement: PostgreSQL database `expense_management`, reachable from APP-VM over private TCP/5432 using a dedicated application role.

Samba and the `/mnt/invoices` share are part of the source architecture and will be configured in the file-storage phase. Use separate volumes for PostgreSQL data and shared files.
