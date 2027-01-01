-- #94 disposable projections only. No implicit grant, including for administrators.
SET search_path TO m1_dev;
CREATE TABLE IF NOT EXISTS evidence_custody (
  record_id uuid PRIMARY KEY,
  storage_location_id uuid NOT NULL,
  active boolean NOT NULL DEFAULT true
);
CREATE TABLE IF NOT EXISTS evidence_claim (
  claim_id uuid PRIMARY KEY,
  custody_record_id uuid NOT NULL REFERENCES evidence_custody,
  active boolean NOT NULL DEFAULT true
);
CREATE TABLE IF NOT EXISTS evidence_scope (
  account_id uuid REFERENCES user_account,
  storage_location_id uuid,
  PRIMARY KEY (account_id, storage_location_id)
);
CREATE TABLE IF NOT EXISTS evidence_grant (
  account_id uuid REFERENCES user_account,
  custody_record_id uuid REFERENCES evidence_custody,
  role_name text CHECK (role_name IN ('R3','R4')),
  PRIMARY KEY (account_id, custody_record_id, role_name)
);
