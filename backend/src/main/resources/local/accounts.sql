-- Disposable synthetic data only. Never include this schema in Flyway migrations.
CREATE SCHEMA IF NOT EXISTS m1_dev;
SET search_path TO m1_dev;
CREATE TABLE IF NOT EXISTS user_account (
  account_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  campus_identity_key text NOT NULL UNIQUE,
  display_name text,
  status text NOT NULL DEFAULT 'ACTIVE'
);
CREATE TABLE IF NOT EXISTS role (
  role_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name text NOT NULL UNIQUE
);
CREATE TABLE IF NOT EXISTS user_account_role (
  account_id uuid REFERENCES user_account,
  role_id uuid REFERENCES role,
  granted_at timestamptz NOT NULL DEFAULT now(),
  granted_by uuid REFERENCES user_account,
  PRIMARY KEY (account_id,role_id)
);
CREATE TABLE IF NOT EXISTS audit_log (
  log_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  actor_id uuid REFERENCES user_account,
  action text NOT NULL,
  target_type text NOT NULL,
  target_id uuid,
  result text NOT NULL,
  detail jsonb,
  occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS login_attempt (
  account_id uuid PRIMARY KEY REFERENCES user_account,
  failures int NOT NULL DEFAULT 0,
  locked_until timestamptz
);
INSERT INTO role(name) VALUES ('R2'),('R3'),('R4') ON CONFLICT DO NOTHING;
WITH accounts AS (
  INSERT INTO user_account(campus_identity_key,display_name)
  VALUES ('dev-admin','林老师'),('dev-staff','图书馆服务点'),('dev-student','陈同学')
  ON CONFLICT DO NOTHING RETURNING account_id,campus_identity_key
)
INSERT INTO user_account_role(account_id,role_id)
SELECT a.account_id,r.role_id FROM accounts a JOIN role r
  ON r.name = CASE a.campus_identity_key WHEN 'dev-admin' THEN 'R4'
              WHEN 'dev-staff' THEN 'R3' ELSE 'R2' END;
INSERT INTO login_attempt(account_id) SELECT account_id FROM user_account ON CONFLICT DO NOTHING;
