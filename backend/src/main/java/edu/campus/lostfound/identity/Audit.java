package edu.campus.lostfound.identity;

import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
record Audit(JdbcTemplate jdbc, ObjectMapper json) {
    void append(UUID actor, String action, UUID target, String result, Map<String, ?> detail) {
        try {
            jdbc.update("""
                INSERT INTO audit_log(log_id,actor_id,action,target_type,target_id,result,detail,occurred_at)
                VALUES (?,?,?,'USER_ACCOUNT',?,?,?::jsonb,clock_timestamp())
                """, UUID.randomUUID(), actor, action, target, result, json.writeValueAsString(detail));
        } catch (DataAccessException ex) {
            throw new Problem(503, "AUDIT_FAILED", "审计写入失败，操作未完成");
        }
    }
}
