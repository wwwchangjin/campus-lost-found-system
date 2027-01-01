package edu.campus.lostfound.handover;

import edu.campus.lostfound.identity.Api;
import edu.campus.lostfound.identity.Problem;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@Profile("local | test")
record HandoverKeys(JdbcTemplate jdbc, ObjectMapper json) {
    private static final String ENDPOINT = "POST /api/v1/custody-records/{id}/handover";

    record Previous(int status, String snapshot, boolean matches) {}

    ResponseEntity<Api> replay(Previous previous) {
        if (!previous.matches() || previous.snapshot() == null || previous.status() != 201)
            throw new Problem(409, "IDEMPOTENCY_CONFLICT", "幂等键不匹配或已过期，请核实原记录");
        // Return only the original allowlisted result, never a reconstructed view of mutable stock.
        var result = json.readValue(previous.snapshot(), HandoverService.Result.class);
        return ResponseEntity.status(previous.status()).body(Api.ok(result));
    }

    Previous reserve(UUID key, UUID actor, UUID target, Map<String, Object> request) {
        String hash = digest(request);
        int inserted = jdbc.update("""
            INSERT INTO idempotency_key(idem_key,endpoint,actor_id,target_key,request_hash)
            VALUES (?,?,?,?,?) ON CONFLICT (idem_key,endpoint) DO NOTHING
            """, key, ENDPOINT, actor, target.toString(), hash);
        if (inserted == 1) return null;
        // A separate READ COMMITTED statement sees the winner after a concurrent insert commits.
        return jdbc.queryForObject("""
            SELECT response_status, response_body, actor_id=? AND target_key=? AND request_hash=?
                   AND (expires_at IS NULL OR expires_at>statement_timestamp()) AS matches
            FROM idempotency_key WHERE idem_key=? AND endpoint=? FOR UPDATE
            """, (rs,n) -> new Previous(rs.getInt(1), rs.getString(2), rs.getBoolean(3)),
                actor, target.toString(), hash, key, ENDPOINT);
    }

    private String digest(Map<String, Object> request) {
        // #21 has only scalar fields. Preserve null vs omitted, ignore JSON object key order.
        try {
            var bytes = json.writeValueAsBytes(new TreeMap<>(request));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    void complete(UUID key, HandoverService.Result result) {
        int saved = jdbc.update("""
            UPDATE idempotency_key SET result_id=?,response_status=201,response_body=?::jsonb
            WHERE idem_key=? AND endpoint=? AND result_id IS NULL
            """, result.handoverId(), json.writeValueAsString(result), key, ENDPOINT);
        if (saved != 1) throw Problem.unavailable();
    }
}
