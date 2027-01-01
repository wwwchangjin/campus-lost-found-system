-- Production: no credentials, test users or local authentication counters.
CREATE TABLE user_account (
  account_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  campus_identity_key text NOT NULL UNIQUE CHECK (btrim(campus_identity_key) <> ''),
  display_name text,
  status text NOT NULL DEFAULT 'ACTIVE',
  notification_channels jsonb CHECK (jsonb_typeof(notification_channels) = 'object'),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE role (
  role_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name text NOT NULL UNIQUE CHECK (name IN ('R2','R3','R4'))
);
INSERT INTO role(name) VALUES ('R2'), ('R3'), ('R4');

CREATE TABLE user_account_role (
  account_id uuid REFERENCES user_account,
  role_id uuid REFERENCES role,
  granted_at timestamptz NOT NULL DEFAULT now(),
  granted_by uuid REFERENCES user_account,
  PRIMARY KEY (account_id, role_id)
);
CREATE INDEX ix_grants_role ON user_account_role(role_id);

CREATE TABLE role_permission (
  role_id uuid REFERENCES role,
  permission_code text NOT NULL,
  PRIMARY KEY (role_id, permission_code)
);

CREATE TABLE audit_log (
  log_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  actor_id uuid REFERENCES user_account,
  action text NOT NULL,
  target_type text NOT NULL,
  target_id uuid,
  result text NOT NULL,
  detail jsonb,
  occurred_at timestamptz NOT NULL DEFAULT now(),
  CHECK (actor_id IS NOT NULL OR left(action, 7) = 'SYSTEM_')
);
CREATE INDEX ix_audit_time ON audit_log(occurred_at DESC, log_id);
CREATE INDEX ix_audit_target ON audit_log(target_type, target_id, occurred_at DESC);

CREATE TABLE idempotency_key (
  idem_key uuid NOT NULL,
  endpoint text NOT NULL,
  actor_id uuid NOT NULL REFERENCES user_account,
  target_key text NOT NULL,
  request_hash varchar(64) NOT NULL CHECK (request_hash ~ '^[0-9a-f]{64}$'),
  result_id uuid,
  response_status integer CHECK (response_status BETWEEN 200 AND 299),
  response_body jsonb,
  created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz,
  PRIMARY KEY (idem_key, endpoint),
  CHECK (num_nonnulls(result_id, response_status, response_body) IN (0, 3)),
  CHECK (expires_at IS NULL OR expires_at > created_at)
);
