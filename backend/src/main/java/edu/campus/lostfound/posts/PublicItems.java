package edu.campus.lostfound.posts;

import edu.campus.lostfound.identity.Api;
import edu.campus.lostfound.identity.Principal;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/public/items")
record PublicItems(PublicSearch search) {
    private static final Set<String> CATEGORIES = Set.of("生活用品", "证件", "电子产品", "随身", "学习", "其他");

    @GetMapping
    ResponseEntity<Api> list(@RequestParam(required = false) String type,
                             @RequestParam(required = false) String category,
                             @RequestParam(required = false) OffsetDateTime from,
                             @RequestParam(required = false) OffsetDateTime to,
                             @RequestParam(required = false) String location,
                             @RequestParam(required = false) String keyword,
                             @RequestParam(defaultValue = "updatedAt,desc") String sort,
                             @RequestParam(defaultValue = "1") int page,
                             @RequestParam(defaultValue = "20") int pageSize) {
        if (type != null && !Set.of("lost", "found").contains(type)) return invalid("type");
        if (category != null && !CATEGORIES.contains(category)) return invalid("category");
        if (from != null && to != null && from.isAfter(to)) return invalid("from");
        if (keyword != null && keyword.codePointCount(0, keyword.length()) > 50) return invalid("keyword");
        if (page < 1) return invalid("page");
        if (pageSize < 1 || pageSize > 100) return invalid("pageSize");
        if (!Set.of("updatedAt,desc", "time,desc").contains(sort)) return invalid("sort");
        var query = new PublicSearch.Query(type, category, from, to, location, keyword,
                sort.equals("time,desc"), page, pageSize);
        return ResponseEntity.ok(Api.ok(search.list(query)));
    }

    private static ResponseEntity<Api> invalid(String field) {
        return ResponseEntity.status(422).body(Api.error("VALIDATION_FAILED", "筛选条件无效：" + field));
    }

    @GetMapping("/{id}")
    ResponseEntity<Api> detail(@PathVariable UUID id, @AuthenticationPrincipal Principal viewer) {
        var item = search.detail(id, viewer == null ? null : viewer.userId());
        var response = ResponseEntity.status(item.isPresent() ? 200 : 404)
                .header("Cache-Control", "private, no-store");
        return response.body(item.map(Api::ok).orElseGet(() -> Api.error("NOT_FOUND", "信息不存在")));
    }
}
