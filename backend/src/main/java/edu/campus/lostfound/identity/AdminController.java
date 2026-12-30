package edu.campus.lostfound.identity;

import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/admin")
class AdminController {
    private final JdbcTemplate jdbc;
    private final Accounts accounts;
    private final Audit audit;
    private final ObjectMapper json;

    AdminController(JdbcTemplate jdbc, Accounts accounts, Audit audit, ObjectMapper json) {
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.audit = audit;
        this.json = json;
    }

    record User(UUID userId, String displayName, String maskedIdentity, List<String> roles, String status) {}
    record Change(List<String> roles, String reason) {}
    record Entry(UUID logId, UUID actor, String action, String targetType, UUID targetId,
                 String result, OffsetDateTime occurredAt, Object detail) {}

    @GetMapping("/users")
    Api list(@RequestParam(defaultValue="") String keyword,
             @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int pageSize) {
        String where = " WHERE strpos(lower(u.display_name), lower(?))>0 OR strpos(lower(u.campus_identity_key), lower(?))>0";
        return paged(Accounts.COLUMNS, "user_account u", where, "u.campus_identity_key",
            List.of(keyword.strip(), keyword.strip()), page, pageSize, (rs,n) -> {
                String key = rs.getString("campus_identity_key");
                String masked = key.length() > 4 ? "***" + key.substring(key.length()-3) : "***";
                return new User(rs.getObject("account_id", UUID.class), rs.getString("display_name"),
                    masked, Accounts.roles(rs), rs.getString("status"));
            });
    }

    @PutMapping("/users/{id}/roles")
    @Transactional
    public Api grant(@AuthenticationPrincipal Principal caller, @PathVariable UUID id, @RequestBody Change body) {
        if (body.roles() == null || body.roles().isEmpty()
                || body.roles().stream().anyMatch(r -> r == null || !Set.of("R2","R3","R4").contains(r))) {
            throw new Problem("roles", "请选择有效的登录角色");
        }
        if (body.reason() == null || body.reason().isBlank() || body.reason().length() > 500)
            throw new Problem("reason", "请填写不超过 500 字的变更理由");
        List<String> after = body.roles().stream().distinct().sorted().toList();

        // All writers take the same role lock before reading any decision-making state.
        jdbc.queryForObject("SELECT role_id FROM role WHERE name='R4' FOR UPDATE", UUID.class);
        Principal actor = accounts.current(caller.userId());
        if (actor == null || !actor.roles().contains("R4"))
            throw new Problem(403, "FORBIDDEN", "管理员授权已变更");
        Principal target = accounts.current(id);
        if (target == null) throw new Problem(404, "NOT_FOUND", "未找到有效账号");
        if (target.roles().contains("R4") && !after.contains("R4")) {
            long count = jdbc.queryForObject("""
                SELECT count(*) FROM user_account_role ar
                JOIN role r USING(role_id) JOIN user_account u USING(account_id)
                WHERE r.name='R4' AND u.status='ACTIVE'
                """, Long.class);
            if (count <= 1) throw new Problem(409, "LAST_ADMIN", "必须至少保留一名管理员");
        }
        for (String old : target.roles()) {
            if (!after.contains(old)) jdbc.update("""
                DELETE FROM user_account_role WHERE account_id=? AND role_id=(SELECT role_id FROM role WHERE name=?)
                """, id, old);
        }
        for (String role : after) {
            if (!target.roles().contains(role)) {
                int inserted = jdbc.update("""
                    INSERT INTO user_account_role(account_id,role_id,granted_by,granted_at)
                    SELECT ?,role_id,?,now() FROM role WHERE name=?
                    """, id, actor.userId(), role);
                if (inserted != 1) throw Problem.unavailable();
            }
        }
        audit.append(actor.userId(), "ROLE_CHANGED", id, "SUCCESS",
                Map.of("before",target.roles(),"after",after,"reason",body.reason().strip()));
        return Api.ok(Map.of("userId",id,"roles",after));
    }

    @GetMapping("/audit-logs")
    Api logs(@RequestParam(required=false) String action, @RequestParam(required=false) String targetType,
             @RequestParam(required=false) UUID actor, @RequestParam(required=false) OffsetDateTime from,
             @RequestParam(required=false) OffsetDateTime to,
             @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int pageSize) {
        if (from != null && to != null && to.isBefore(from)) throw new Problem("to", "结束时间早于开始时间");
        List<Object> args = new ArrayList<>();
        String where = " WHERE true";
        if (action != null) { where += " AND action=?"; args.add(action); }
        if (targetType != null) { where += " AND target_type=?"; args.add(targetType); }
        if (actor != null) { where += " AND actor_id=?"; args.add(actor); }
        if (from != null) { where += " AND occurred_at>=?"; args.add(from); }
        if (to != null) { where += " AND occurred_at<=?"; args.add(to); }
        return paged("SELECT * FROM audit_log", "audit_log", where, "occurred_at DESC,log_id",
            args, page, pageSize, (rs,n) -> new Entry(rs.getObject("log_id", UUID.class),
                rs.getObject("actor_id", UUID.class),rs.getString("action"),rs.getString("target_type"),
                rs.getObject("target_id", UUID.class),rs.getString("result"),
                rs.getObject("occurred_at", OffsetDateTime.class),
                rs.getString("detail") == null ? null : json.readTree(rs.getString("detail"))));
    }

    private <T> Api paged(String select, String table, String where, String order, List<?> args,
                          int page, int size, RowMapper<T> mapper) {
        if (page < 1) throw new Problem("page","页码必须为正整数");
        if (size < 1 || size > 100) throw new Problem("pageSize","每页应为 1 到 100 条");
        Long total = jdbc.queryForObject("SELECT count(*) FROM " + table + where, Long.class, args.toArray());
        List<Object> params = new ArrayList<>(args);
        params.add(size);
        params.add((page-1L)*size);
        var items = jdbc.query(select + where + " ORDER BY " + order + " LIMIT ? OFFSET ?", mapper, params.toArray());
        return Api.ok(Map.of("page",page,"pageSize",size,"total",total,"items",items));
    }
}
