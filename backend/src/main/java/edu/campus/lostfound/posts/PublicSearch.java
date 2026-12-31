package edu.campus.lostfound.posts;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class PublicSearch {
    private final JdbcClient jdbc;

    PublicSearch(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Query(String type, String category, OffsetDateTime from, OffsetDateTime to,
                 String location, String keyword, boolean eventOrder, int page, int pageSize) {}
    record Page(List<Item> items, int page, int pageSize, long total) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Item(UUID id, String type, String category, OffsetDateTime time, String location,
                String summary, String status, OffsetDateTime updatedAt,
                Map<String, String> custody, Integer version, List<UUID> images) {}

    private static Item item(ResultSet rs, boolean detail) throws SQLException {
        return new Item(rs.getObject("post_id", UUID.class), rs.getString("kind"), rs.getString("category"),
                rs.getObject("event_time", OffsetDateTime.class), rs.getString("location"),
                rs.getString("summary"), rs.getString("status"), rs.getObject("updated_at", OffsetDateTime.class),
                detail ? Map.of("state", "NOT_RECEIVED") : null,
                detail ? rs.getObject("version", Integer.class) : null,
                detail ? Arrays.asList((UUID[]) rs.getArray("images").getArray()) : null);
    }

    // Count and page must observe the same set of visible posts, including on an empty page.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page list(Query q) {
        var args = new HashMap<String, Object>();
        var where = new StringBuilder(" FROM public_item WHERE (kind <> 'lost' OR status='SEARCHING')");
        if (q.type() != null) {
            where.append(" AND kind = :type");
            args.put("type", q.type());
        }
        if (q.category() != null) {
            where.append(" AND category = :category");
            args.put("category", q.category());
        }
        if (q.from() != null) {
            where.append(" AND event_time >= :start");
            args.put("start", q.from());
        }
        if (q.to() != null) {
            where.append(" AND event_time <= :end");
            args.put("end", q.to());
        }
        if (q.location() != null) {
            where.append(" AND strpos(lower(location), lower(:place)) > 0");
            args.put("place", q.location().strip());
        }
        if (q.keyword() != null) {
            where.append(" AND strpos(lower(summary), lower(:word)) > 0");
            args.put("word", q.keyword().strip());
        }
        long total = jdbc.sql("SELECT count(*)" + where).params(args).query(Long.class).single();
        long offset = (long) (q.page() - 1) * q.pageSize();
        if (offset >= total) return new Page(List.of(), q.page(), q.pageSize(), total);
        String order = q.eventOrder() ? "event_time" : "updated_at";
        var rows = jdbc.sql("SELECT *" + where + " ORDER BY " + order
                        + " DESC, post_id, kind LIMIT :limit OFFSET :offset")
                .params(args).param("limit", q.pageSize()).param("offset", offset)
                .query((rs, i) -> item(rs, false)).list();
        return new Page(rows, q.page(), q.pageSize(), total);
    }

    Optional<Item> detail(UUID id, UUID viewer) {
        return jdbc.sql("""
                SELECT p.*, l.version, ARRAY(
                    SELECT i.file_id FROM post_image i JOIN file_object f USING(file_id)
                    WHERE i.target_id=p.post_id AND i.target_type=upper(p.kind)||'_POST'
                      AND f.purpose='PUBLIC_IMAGE' AND f.status='ACTIVE' ORDER BY i.sort_order, i.image_id
                ) AS images
                  FROM public_item p
                  LEFT JOIN lost_item_post l ON p.kind = 'lost' AND l.post_id = p.post_id
                                            AND l.publisher_id = :viewer
                 WHERE p.post_id = :id
                """).param("id", id).param("viewer", viewer)
                .query((rs, i) -> item(rs, true)).optional();
    }
}
