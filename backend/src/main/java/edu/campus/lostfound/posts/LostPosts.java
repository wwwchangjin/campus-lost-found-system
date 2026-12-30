package edu.campus.lostfound.posts;

import edu.campus.lostfound.identity.Api;
import edu.campus.lostfound.identity.Principal;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/lost-posts")
class LostPosts {
    private final Publication publication;

    LostPosts(Publication publication) {
        this.publication = publication;
    }

    record Create(String category, OffsetDateTime lostAt, String lostLocation, String description,
                  String contactVisibility, List<UUID> images) {}

    @PostMapping
    @Transactional
    public ResponseEntity<Api> create(@AuthenticationPrincipal Principal user, @RequestBody Create input) {
        PostRules.check(input.category(), "lostAt", input.lostAt());
        PostRules.publicText("lostLocation", input.lostLocation(), "遗失地点", 120);
        PostRules.publicText("description", input.description(), "公开描述", 1000);
        if (input.contactVisibility() != null && !"NONE".equals(input.contactVisibility())) {
            throw PostRules.invalid("contactVisibility", "暂不支持公开联系方式");
        }
        publication.reserve(user.userId());
        var id = publication.db().sql("""
                INSERT INTO lost_item_post(publisher_id,category,lost_at,lost_location,description,contact_visibility)
                VALUES (?,?,?,?,?,'NONE') RETURNING post_id
                """).params(user.userId(), input.category(), input.lostAt(), input.lostLocation().strip(),
                            input.description().strip()).query(UUID.class).single();
        publication.attach(user.userId(), id, "LOST_POST", input.images());
        return ResponseEntity.status(201).body(Api.ok(publication.published(id)));
    }
}
