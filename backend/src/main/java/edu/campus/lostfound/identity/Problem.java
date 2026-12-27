package edu.campus.lostfound.identity;

import java.util.List;
import java.util.UUID;

public class Problem extends RuntimeException {
    final int status;
    final Api body;

    public Problem(int status, String code, String message) {
        this.status = status;
        this.body = Api.error(code, message);
    }

    public Problem(int status, String code, String message, Object data) {
        this.status = status;
        this.body = new Api(code, message, data, UUID.randomUUID(), List.of());
    }

    public Problem(String field, String message) {
        this.status = 422;
        this.body = new Api("VALIDATION_FAILED", message, null, UUID.randomUUID(),
                List.of(new Api.Field(field, "INVALID", message)));
    }

    public static Problem unavailable() {
        return new Problem(503, "DEPENDENCY_UNAVAILABLE", "服务暂不可用，请稍后重试");
    }
}
