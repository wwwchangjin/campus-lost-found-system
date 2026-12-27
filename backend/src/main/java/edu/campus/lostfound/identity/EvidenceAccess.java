package edu.campus.lostfound.identity;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class EvidenceAccess {
    private final JdbcTemplate jdbc;
    private final Audit audit;
    private final boolean claimsEnabled;

    EvidenceAccess(JdbcTemplate jdbc, Audit audit, @Value("${features.claims.enabled:false}") boolean claimsEnabled) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.claimsEnabled = claimsEnabled;
    }

    // Both routes require the current role, its record-specific grant AND the record's current location.
    private static final String AUTHORIZED = """
            EXISTS (SELECT 1 FROM evidence_scope s
                    JOIN evidence_grant g ON g.account_id=s.account_id
                    JOIN user_account_role ar ON ar.account_id=g.account_id
                    JOIN role r ON r.role_id=ar.role_id AND r.name=g.role_name AND r.name IN ('R3','R4')
                    WHERE s.account_id=? AND s.storage_location_id=c.storage_location_id
                      AND g.custody_record_id=c.record_id)
            """;

    record ApprovedFile(String key, int size, String sha256) {}

    ApprovedFile authorize(Principal user, UUID id, String disposition, boolean range) {
        if (user == null) throw missing();
        var file = jdbc.query("""
                SELECT f.storage_key,f.size_bytes,f.sha256_hex
                FROM file_object f JOIN ownership_evidence e USING(file_id)
                LEFT JOIN evidence_claim a ON a.claim_id=e.claim_application_id AND a.active AND ?
                JOIN evidence_custody c ON c.record_id=coalesce(e.custody_record_id,a.custody_record_id) AND c.active
                WHERE f.file_id=? AND f.purpose='EVIDENCE' AND f.status='ACTIVE' AND
                """ + AUTHORIZED, (rs,n) -> new ApprovedFile(rs.getString(1), rs.getInt(2), rs.getString(3)),
                claimsEnabled, id, user.userId()).stream().findFirst().orElseThrow(EvidenceAccess::missing);
        if (!"inline".equals(disposition) && !"attachment".equals(disposition)) {
            throw new Problem(400, "BAD_REQUEST", "展示方式无效");
        }
        // Independent, synchronous audit commit before any private bucket I/O.
        audit.append(user.userId(), "EVIDENCE_READ", "FILE_OBJECT", id, "SUCCESS",
                Map.of("disposition", disposition, "range", range));
        return file;
    }

    private static Problem missing() {
        return new Problem(404, "NOT_FOUND", "材料不存在");
    }

    record Item(UUID evidenceId, String type, String description, OffsetDateTime submittedAt, UUID fileId) {}
    record Manifest(UUID claimId, List<Item> items) {}

    // Authorization and the metadata projection must see the same claim-to-custody association.
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    Manifest list(Principal user, UUID id) {
        if (!claimsEnabled) throw new Problem(422, "RULE_DISABLED", "在线认领未启用");
        boolean allowed = jdbc.queryForList("SELECT " + AUTHORIZED + """
                FROM evidence_claim a JOIN evidence_custody c ON c.record_id=a.custody_record_id
                WHERE a.claim_id=? AND a.active AND c.active
                """, Boolean.class, user.userId(), id).stream().findFirst()
                .orElseThrow(() -> new Problem(404, "NOT_FOUND", "申请不存在"));
        if (!allowed) throw new Problem(403, "OUT_OF_SCOPE", "不在授权范围内");
        audit.append(user.userId(), "EVIDENCE_LIST", "CLAIM_APPLICATION", id, "SUCCESS", Map.of());
        var items = jdbc.query("""
                SELECT e.evidence_id,e.type,e.description,e.submitted_at,e.file_id
                FROM ownership_evidence e LEFT JOIN file_object f USING(file_id)
                WHERE e.claim_application_id=? AND (e.file_id IS NULL OR (f.purpose='EVIDENCE' AND f.status='ACTIVE'))
                ORDER BY e.submitted_at,e.evidence_id
                """, (rs,n) -> new Item(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3),
                        rs.getObject(4, OffsetDateTime.class), rs.getObject(5, UUID.class)), id);
        return new Manifest(id, items);
    }
}
