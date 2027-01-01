package edu.campus.lostfound.handover;

import edu.campus.lostfound.identity.Api;
import edu.campus.lostfound.identity.Audit;
import edu.campus.lostfound.identity.Problem;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("local | test")
class HandoverService {
    private final JdbcTemplate jdbc;
    private final Audit audit;
    private final HandoverKeys keys;

    HandoverService(JdbcTemplate jdbc, Audit audit, HandoverKeys keys) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.keys = keys;
    }

    record Result(UUID handoverId, UUID custodyRecordId, String status, OffsetDateTime handedOverAt, UUID handedOverBy) {}
    private record Stock(String status, int version, UUID location) {}
    private record Verification(UUID id, UUID recipient, String method, boolean disputed, boolean blocked) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResponseEntity<Api> confirm(UUID actor, UUID id, UUID key, Map<String, Object> request) {
        // Only classify a later CLAIMED result with this non-locking admission read. Never grant
        // delivery from it. All decisions use current state after taking the key and stock locks.
        String initial = jdbc.queryForList("""
            SELECT status FROM custody_record JOIN handover_staff_scope USING (storage_location_id)
            WHERE record_id=? AND account_id=?
            """, String.class, id, actor).stream().findFirst().orElseThrow(HandoverService::outOfScope);
        var previous = keys.reserve(key, actor, id, request);
        var stock = jdbc.query("""
            SELECT status, version, storage_location_id FROM custody_record WHERE record_id=? FOR UPDATE
            """, (rs,n) -> new Stock(rs.getString(1), rs.getInt(2), rs.getObject(3, UUID.class)), id)
                .stream().findFirst().orElseThrow(HandoverService::outOfScope);
        requireStaff(actor, stock.location());
        if (previous != null) return keys.replay(previous);
        if ("CLAIMED".equals(stock.status())) throw alreadyDelivered(id, "CLAIMED".equals(initial));
        if ("DISPOSED".equals(stock.status())) throw new Problem(409, "ALREADY_DISPOSED", "物品已处置");
        if ("DISPUTED".equals(stock.status())) throw dispute();
        if (!"IN_STORAGE".equals(stock.status())) throw new Problem(409, "INVALID_STATE", "非在库物品");
        var check = jdbc.queryForObject("""
            SELECT verification_id, onsite_recipient_id, verification_method, disputed, blocked
            FROM handover_candidate WHERE record_id=?
            """, (rs,n) -> new Verification(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                    rs.getBoolean(4), rs.getBoolean(5)), id);
        if (check.disputed()) throw dispute();
        if (check.blocked()) throw new Problem(409, "BLOCKED_BY_APPLICATION", "存在未排除的认领申请");
        if (check.id() == null || !check.method().equals(request.get("verificationMethod"))
                || request.get("claimId") != null || Boolean.FALSE.equals(request.get("recipientChecked")))
            throw new Problem(422, "NOT_VERIFIED", "请重新核验领取人");
        if (!Boolean.TRUE.equals(request.get("secondConfirm"))) throw new Problem("secondConfirm", "请确认实物已交付");
        var result = deliver(actor, id, stock.version(), check, request);
        keys.complete(key, result);
        return ResponseEntity.status(201).body(Api.ok(result));
    }

    private Problem alreadyDelivered(UUID id, boolean independent) {
        var existing = jdbc.queryForObject("""
            SELECT handed_over_at, handled_by FROM handover_record WHERE custody_record_id=?
            """, (rs,n) -> Map.of("existingHandoverAt", rs.getObject(1, OffsetDateTime.class),
                    "handedOverBy", rs.getObject(2, UUID.class)), id);
        return new Problem(409, independent ? "ALREADY_CLAIMED" : "HANDOVER_CONFLICT", "物品已领取", existing);
    }

    private static Problem dispute() {
        return new Problem(409, "BLOCKED_BY_DISPUTE", "争议未解决，暂停交付");
    }

    private void requireStaff(UUID actor, UUID location) {
        var grants = jdbc.queryForList("""
            SELECT u.account_id FROM user_account u JOIN user_account_role ar USING (account_id)
            JOIN role r USING (role_id) JOIN handover_staff_scope s USING (account_id)
            WHERE u.account_id=? AND u.status='ACTIVE' AND r.name='R3' AND s.storage_location_id=?
            FOR SHARE OF u, ar, s
            """, UUID.class, actor, location);
        if (grants.isEmpty()) throw outOfScope();
    }

    private static Problem outOfScope() {
        return new Problem(403, "OUT_OF_SCOPE", "仅可交付本点物品");
    }

    private Result deliver(UUID actor, UUID id, int version, Verification check, Map<String, Object> request) {
        int changed = jdbc.update("""
            UPDATE custody_record SET status='CLAIMED', version=version+1, updated_at=clock_timestamp()
            WHERE record_id=? AND status='IN_STORAGE' AND version=?
            """, id, version);
        if (changed != 1) throw new Problem(409, "HANDOVER_CONFLICT", "交付状态已变化");
        UUID handover = UUID.randomUUID();
        OffsetDateTime at;
        try {
            at = jdbc.queryForObject("""
                INSERT INTO handover_record(handover_id,custody_record_id,handled_by,verification_id,recipient_id,
                                            verification_method,recipient_checked,second_confirm,note)
                VALUES (?,?,?,?,?,?,?,true,?) RETURNING handed_over_at
                """, OffsetDateTime.class, handover, id, actor, check.id(), check.recipient(), check.method(),
                    request.get("recipientChecked"), request.get("note"));
        } catch (DuplicateKeyException conflict) {
            throw new Problem(409, "HANDOVER_CONFLICT", "已存在交付记录");
        }
        int events = jdbc.update("""
            INSERT INTO custody_event(custody_record_id, action, handled_by, occurred_at) VALUES (?, 'HANDOVER', ?, ?)
            """, id, actor, at);
        if (events != 1) throw Problem.unavailable();
        audit.append(actor, "HANDOVER", "CUSTODY_RECORD", id, "SUCCESS", Map.of("handoverId", handover));
        return new Result(handover, id, "CLAIMED", at, actor);
    }
}
