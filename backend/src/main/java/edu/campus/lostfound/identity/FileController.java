package edu.campus.lostfound.identity;

import edu.campus.lostfound.posts.PostImages;
import org.springframework.jdbc.core.simple.JdbcClient;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpRange;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

@RestController
@RequestMapping("/api/v1/files")
class FileController {
    private final PostImages images;
    private final JdbcClient jdbc;
    private final EvidenceFiles files;
    private final EvidenceAccess access;
    private final EvidenceStore store;

    FileController(EvidenceFiles files, EvidenceAccess access, EvidenceStore store,
                   PostImages images, JdbcClient jdbc) {
        this.images = images;
        this.jdbc = jdbc;
        this.files = files;
        this.access = access;
        this.store = store;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Api> upload(@AuthenticationPrincipal Principal user, MultipartHttpServletRequest request)
            throws java.security.NoSuchAlgorithmException {
        var purposes = request.getParameterValues("purpose");
        if (purposes == null || purposes.length != 1) {
            throw new Problem("purpose", "请选择一种文件用途");
        }
        List<MultipartFile> parts = request.getFiles("file");
        if (request.getMultiFileMap().size() != 1 || parts.size() != 1) {
            throw new Problem("file", "请上传单个文件");
        }
        MultipartFile file = parts.getFirst();
        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024) throw EvidenceFiles.invalidFile();
        if ("PUBLIC_IMAGE".equals(purposes[0])) return images.upload(user, file);
        if (!"EVIDENCE".equals(purposes[0])) throw new Problem("purpose", "未知文件用途");
        try {
            var uploaded = files.upload(user.userId(), file.getContentType(), file.getBytes());
            return ResponseEntity.status(201).body(Api.ok(uploaded));
        } catch (IOException ex) {
            throw Problem.unavailable();
        }
    }

    // The request cannot change an existing file's purpose. Each handler checks
    // status, purpose and authorization again, locking the row before removal.
    private boolean isPublicImage(UUID id) {
        String purpose = jdbc.sql("SELECT purpose FROM file_object WHERE file_id=? AND status='ACTIVE'")
                .param(id).query(String.class).optional().orElse("");
        return switch (purpose) {
            case "PUBLIC_IMAGE" -> true;
            case "EVIDENCE" -> false;
            default -> throw new Problem(404, "NOT_FOUND", "文件不存在");
        };
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> withdraw(@AuthenticationPrincipal Principal user, @PathVariable UUID id) {
        if (isPublicImage(id)) return images.withdraw(id, user);
        files.withdraw(user.userId(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/content")
    ResponseEntity<?> content(@AuthenticationPrincipal Principal user, @PathVariable UUID id,
                                   @RequestParam(defaultValue = "attachment") String disposition,
                                   @RequestHeader(name = "Range", required = false) String range) {
        if (isPublicImage(id)) return images.content(id, user);
        var file = access.authorize(user, id, disposition, range != null);
        var response = ResponseEntity.status(range == null ? 200 : 206)
                .header("Cache-Control", "private, no-store").header("Accept-Ranges", "bytes")
                .header("Content-Disposition", disposition)
                .header("Content-Security-Policy", "sandbox; frame-ancestors 'self'")
                .contentType(MediaType.APPLICATION_OCTET_STREAM);
        if (range == null) return response.body(store.read(file));

        int size = file.size();
        long start, end;
        try {
            var ranges = HttpRange.parseRanges(range);
            if (ranges.size() != 1) throw new IllegalArgumentException();
            start = ranges.getFirst().getRangeStart(size);
            end = ranges.getFirst().getRangeEnd(size);
            if (start > end) throw new IllegalArgumentException();
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(416).header("Content-Range", "bytes */" + size)
                    .header("Cache-Control", "private, no-store").build();
        }
        return response.header("Content-Range", "bytes " + start + "-" + end + "/" + size)
                .body(Arrays.copyOfRange(store.read(file), (int) start, (int) end + 1));
    }
}
