package edu.campus.lostfound.identity;

import edu.campus.lostfound.posts.PostImages;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.jdbc.core.simple.JdbcClient;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

// The standalone M1 build has no audited evidence reader. Once the unified
// controller is present it alone must own all file routes, including Range.
@ConditionalOnMissingClass("edu.campus.lostfound.identity.FileController")
@RestController
@RequestMapping("/api/v1/files")
class StandaloneFileController {
    private final PostImages images;
    private final JdbcClient jdbc;
    private final EvidenceFiles files;

    StandaloneFileController(EvidenceFiles files, PostImages images, JdbcClient jdbc) {
        this.images = images;
        this.jdbc = jdbc;
        this.files = files;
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
    ResponseEntity<?> content(@AuthenticationPrincipal Principal user, @PathVariable UUID id) {
        if (isPublicImage(id)) return images.content(id, user);
        // #98 has no audited read service yet. Never fall back to the public store.
        throw new Problem(404, "NOT_FOUND", "文件不存在");
    }
}
