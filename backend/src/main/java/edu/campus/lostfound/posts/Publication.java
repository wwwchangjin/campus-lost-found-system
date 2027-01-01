package edu.campus.lostfound.posts;

import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
record Publication(JdbcClient db, PublicSearch search) {
    // Serialize count + insert for the same author. Run inside the writer's transaction.
    void reserve(UUID author) {
        db.sql("SELECT account_id FROM user_account WHERE account_id=? FOR UPDATE")
                .param(author).query(UUID.class).single();
        long count = db.sql("""
                SELECT (SELECT count(*) FROM lost_item_post
                         WHERE publisher_id=:author AND created_at > now()-interval '24 hours')
                     + (SELECT count(*) FROM found_item_post
                         WHERE publisher_id=:author AND created_at > now()-interval '24 hours')
                """).param("author", author).query(Long.class).single();
        if (count >= 10) throw new PostError(429, "RATE_LIMITED", null, "24 小时内发布已达上限，请稍后重试");
    }

    void attach(UUID author, UUID post, String type, List<UUID> ids) {
        if (ids == null || ids.isEmpty()) return;
        if (ids.stream().anyMatch(Objects::isNull) || new HashSet<>(ids).size() != ids.size()) {
            throw PostRules.invalid("images", "图片引用为空或重复");
        }
        // Lock in stable order even when two requests use opposite display orders.
        var locked = db.sql("""
                SELECT file_id FROM file_object WHERE file_id IN (:ids) AND owner_id=:author
                  AND purpose='PUBLIC_IMAGE' AND status='ACTIVE' ORDER BY file_id FOR UPDATE
                """).param("ids", ids).param("author", author).query(UUID.class).list();
        if (locked.size() != ids.size()) throw PostRules.invalid("images", "请使用本人上传的有效公开图片");
        if (db.sql("SELECT EXISTS(SELECT FROM post_image WHERE file_id IN (:ids))")
                .param("ids", ids).query(Boolean.class).single()) {
            throw new PostError(409, "FILE_IN_USE", "images", "图片已关联其他信息");
        }
        for (int i = 0; i < ids.size(); i++) {
            db.sql("INSERT INTO post_image(file_id,target_type,target_id,sort_order) VALUES (?,?,?,?)")
                    .params(ids.get(i), type, post, i).update();
        }
    }

    record Created(UUID id, String status, PublicSearch.Item publicPreview) {}

    Created published(UUID id) {
        var preview = search.detail(id, null).orElseThrow();
        return new Created(id, preview.status(), preview);
    }
}
