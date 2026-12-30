package edu.campus.lostfound.identity;

import java.io.IOException;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

@RestController
@RequestMapping("/api/v1/files")
class EvidenceController {
    private final EvidenceFiles files;

    EvidenceController(EvidenceFiles files) {
        this.files = files;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Api> upload(@AuthenticationPrincipal Principal user, MultipartHttpServletRequest request) {
        var purposes = request.getParameterValues("purpose");
        if (purposes == null || purposes.length != 1 || !"EVIDENCE".equals(purposes[0])) {
            throw new Problem("purpose", "仅接受证明材料");
        }
        List<MultipartFile> parts = request.getFiles("file");
        if (request.getMultiFileMap().size() != 1 || parts.size() != 1) {
            throw new Problem("file", "请上传单个文件");
        }
        MultipartFile file = parts.getFirst();
        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024) throw EvidenceFiles.invalidFile();
        try {
            var uploaded = files.upload(user.userId(), file.getContentType(), file.getBytes());
            return ResponseEntity.status(201).body(Api.ok(uploaded));
        } catch (IOException ex) {
            throw Problem.unavailable();
        }
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> withdraw(@AuthenticationPrincipal Principal user, @PathVariable java.util.UUID id) {
        files.withdraw(user.userId(), id);
        return ResponseEntity.noContent().build();
    }

    // #94 replaces this deny-only route with the authorized and audited proxy.
    @GetMapping("/{id}/content")
    ResponseEntity<Api> content() {
        return ResponseEntity.status(404).body(Api.error("NOT_FOUND", "材料不存在"));
    }
}
