package edu.campus.lostfound.posts;

import edu.campus.lostfound.identity.Api;
import edu.campus.lostfound.identity.Principal;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/lost-posts")
class LostMaintenance {
    private final JdbcClient db;

    LostMaintenance(JdbcClient db) {
        this.db = db;
    }

    record Summary(UUID id, String category, String summary, String status, OffsetDateTime updatedAt) {}
    record Edit(Integer version, String description, String status, Boolean confirm) {}
    record Current(UUID publisherId, String description, String status, int version) {}
    record Result(UUID id, String status, OffsetDateTime updatedAt, int version) {}

    @GetMapping
    ResponseEntity<Api> mine(@AuthenticationPrincipal Principal user, @RequestParam(defaultValue = "1") int page) {
        if (page <= 0) throw PostRules.invalid("page", "页码应大于零");
        var rows = db.sql("""
                SELECT post_id AS id, category, description AS summary, search_status AS status, updated_at
                FROM lost_item_post WHERE publisher_id=? AND search_status<>'TAKEN_DOWN'
                ORDER BY updated_at DESC, post_id LIMIT 11 OFFSET ?
                """).params(user.userId(), (page - 1L) * 10).query(Summary.class).list();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Api.ok(Map.of(
                "items", rows.stream().limit(10).toList(), "hasNext", rows.size() > 10)));
    }

    @PatchMapping("/{id}")
    @Transactional
    public Api update(@PathVariable UUID id, @AuthenticationPrincipal Principal user, @RequestBody Edit input) {
        var current = db.sql("""
                SELECT publisher_id, description, search_status AS status, version
                  FROM lost_item_post WHERE post_id=? FOR UPDATE
                """).param(id).query(Current.class).optional()
                .orElseThrow(() -> new PostError(404, "NOT_FOUND", null, "信息不存在"));
        if (!user.owns(current.publisherId())) throw new PostError(403, "NOT_OWNER", null, "只能维护本人的寻物信息");
        if ("TAKEN_DOWN".equals(current.status())) {
            throw new PostError(409, "ALREADY_TAKEN_DOWN", null, "此信息已下架，不能修改");
        }
        if (input.version() == null || input.version() < 0) throw PostRules.invalid("version", "请先读取当前版本");
        if (input.version() != current.version()) {
            throw new PostError(409, "VERSION_CONFLICT", "version", "信息已更新，请重新读取后核对");
        }
        if (input.description() == null && input.status() == null) {
            throw PostRules.invalid("description", "请提供描述或状态");
        }
        String text = current.description();
        if (input.description() != null) {
            PostRules.publicText("description", input.description(), "公开描述", 1000);
            text = input.description().strip();
        }
        String state = input.status() == null ? current.status() : input.status();
        if (!state.equals(current.status()) && !("SEARCHING".equals(current.status())
                && Set.of("FOUND", "CLOSED").contains(state))) {
            throw new PostError(422, "INVALID_TRANSITION", "status", "当前状态不允许此操作");
        }
        db.sql("""
                INSERT INTO lost_post_history(post_id,version,description,search_status,changed_by)
                VALUES (?,?,?,?,?)
                """).params(id, current.version(), current.description(), current.status(), user.userId()).update();
        db.sql("DELETE FROM lost_post_history WHERE post_id=? AND version<=?")
                .params(id, current.version() - 5).update();
        var result = db.sql("""
                UPDATE lost_item_post SET description=?, search_status=?, version=version+1, updated_at=clock_timestamp()
                WHERE post_id=? RETURNING post_id AS id, search_status AS status, updated_at, version
                """).params(text, state, id).query(Result.class).single();
        db.sql("""
                INSERT INTO audit_log(log_id,actor_id,action,target_type,target_id,result,detail,occurred_at)
                VALUES (gen_random_uuid(),?,'LOST_POST_UPDATED','LOST_POST',?,'SUCCESS',
                        jsonb_build_object('from',?::text,'to',?::text,'version',?::int),?)
                """).params(user.userId(), id, current.status(), state, result.version(), result.updatedAt()).update();
        return Api.ok(result);
    }
}
