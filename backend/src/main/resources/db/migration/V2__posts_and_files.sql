CREATE TABLE file_object (
  file_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  owner_id uuid NOT NULL REFERENCES user_account,
  purpose text NOT NULL CHECK (purpose IN ('PUBLIC_IMAGE','EVIDENCE')),
  storage_key varchar(255) NOT NULL UNIQUE,
  mime_type varchar(64) NOT NULL,
  size_bytes bigint NOT NULL CHECK (size_bytes BETWEEN 1 AND 10485760),
  sha256_hex varchar(64) NOT NULL CHECK (sha256_hex ~ '^[0-9a-f]{64}$'),
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','DELETED')),
  created_at timestamptz NOT NULL DEFAULT now(),
  deleted_at timestamptz,
  CHECK ((status = 'DELETED') = (deleted_at IS NOT NULL))
);

CREATE TABLE lost_item_post (
  post_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  publisher_id uuid NOT NULL REFERENCES user_account,
  category text NOT NULL,
  lost_at timestamptz NOT NULL,
  lost_location text NOT NULL,
  description text NOT NULL,
  contact_visibility text,
  search_status text NOT NULL DEFAULT 'SEARCHING'
    CHECK (search_status IN ('SEARCHING','FOUND','CLOSED','TAKEN_DOWN')),
  previous_status text CHECK (previous_status IN ('SEARCHING','FOUND','CLOSED')),
  version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE found_item_post (
  post_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  publisher_id uuid NOT NULL REFERENCES user_account,
  category text NOT NULL,
  found_at timestamptz NOT NULL,
  found_location text NOT NULL,
  public_description text NOT NULL,
  private_features text,
  publication_status text NOT NULL DEFAULT 'PUBLISHED'
    CHECK (publication_status IN ('PUBLISHED','PENDING_VERIFY','TAKEN_DOWN')),
  previous_status text CHECK (previous_status IN ('PUBLISHED','PENDING_VERIFY')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE item_tip (
  tip_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  lost_item_post_id uuid NOT NULL REFERENCES lost_item_post,
  submitted_by uuid NOT NULL REFERENCES user_account,
  seen_at timestamptz NOT NULL,
  seen_location text NOT NULL,
  description text NOT NULL,
  status text NOT NULL DEFAULT 'NEW' CHECK (status = 'NEW'),
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE post_image (
  image_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  file_id uuid NOT NULL UNIQUE REFERENCES file_object,
  target_type text NOT NULL CHECK (target_type IN ('LOST_POST','FOUND_POST','ITEM_TIP')),
  target_id uuid NOT NULL,
  sort_order integer NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_image_target ON post_image(target_type, target_id, sort_order);
CREATE INDEX ix_tip_post ON item_tip(lost_item_post_id, created_at DESC);
CREATE INDEX ix_lost_search ON lost_item_post(search_status, category, lost_at DESC, post_id);
CREATE INDEX ix_found_search ON found_item_post(publication_status, category, found_at DESC, post_id);
CREATE INDEX ix_lost_recent ON lost_item_post(updated_at DESC, post_id) WHERE search_status <> 'TAKEN_DOWN';
CREATE INDEX ix_found_recent ON found_item_post(updated_at DESC, post_id) WHERE publication_status = 'PUBLISHED';

-- Only this projection is used for anonymous filtering, counts and results.
CREATE VIEW public_item AS
  SELECT post_id, 'lost' AS kind, category, lost_at AS event_time,
         lost_location AS location, description AS summary, search_status AS status, updated_at
    FROM lost_item_post WHERE search_status <> 'TAKEN_DOWN'
  UNION ALL
  SELECT post_id, 'found', category, found_at, found_location,
         public_description, publication_status, updated_at
    FROM found_item_post WHERE publication_status = 'PUBLISHED';

-- Attachment and deletion serialize on the same file row. The post author
-- (tip submitter for ITEM_TIP) must also own the uploaded public image.
CREATE FUNCTION check_image_target() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  author uuid;
BEGIN
  CASE NEW.target_type
    WHEN 'LOST_POST' THEN
      SELECT publisher_id INTO author FROM lost_item_post WHERE post_id = NEW.target_id FOR KEY SHARE;
    WHEN 'FOUND_POST' THEN
      SELECT publisher_id INTO author FROM found_item_post WHERE post_id = NEW.target_id FOR KEY SHARE;
    WHEN 'ITEM_TIP' THEN
      SELECT submitted_by INTO author FROM item_tip WHERE tip_id = NEW.target_id FOR KEY SHARE;
    ELSE RAISE EXCEPTION 'Invalid image target' USING ERRCODE = '23514';
  END CASE;
  PERFORM 1 FROM file_object WHERE file_id = NEW.file_id AND owner_id = author
    AND purpose = 'PUBLIC_IMAGE' AND status = 'ACTIVE' FOR UPDATE;
  IF NOT FOUND THEN
    RAISE EXCEPTION 'Invalid image attachment' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER validate_image BEFORE INSERT OR UPDATE OF target_type, target_id, file_id
  ON post_image FOR EACH ROW EXECUTE FUNCTION check_image_target();

CREATE FUNCTION protect_linked_image() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF EXISTS (SELECT 1 FROM post_image WHERE file_id = OLD.file_id) THEN
    RAISE EXCEPTION 'FILE_IN_USE' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER guard_linked_image BEFORE UPDATE OF owner_id, status, purpose ON file_object
  FOR EACH ROW WHEN (OLD.owner_id IS DISTINCT FROM NEW.owner_id OR OLD.status IS DISTINCT FROM NEW.status
                     OR OLD.purpose IS DISTINCT FROM NEW.purpose)
  EXECUTE FUNCTION protect_linked_image();
