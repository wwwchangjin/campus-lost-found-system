-- Local integration seam only. File metadata and images come from V2.
CREATE TABLE IF NOT EXISTS ownership_evidence (
  evidence_id uuid PRIMARY KEY,
  claim_application_id uuid,
  custody_record_id uuid,
  file_id uuid UNIQUE REFERENCES file_object,
  type text NOT NULL,
  description text,
  submitted_at timestamptz NOT NULL,
  CHECK (num_nonnulls(claim_application_id, custody_record_id) = 1)
);
