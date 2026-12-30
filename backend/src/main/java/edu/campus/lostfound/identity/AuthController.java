package edu.campus.lostfound.identity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
record AuthController(Accounts accounts, IdentitySource source, HttpSessionCsrfTokenRepository csrf) {
    record Login(String identity, String credential) {}

    @GetMapping("/me")
    Api me(@AuthenticationPrincipal Principal user, CsrfToken token, HttpServletResponse response) {
        response.setHeader(token.getHeaderName(), token.getToken());
        if (user == null) throw Security.unauthorized();
        return Api.ok(user);
    }

    @PostMapping("/login")
    Api login(@RequestBody Login body, HttpServletRequest request, HttpServletResponse response) {
        if (body.identity() == null || body.identity().isBlank() || body.identity().length() > 128)
            throw new Problem("identity", "请填写有效账号");
        if (body.credential() == null || body.credential().isEmpty()
                || body.credential().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new Problem("credential", "请填写有效口令");
        var id = source.verify(body.identity().strip(), body.credential());
        var user = accounts.current(id);
        if (user == null) throw Security.unauthorized();
        request.changeSessionId();
        request.getSession().setAttribute(Security.SUBJECT, id);
        csrf.saveToken(null, request, response);
        return Api.ok(user);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletRequest request) {
        request.getSession().invalidate();
    }
}
