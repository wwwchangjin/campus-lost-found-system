package edu.campus.lostfound.posts;

import edu.campus.lostfound.identity.Api;
import edu.campus.lostfound.identity.Principal;
import java.text.Normalizer;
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

    private static String compact(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{Z}\\p{Cf}\\p{P}\\s]+", "");
    }

    // Match individual marks and copied phrases even when punctuation differs.
    private static boolean overlaps(String features, String visible) {
        for (String part : features.split("[、，,。；;！!？?：:/|\\r\\n]+")) {
            String token = compact(part);
            if (token.isEmpty()) continue;
            if (visible.contains(token)) return true;
            // Also catch a distinctive phrase copied out of a longer clause.
            int[] points = token.codePoints().toArray();
            for (int i = 0; i + 3 <= points.length; i++) {
                if (visible.contains(new String(points, i, 3))) return true;
            }
        }
        return false;
    }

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
        PostRules.rejectSensitive("privateFeatures", features, "独有特征");
        PostRules.rejectSensitive("publicDescription", input.foundLocation() + input.publicDescription(),
                "发现地点或公开描述");
        String location = compact(input.foundLocation());
        String description = compact(input.publicDescription());
        // Check both fields together too: a mark can straddle their boundary.
        if (overlaps(features, location + description)) {
            String field = overlaps(features, location) ? "foundLocation" : "publicDescription";
            throw new PostError(422, "SENSITIVE_CONTENT", field,
                    "发现地点或公开描述可能包含独有特征，请移除后再提交");
        }
        // An uploader's confirmation cannot establish that the photo is safe to publish.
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
