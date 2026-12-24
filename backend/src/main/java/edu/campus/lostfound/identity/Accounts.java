package edu.campus.lostfound.identity;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class Accounts {
    private final JdbcTemplate jdbc;
    private final IdentitySource source;

    Accounts(JdbcTemplate jdbc, IdentitySource source) {
        this.jdbc = jdbc;
        this.source = source;
    }

    static final String COLUMNS = """
        SELECT u.account_id, u.campus_identity_key, u.display_name, u.status,
          ARRAY(SELECT r.name FROM user_account_role ar JOIN role r USING (role_id)
                WHERE ar.account_id=u.account_id ORDER BY r.name) AS roles
        FROM user_account u
        """;

    static List<String> roles(ResultSet rs) throws SQLException {
        return Arrays.asList((String[])rs.getArray("roles").getArray());
    }

    Principal current(UUID id) {
        return jdbc.query(COLUMNS + " WHERE u.account_id=? AND u.status='ACTIVE'",
            (rs, row) -> new Principal(id, rs.getString("display_name"), roles(rs), source.mode()), id)
            .stream().findFirst().orElse(null);
    }
}
