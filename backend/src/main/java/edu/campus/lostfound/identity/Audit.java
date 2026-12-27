package edu.campus.lostfound.identity;

import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public record Audit(JdbcTemplate jdbc, ObjectMapper json) {
    void append(UUID actor, String action, UUID target, String result, Map<String, ?> detail) {
        append(actor, action, "USER_ACCOUNT", target, result, detail);
    }

    public void handover(UUID actor, UUID record, UUID handover) {
        append(actor, "HANDOVER", "CUSTODY_RECORD", record, "SUCCESS", Map.of("handoverId", handover));
    }

    private void append(UUID actor, String action, String type, UUID target, String result, Map<String, ?> detail) {
        try {
            int written = jdbc.update("""
                INSERT INTO audit_log(log_id,actor_id,action,target_type,target_id,result,detail,occurred_at)
                VALUES (?,?,?,?,?,?,?::jsonb,clock_timestamp())
                """, UUID.randomUUID(), actor, action, type, target, result, json.writeValueAsString(detail));
            if (written != 1) throw new Problem(503, "AUDIT_FAILED", "审计写入失败，操作未完成");
        } catch (DataAccessException ex) {
            throw new Problem(503, "AUDIT_FAILED", "审计写入失败，操作未完成");
        }
    }
}
