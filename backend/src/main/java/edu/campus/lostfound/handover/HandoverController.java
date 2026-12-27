package edu.campus.lostfound.handover;

import edu.campus.lostfound.identity.Api;
import edu.campus.lostfound.identity.Principal;
import edu.campus.lostfound.identity.Problem;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("local | test")
@RequestMapping("/api/v1/custody-records")
class HandoverController {
    private final JdbcTemplate jdbc;
    private final HandoverService service;

    HandoverController(JdbcTemplate jdbc, HandoverService service) {
        this.service = service;
        this.jdbc = jdbc;
    }

    private static final Set<String> FIELDS = Set.of("claimId", "verificationMethod", "recipientChecked", "secondConfirm", "note");

    @PostMapping("/{id}/handover")
    ResponseEntity<Api> confirm(@AuthenticationPrincipal Principal staff, @PathVariable UUID id,
                                @RequestHeader(value="Idempotency-Key", required=false) String key,
                                @RequestBody Map<String, Object> request) {
        if (key == null || !key.matches("(?i)[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}"))
            throw new Problem(400, "BAD_REQUEST", "请提供 UUID 格式的幂等键");
        if (!FIELDS.containsAll(request.keySet()) || request.entrySet().stream().anyMatch(field -> switch (field.getKey()) {
            case "claimId" -> field.getValue() != null && !(field.getValue() instanceof String);
            case "recipientChecked", "secondConfirm" -> !(field.getValue() instanceof Boolean);
            default -> !(field.getValue() instanceof String);
        })) throw new Problem(400, "BAD_REQUEST", "请按交付请求格式提交");
        return service.confirm(staff.userId(), id, UUID.fromString(key), request);
    }

    record Summary(UUID custodyRecordId, String registrationNo, String itemName, String status,
                   boolean canHandover, String verificationMethod, OffsetDateTime handedOverAt, UUID handedOverBy) {}

    @GetMapping("/handover-summaries")
    ResponseEntity<Api> list(@AuthenticationPrincipal Principal staff) {
        var rows = jdbc.query("""
            SELECT c.record_id, registration_no, item_name, c.status,
                   CASE WHEN c.status='IN_STORAGE' AND NOT disputed AND NOT blocked THEN c.verification_method END AS method,
                   h.handed_over_at, h.handled_by
            FROM handover_candidate c JOIN handover_staff_scope s USING (storage_location_id)
            LEFT JOIN handover_record h ON h.custody_record_id=c.record_id
            WHERE s.account_id=? ORDER BY registration_no
            """, (rs, n) -> new Summary(rs.getObject("record_id", UUID.class), rs.getString("registration_no"),
                    rs.getString("item_name"), rs.getString("status"), rs.getString("method") != null,
                    rs.getString("method"), rs.getObject("handed_over_at", OffsetDateTime.class),
                    rs.getObject("handled_by", UUID.class)), staff.userId());
        return ResponseEntity.ok().header("Cache-Control", "private, no-store").body(Api.ok(rows));
    }
}
