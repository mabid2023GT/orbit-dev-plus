-- V014: Add enrichment_status to epic table for Pre-Dev Planner progress tracking
ALTER TABLE epic ADD COLUMN enrichment_status VARCHAR(20) DEFAULT 'PENDING';
