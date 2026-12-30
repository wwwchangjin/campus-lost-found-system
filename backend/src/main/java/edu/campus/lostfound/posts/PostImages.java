package edu.campus.lostfound.posts;

import edu.campus.lostfound.identity.Api;
import edu.campus.lostfound.identity.Principal;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/files")
class PostImages {
    private final JdbcClient db;
    private final Path directory;

    PostImages(JdbcClient db, @Value("${posts.image-dir:${java.io.tmpdir}/lostfound-public}") String directory) {
        this.db = db;
        this.directory = Path.of(directory);
    }

    private static PostError invalid() {
        return PostRules.invalid("file", "请上传有效的 JPEG 或 PNG 图片，限 10 MB、1600 万像素以内");
    }

    record Photo(String mime, byte[] bytes) {}

    // Decode pixels and re-encode without original filenames, GPS/EXIF or trailing content.
    private Photo clean(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 10485760) throw invalid();
        try (var stream = new MemoryCacheImageInputStream(file.getInputStream());
             var out = new ByteArrayOutputStream()) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw invalid();
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!Set.of("png", "jpeg").contains(format) || !("image/" + format).equals(file.getContentType())) {
                    throw invalid();
                }
                reader.setInput(stream, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 16_000_000) throw invalid();
                if (!ImageIO.write(reader.read(0), format, out) || out.size() > 10485760) throw invalid();
                return new Photo("image/" + format, out.toByteArray());
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw invalid();
        }
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, params = "purpose=PUBLIC_IMAGE")
    ResponseEntity<Api> upload(@AuthenticationPrincipal Principal user,
                               org.springframework.web.multipart.MultipartHttpServletRequest request)
            throws NoSuchAlgorithmException {
        var files = request.getFiles("file");
        if (files.size() != 1 || request.getMultiFileMap().size() != 1
                || request.getParameterValues("purpose").length != 1) throw invalid();
        var photo = clean(files.getFirst());
        var id = UUID.randomUUID();
        var path = directory.resolve(id.toString());
        var hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(photo.bytes()));
        try {
            Files.createDirectories(directory);
            Files.write(path, photo.bytes(), StandardOpenOption.CREATE_NEW);
            try {
                db.sql("""
                        INSERT INTO file_object(file_id,owner_id,purpose,storage_key,mime_type,size_bytes,sha256_hex)
                        VALUES (?,?,'PUBLIC_IMAGE',?,?,?,?)
                        """).params(id, user.userId(), "public/" + id, photo.mime(), photo.bytes().length, hash).update();
            } catch (RuntimeException ex) {
                Files.deleteIfExists(path);
                throw ex;
            }
        } catch (IOException ex) {
            throw new PostError(503, "DEPENDENCY_UNAVAILABLE", "file", "图片暂时无法保存");
        }
        return ResponseEntity.status(201).body(Api.ok(Map.of("fileId", id, "purpose", "PUBLIC_IMAGE", "fileStatus", "ACTIVE")));
    }

    @GetMapping("/{id}/content")
    ResponseEntity<?> content(@PathVariable UUID id, @AuthenticationPrincipal Principal user) {
        var mime = db.sql("""
                SELECT f.mime_type FROM file_object f
                LEFT JOIN post_image i USING(file_id)
                LEFT JOIN public_item p ON p.post_id=i.target_id AND i.target_type=upper(p.kind)||'_POST'
                WHERE f.file_id=:id AND f.status='ACTIVE' AND f.purpose='PUBLIC_IMAGE'
                  AND f.mime_type IN ('image/jpeg','image/png') AND i.target_type IS DISTINCT FROM 'ITEM_TIP'
                  AND (f.owner_id=:viewer OR p.post_id IS NOT NULL)
                """).param("id", id).param("viewer", user == null ? null : user.userId()).query(String.class).optional();
        if (mime.isPresent()) {
            try {
                return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .contentType(MediaType.parseMediaType(mime.get())).body(Files.readAllBytes(directory.resolve(id.toString())));
            } catch (IOException ignored) {
                // Missing bytes must not reveal storage details.
            }
        }
        throw new PostError(404, "NOT_FOUND", null, "图片不可用");
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> withdraw(@PathVariable UUID id, @AuthenticationPrincipal Principal user) {
        var owner = db.sql("""
                SELECT owner_id FROM file_object WHERE file_id=? AND purpose='PUBLIC_IMAGE' AND status='ACTIVE' FOR UPDATE
                """).param(id).query(UUID.class).optional();
        if (owner.filter(user::owns).isEmpty()) throw new PostError(404, "NOT_FOUND", null, "图片不存在");
        if (db.sql("SELECT EXISTS(SELECT FROM post_image WHERE file_id=?)").param(id).query(Boolean.class).single()) {
            throw new PostError(409, "FILE_IN_USE", null, "图片已关联信息");
        }
        db.sql("UPDATE file_object SET status='DELETED',deleted_at=now() WHERE file_id=?").param(id).update();
        return ResponseEntity.noContent().build();
    }
}
