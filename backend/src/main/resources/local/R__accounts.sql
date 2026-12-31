-- Only the local profile loads this repeatable fixture.
CREATE TABLE IF NOT EXISTS login_attempt (
  account_id uuid PRIMARY KEY REFERENCES user_account,
  failures int NOT NULL DEFAULT 0,
  locked_until timestamptz
);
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
