package vn.edu.oosd.beverageshop.account;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Controller REST cung cấp thông tin CSRF token cho các trang giao diện gọi API trong cùng phiên. */
@RestController
public class CsrfController {
    @GetMapping("/api/csrf")
    public Token token(CsrfToken csrf) { return new Token(csrf.getHeaderName(), csrf.getToken()); }

    public record Token(String headerName, String token) {}
}
