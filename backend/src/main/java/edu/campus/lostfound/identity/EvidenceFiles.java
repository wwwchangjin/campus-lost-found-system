package edu.campus.lostfound.identity;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Types;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EvidenceFiles {
    private final JdbcTemplate jdbc;
    private final EvidenceStore store;

    EvidenceFiles(JdbcTemplate jdbc, EvidenceStore store) {
        this.jdbc = jdbc;
        this.store = store;
    }

    record Uploaded(UUID fileId, String purpose, String fileStatus) {}

    static Problem invalidFile() {
        return new Problem("file", "请上传不超过 10 MB 的 PDF、JPEG 或 PNG 文件");
    }

    private static boolean matches(String mime, byte[] bytes) {
        // Check the declared MIME against binary signatures, never the client filename.
        return switch (mime) {
            case "application/pdf" -> startsWith(bytes, '%', 'P', 'D', 'F', '-');
            case "image/jpeg" -> startsWith(bytes, 0xff, 0xd8, 0xff);
            case "image/png" -> startsWith(bytes, 0x89, 'P', 'N', 'G', 13, 10, 26, 10);
            case null, default -> false;
        };
    }

    private static boolean startsWith(byte[] bytes, int... magic) {
        if (bytes.length <= magic.length) return false;
        for (int i = 0; i < magic.length; i++) {
            if (Byte.toUnsignedInt(bytes[i]) != magic[i]) return false;
        }
        return true;
    }

    @Transactional
    Uploaded upload(UUID ownerId, String mime, byte[] bytes) {
        if (!matches(mime, bytes)) throw invalidFile();
        var id = UUID.randomUUID();
        String key = "evidence/" + UUID.randomUUID();
        jdbc.update("""
                INSERT INTO file_object(file_id,owner_id,purpose,storage_key,mime_type,size_bytes,sha256_hex,status,created_at)
                VALUES (?,?,'EVIDENCE',?,?,?,?,'ACTIVE',now())
                """, id, ownerId, key, mime, bytes.length, sha256(bytes));
        store.put(key, mime, bytes);
        return new Uploaded(id, "EVIDENCE", "ACTIVE");
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** The caller authorizes the target and supplies the trusted submitting account, not a form owner. */
    @Transactional
    public UUID attach(UUID ownerId, UUID fileId, UUID claimApplicationId, UUID custodyRecordId,
                       String type, String description) {
        if ((claimApplicationId == null) == (custodyRecordId == null) || type == null || type.isBlank()) {
            throw new Problem("evidence", "请指定证据类型以及唯一的申请或登记");
        }
        lockUnused(ownerId, fileId);
        var evidenceId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO ownership_evidence(evidence_id,claim_application_id,custody_record_id,
                                               file_id,type,description,submitted_at)
                VALUES (?,?,?,?,?,?,now())
                """, evidenceId, claimApplicationId, custodyRecordId, fileId,
                new SqlParameterValue(Types.OTHER, type), description);
        return evidenceId;
    }

    @Transactional
    public void withdraw(UUID ownerId, UUID fileId) {
        lockUnused(ownerId, fileId);
        jdbc.update("UPDATE file_object SET status='DELETED',deleted_at=now() WHERE file_id=?", fileId);
    }

    private void lockUnused(UUID ownerId, UUID fileId) {
        var ids = jdbc.queryForList("""
                SELECT file_id FROM file_object WHERE file_id=? AND owner_id=?
                  AND purpose='EVIDENCE' AND status='ACTIVE' FOR UPDATE
                """, UUID.class, fileId, ownerId);
        if (ids.isEmpty()) throw new Problem(404, "NOT_FOUND", "文件不存在");
        // Separate statement: under PostgreSQL READ COMMITTED, see references committed while waiting.
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM ownership_evidence WHERE file_id=?)
                    OR EXISTS(SELECT 1 FROM post_image WHERE file_id=?)
                """, Boolean.class, fileId, fileId))) {
            throw new Problem(409, "FILE_IN_USE", "文件已被引用");
        }
    }
}
