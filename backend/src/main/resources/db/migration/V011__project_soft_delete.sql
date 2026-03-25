-- Soft delete support for projects
ALTER TABLE project ADD COLUMN deleted_at TIMESTAMP;
