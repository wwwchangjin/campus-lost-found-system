package edu.campus.lostfound.identity;

import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

public record Api(String code, String message, Object data, UUID traceId, List<Field> errors) {
    public record Field(String field, String code, String message) {}

    public static Api ok(Object result) {
        return new Api("OK", "成功", result, UUID.randomUUID(), List.of());
    }

    public static Api error(String code, String message) {
        return new Api(code, message, null, UUID.randomUUID(), List.of());
    }
}

class Problem extends RuntimeException {
    final int status;
    final Api body;

    Problem(int status, String code, String message) {
        this.status = status;
        this.body = Api.error(code, message);
    }

    Problem(String field, String message) {
        this.status = 422;
        this.body = new Api("VALIDATION_FAILED", message, null, UUID.randomUUID(),
                List.of(new Api.Field(field, "INVALID", message)));
    }

    static Problem unavailable() {
        return new Problem(503, "DEPENDENCY_UNAVAILABLE", "服务暂不可用，请稍后重试");
    }
}

@RestControllerAdvice
class ApiErrors {
    @ExceptionHandler
    ResponseEntity<Api> handle(Problem problem) {
        return ResponseEntity.status(problem.status).body(problem.body);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Api> malformed() {
        return ResponseEntity.badRequest().body(Api.error("BAD_REQUEST", "请求格式错误"));
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<Api> oversized() {
        return handle(EvidenceFiles.invalidFile());
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<Api> storage() {
        return handle(Problem.unavailable());
    }
}
