-- Keep V1/V2 checksums stable. V3 belongs to the lost-post history change (#115).
-- The tag check in V2 guarantees exactly one generated reference per attachment.
ALTER TABLE post_image
  ADD COLUMN lost_ref uuid GENERATED ALWAYS AS
    (CASE WHEN target_type='LOST_POST' THEN target_id END) STORED REFERENCES lost_item_post(post_id),
  ADD COLUMN found_ref uuid GENERATED ALWAYS AS
    (CASE WHEN target_type='FOUND_POST' THEN target_id END) STORED REFERENCES found_item_post(post_id),
  ADD COLUMN tip_ref uuid GENERATED ALWAYS AS
    (CASE WHEN target_type='ITEM_TIP' THEN target_id END) STORED REFERENCES item_tip(tip_id);

CREATE INDEX ix_image_lost_ref ON post_image(lost_ref) WHERE lost_ref IS NOT NULL;
CREATE INDEX ix_image_found_ref ON post_image(found_ref) WHERE found_ref IS NOT NULL;
CREATE INDEX ix_image_tip_ref ON post_image(tip_ref) WHERE tip_ref IS NOT NULL;

-- Reuse the same ordering for equal timestamps on every page.
CREATE INDEX ix_lost_active_recent ON lost_item_post(updated_at DESC, post_id)
  WHERE search_status='SEARCHING';
CREATE INDEX ix_lost_active_time ON lost_item_post(lost_at DESC, post_id)
  WHERE search_status='SEARCHING';
CREATE INDEX ix_found_visible_time ON found_item_post(found_at DESC, post_id)
  WHERE publication_status='PUBLISHED';
CREATE INDEX ix_file_owner_status ON file_object(owner_id, status, created_at DESC);
