-- Local-only seams for #92. Target records and scope grants belong to other modules.
SET search_path TO m1_dev;
CREATE TABLE IF NOT EXISTS file_object (
  file_id uuid PRIMARY KEY,
  owner_id uuid NOT NULL REFERENCES user_account(account_id),
  purpose text NOT NULL CHECK (purpose IN ('EVIDENCE','PUBLIC_IMAGE')),
  storage_key varchar(255) NOT NULL UNIQUE,
  mime_type varchar(64) NOT NULL,
  size_bytes bigint NOT NULL CHECK (size_bytes BETWEEN 1 AND 10485760),
  sha256_hex varchar(64) NOT NULL CHECK (sha256_hex ~ '^[0-9a-f]{64}$'),
  status text NOT NULL CHECK (status IN ('ACTIVE','DELETED')),
  created_at timestamptz NOT NULL,
  deleted_at timestamptz,
  CHECK ((status='DELETED') = (deleted_at IS NOT NULL))
);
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
CREATE TABLE IF NOT EXISTS post_image (
  image_id uuid PRIMARY KEY,
  file_id uuid NOT NULL UNIQUE REFERENCES file_object,
  target_type text NOT NULL CHECK (target_type IN ('LOST_POST','FOUND_POST','ITEM_TIP')),
  target_id uuid NOT NULL,
  sort_order int NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now()
);
