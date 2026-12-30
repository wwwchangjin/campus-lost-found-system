package edu.campus.lostfound.posts;

import edu.campus.lostfound.identity.Api;
import edu.campus.lostfound.identity.Principal;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
class FoundPosts {
    private final Publication publication;
    private final boolean autoPublish;

    FoundPosts(Publication publication, @Value("${posts.found-auto-publish:false}") boolean autoPublish) {
        this.publication = publication;
        this.autoPublish = autoPublish;
    }

    record Create(String category, OffsetDateTime foundAt, String foundLocation,
                  String publicDescription, String privateFeatures, List<UUID> images) {}

    @PostMapping("/api/v1/found-posts")
    @Transactional
    public ResponseEntity<Api> create(@AuthenticationPrincipal Principal user, @RequestBody Create input) {
        PostRules.check(input.category(), "foundAt", input.foundAt());
        PostRules.publicText("foundLocation", input.foundLocation(), "发现地点", 120);
        PostRules.publicText("publicDescription", input.publicDescription(), "公开描述", 1000);
        String features = input.privateFeatures() == null ? "" : input.privateFeatures().strip();
        if (features.length() > 1000 || features.indexOf(0) >= 0) {
            throw PostRules.invalid("privateFeatures", "独有特征长度或格式不符");
        }
        if (!features.isEmpty() && (input.publicDescription().contains(features) || input.foundLocation().contains(features))) {
            throw new PostError(422, "SENSITIVE_CONTENT", "publicDescription", "请从公开内容中移除独有特征");
        }
        // TBC-11 is unresolved. A photo needs independent review even when text publication is enabled.
        boolean publish = autoPublish && (input.images() == null || input.images().isEmpty());
        String state = publish ? "PUBLISHED" : "PENDING_VERIFY";
        publication.reserve(user.userId());
        var id = publication.db().sql("""
                INSERT INTO found_item_post(publisher_id,category,found_at,found_location,public_description,
                                            private_features,publication_status)
                VALUES (?,?,?,?,?,NULLIF(?,''),?) RETURNING post_id
                """).params(user.userId(), input.category(), input.foundAt(), input.foundLocation().strip(),
                        input.publicDescription().strip(), features, state).query(UUID.class).single();
        publication.attach(user.userId(), id, "FOUND_POST", input.images());
        return ResponseEntity.status(201).body(Api.ok(publish ? publication.published(id)
                : new Publication.Created(id, state, null)));
    }
}
