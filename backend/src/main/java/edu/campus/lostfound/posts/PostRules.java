package edu.campus.lostfound.posts;

import edu.campus.lostfound.identity.Api;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

final class PostRules {
    private static final Pattern SENSITIVE = Pattern.compile(
            "\\p{Nd}{6}|[\\w.+-]+@[\\w.-]+|(?:口令|密码|学号|微信|联系方式|QQ|密码锁|passcode|password)[:：=]?\\S+",
            Pattern.CASE_INSENSITIVE);

    static void publicText(String field, String text, String label, int max) {
        if (text == null || text.isBlank()) throw invalid(field, label + "必填");
        if (text.length() > max || text.indexOf(0) >= 0) throw invalid(field, label + "长度或格式不符");
        rejectSensitive(field, text, label);
    }

    static void rejectSensitive(String field, String text, String label) {
        String compact = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .replaceAll("[\\s\\p{Z}\\p{Cf}\\p{Pd}()·.]+", "");
        if (SENSITIVE.matcher(compact).find()) {
            throw new PostError(422, "SENSITIVE_CONTENT", field, "请删除或遮蔽" + label + "中的长数字、联系方式或口令");
        }
    }

    static void check(String category, String timeField, OffsetDateTime time) {
        if (category == null || !PublicItems.CATEGORIES.contains(category)) throw invalid("category", "请选择物品类别");
        if (time == null || time.isAfter(OffsetDateTime.now())) throw invalid(timeField, "请填写不晚于当前的时间");
    }

    static PostError invalid(String field, String message) {
        return new PostError(422, "VALIDATION_FAILED", field, message);
    }
}

class PostError extends RuntimeException {
    final int status;
    final Api body;

    PostError(int status, String code, String field, String message) {
        this.status = status;
        this.body = new Api(code, message, null, UUID.randomUUID(),
                field == null ? List.of() : List.of(new Api.Field(field, code, message)));
    }
}

@RestControllerAdvice
class PostErrors {
    @ExceptionHandler
    ResponseEntity<Api> handle(PostError error) {
        return ResponseEntity.status(error.status).body(error.body);
    }
}
