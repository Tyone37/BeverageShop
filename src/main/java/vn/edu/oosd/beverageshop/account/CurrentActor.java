package vn.edu.oosd.beverageshop.account;

import org.salespointframework.useraccount.AuthenticationManagement;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccount;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Đầu nối Salespoint cho phần tài khoản, không nhận mã người dùng từ trình duyệt. */
@Component
@Transactional(readOnly = true)
public class CurrentActor {
    private final AuthenticationManagement authentication;

    public CurrentActor(AuthenticationManagement authentication) { this.authentication = authentication; }

    public UserAccount seller() {
        UserAccount user = authentication.getCurrentUser()
                .filter(UserAccount::isEnabled)
                .orElseThrow(() -> new AccessDeniedException("Cần đăng nhập bằng tài khoản đang hoạt động"));
        if (!user.hasRole(Role.of("MANAGER")) && !user.hasRole(Role.of("STAFF"))) {
            throw new AccessDeniedException("Tài khoản không có quyền bán hàng");
        }
        return user;
    }

    public UserAccount manager() {
        UserAccount user = seller();
        if (!user.hasRole(Role.of("MANAGER"))) throw new AccessDeniedException("Chỉ quản lý được thực hiện thao tác này");
        return user;
    }
}
