-- Disposable #93 fixtures only. Not a migration or a decision on #91 (X06/X08).
SET search_path TO m1_dev;
CREATE TABLE IF NOT EXISTS handover_staff_scope (
    account_id uuid REFERENCES user_account,
    storage_location_id uuid NOT NULL,
    PRIMARY KEY (account_id, storage_location_id)
);
CREATE TABLE IF NOT EXISTS custody_record (
    record_id uuid PRIMARY KEY,
    registration_no varchar(32) NOT NULL UNIQUE,
    storage_location_id uuid NOT NULL,
    item_name text NOT NULL,
    onsite_recipient_id uuid REFERENCES user_account,
    status text NOT NULL DEFAULT 'IN_STORAGE' CHECK (status IN ('IN_STORAGE','DISPUTED','DISPOSED','CLAIMED')),
    version int NOT NULL DEFAULT 0,
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (record_id, onsite_recipient_id)
);
-- Synthetic input from M2-03. The selected recipient is independent of the verification decision.
CREATE TABLE IF NOT EXISTS onsite_verification (
    verification_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    custody_record_id uuid NOT NULL REFERENCES custody_record,
    recipient_id uuid NOT NULL REFERENCES user_account,
    verification_method varchar(32) NOT NULL,
    verified_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    UNIQUE (verification_id, custody_record_id, recipient_id, verification_method)
);
CREATE TABLE IF NOT EXISTS handover_record (
    handover_id uuid PRIMARY KEY,
    custody_record_id uuid NOT NULL UNIQUE,
    recipient_id uuid NOT NULL,
    verification_id uuid NOT NULL UNIQUE,
    verification_method varchar(32) NOT NULL,
    handled_by uuid NOT NULL REFERENCES user_account,
    handed_over_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    recipient_checked boolean CHECK (recipient_checked IS NOT FALSE),
    second_confirm boolean NOT NULL CHECK (second_confirm),
    note text,
    FOREIGN KEY (custody_record_id, recipient_id) REFERENCES custody_record(record_id, onsite_recipient_id),
    FOREIGN KEY (verification_id, custody_record_id, recipient_id, verification_method)
        REFERENCES onsite_verification(verification_id, custody_record_id, recipient_id, verification_method)
);

-- Seed once: restarting must not undo a delivery, revocation or removal of scope.
WITH seeded AS (
    INSERT INTO custody_record(record_id, registration_no, item_name, storage_location_id, onsite_recipient_id)
    SELECT ('93000000-0000-4000-8000-000000000' || suffix)::uuid, 'M2-093-' || suffix, item,
           CASE WHEN suffix='003' THEN '93000000-0000-4000-9000-000000000002'::uuid
                ELSE '93000000-0000-4000-9000-000000000001'::uuid END, account_id
    FROM user_account CROSS JOIN (VALUES ('001','蓝色水杯'),('002','白色笔袋'),('003','灰色背包'),('004','黑色雨伞')) AS sample(suffix,item)
    WHERE campus_identity_key='dev-student'
    ON CONFLICT DO NOTHING RETURNING *
), granted AS (
    INSERT INTO handover_staff_scope
    SELECT account_id, storage_location_id FROM user_account CROSS JOIN seeded
    WHERE campus_identity_key='dev-staff' AND registration_no='M2-093-001'
    ON CONFLICT DO NOTHING
)
INSERT INTO onsite_verification(custody_record_id, recipient_id, verification_method, expires_at)
SELECT record_id, onsite_recipient_id, '校园卡+特征核对', now() + interval '30 days'
FROM seeded WHERE registration_no <> 'M2-093-002';

-- X08: unresolved, so every active application blocks this walk-in path (including an approval).
CREATE TABLE IF NOT EXISTS claim_application (
    application_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    custody_record_id uuid NOT NULL REFERENCES custody_record,
    applicant_id uuid NOT NULL REFERENCES user_account,
    status text NOT NULL CHECK (status IN ('PENDING','NEED_MORE','APPROVED','REJECTED','EXPIRED'))
);
CREATE TABLE IF NOT EXISTS claim_dispute (
    dispute_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    custody_record_id uuid NOT NULL REFERENCES custody_record,
    status text NOT NULL CHECK (status IN ('OPEN','RESOLVED'))
);

-- Never choose a verification by client-supplied method or by "latest wins".
CREATE OR REPLACE VIEW handover_candidate AS
SELECT c.*, v.verification_id, v.verification_method,
       EXISTS (SELECT FROM claim_dispute WHERE custody_record_id=c.record_id AND status='OPEN') AS disputed,
       EXISTS (SELECT FROM claim_application WHERE custody_record_id=c.record_id
               AND status IN ('PENDING','NEED_MORE','APPROVED')) AS blocked
FROM custody_record c
LEFT JOIN LATERAL (
    SELECT verification_id, recipient_id, verification_method, count(*) OVER () AS matches
    FROM onsite_verification
    WHERE custody_record_id=c.record_id AND revoked_at IS NULL
      AND verified_at <= statement_timestamp() AND expires_at > statement_timestamp()
) v ON v.matches=1 AND v.recipient_id=c.onsite_recipient_id;

CREATE TABLE IF NOT EXISTS custody_event (
    event_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    custody_record_id uuid NOT NULL REFERENCES custody_record,
    action text NOT NULL,
    handled_by uuid NOT NULL REFERENCES user_account,
    occurred_at timestamptz NOT NULL
);
CREATE TABLE IF NOT EXISTS idempotency_key (
    idem_key uuid NOT NULL,
    endpoint text NOT NULL,
    actor_id uuid NOT NULL REFERENCES user_account,
    target_key text NOT NULL,
    request_hash varchar(64) NOT NULL,
    result_id uuid,
    response_status int,
    response_body jsonb,
    expires_at timestamptz,
    PRIMARY KEY (idem_key, endpoint),
    CHECK (num_nonnulls(result_id, response_status, response_body) IN (0, 3))
);
