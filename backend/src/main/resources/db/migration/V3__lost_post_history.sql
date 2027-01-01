CREATE TABLE lost_post_history (
    post_id uuid NOT NULL REFERENCES lost_item_post ON DELETE CASCADE,
    version integer NOT NULL CHECK (version >= 0),
    description text NOT NULL,
    search_status text NOT NULL,
    changed_by uuid NOT NULL REFERENCES user_account,
    changed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (post_id, version)
);
CREATE INDEX ix_lost_publisher ON lost_item_post(publisher_id, updated_at DESC, post_id);
