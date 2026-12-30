package edu.campus.lostfound.identity;

import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

interface IdentitySource {
    String mode();
    UUID verify(String identity, String credential);
}

@Component
@Profile("!local")
record CampusIdentity(Audit audit) implements IdentitySource {
    public String mode() { return "CAMPUS"; }

    public UUID verify(String identity, String credential) {
        // IF-01 has no authorized endpoint yet. Never fall through to development credentials.
        audit.append(null, "SYSTEM_AUTH_UNAVAILABLE", null, "FAILURE", Map.of());
        throw new Problem(503, "DEPENDENCY_UNAVAILABLE", "校园认证暂不可用，请稍后重试");
    }
}

@Component
@Profile("local")
class DevelopmentIdentity implements IdentitySource {
    private final JdbcTemplate jdbc;
    private final Audit audit;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    private final String digest;

    DevelopmentIdentity(JdbcTemplate jdbc, Audit audit, @Value("${DEV_PASSWORD}") String password) {
        this.jdbc = jdbc;
        this.audit = audit;
        if (password.length() < 12) throw new IllegalArgumentException("DEV_PASSWORD too short");
        digest = passwords.encode(password);
    }

    public String mode() { return "PASSWORD"; }

    private record Attempt(UUID id, int failures, boolean locked) {}

    // Expected authentication failures are returned after the counter and lock audit commit.
    @Transactional(noRollbackFor = RejectedLogin.class)
    public UUID verify(String identity, String credential) {
        var attempts = jdbc.query("""
            SELECT a.account_id,
              CASE WHEN a.locked_until <= now() THEN 0 ELSE a.failures END AS failures,
              a.locked_until > now() AS locked
            FROM login_attempt a JOIN user_account u USING (account_id)
            WHERE u.campus_identity_key=? AND u.status='ACTIVE'
              AND u.campus_identity_key IN ('dev-admin','dev-staff','dev-student')
            FOR UPDATE OF a
            """, (rs,n) -> new Attempt(rs.getObject(1, UUID.class),rs.getInt(2),rs.getBoolean(3)),identity);
        if (attempts.isEmpty()) {
            passwords.matches(credential, digest);
            throw new RejectedLogin(false);
        }
        Attempt attempt = attempts.getFirst();
        if (attempt.locked()) throw new RejectedLogin(true);
        if (!passwords.matches(credential, digest)) {
            int failures = attempt.failures() + 1;
            jdbc.update("""
                UPDATE login_attempt SET failures=?,
                    locked_until=CASE WHEN ? >= 5 THEN now()+interval '15 minutes' END
                WHERE account_id=?
                """, failures, failures, attempt.id());
            if (failures >= 5) audit.append(null, "SYSTEM_LOGIN_LOCKED", attempt.id(), "FAILURE", Map.of());
            throw new RejectedLogin(failures >= 5);
        }
        jdbc.update("UPDATE login_attempt SET failures=0, locked_until=NULL WHERE account_id=?",attempt.id());
        return attempt.id();
    }

    static class RejectedLogin extends Problem {
        RejectedLogin(boolean locked) {
            super(locked ? 429 : 401, locked ? "RATE_LIMITED" : "AUTH_INVALID",
                  locked ? "尝试次数过多，请在 15 分钟后再试" : "账号或口令错误");
        }
    }
}
