package vn.edu.oosd.beverageshop.account;

import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.Comparator;
import java.util.List;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccount;
import org.salespointframework.useraccount.UserAccount.UserAccountIdentifier;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.oosd.beverageshop.shared.BusinessException;

/** Dịch vụ nghiệp vụ quản lý tài khoản nhân viên (tạo mới, cập nhật hồ sơ, khóa và mở khóa tài khoản). */
@Service
@Transactional(readOnly = true)
@PreAuthorize("hasRole('MANAGER')")
public class AccountService {
    private final UserAccountManagement users;
    private final CurrentActor actor;
    private final Validator validator;
    private final EntityManager entities;

    public AccountService(UserAccountManagement users, CurrentActor actor, Validator validator, EntityManager entities) {
        this.users = users; this.actor = actor; this.validator = validator; this.entities = entities;
    }

    public List<StaffView> staffAccounts() {
        actor.manager();
        return users.findAll().stream().filter(this::isStaff)
                .map(this::view).sorted(Comparator.comparing(StaffView::username)).toList();
    }

    public StaffView staff(String id) {
        actor.manager();
        return view(requiredStaff(id));
    }

    @Transactional
    public StaffView createStaff(StaffForm.Create form) {
        actor.manager();
        validate(form);
        if (users.findByUsername(form.username()).isPresent()) {
            throw new BusinessException("USERNAME_EXISTS", "Tên đăng nhập đã được sử dụng");
        }
        requireAvailableEmail(form.email(), null);
        UserAccount user = users.create(form.username(), UnencryptedPassword.of(form.password()), Role.of("STAFF"));
        user.setFirstname(form.firstName()).setLastname(form.lastName()).setEmail(form.email());
        users.save(user);
        entities.flush();
        return view(user);
    }

    @Transactional
    public StaffView updateStaff(String id, StaffForm.Profile form) {
        actor.manager();
        validate(form);
        UserAccount user = requiredStaff(id);
        requireAvailableEmail(form.email(), user.getId());
        user.setFirstname(form.firstName()).setLastname(form.lastName()).setEmail(form.email());
        return view(users.save(user));
    }

    @Transactional
    public void setEnabled(String id, boolean enabled) {
        actor.manager();
        UserAccount user = requiredStaff(id);
        user.setEnabled(enabled);
        users.save(user);
    }

    private UserAccount requiredStaff(String id) {
        UserAccount user = users.get(UserAccountIdentifier.of(id))
                .orElseThrow(() -> new BusinessException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản nhân viên"));
        if (!isStaff(user)) throw new AccessDeniedException("Chức năng này chỉ quản lý tài khoản nhân viên");
        return user;
    }

    private boolean isStaff(UserAccount user) {
        return user.hasRole(Role.of("STAFF")) && !user.hasRole(Role.of("MANAGER"));
    }

    private void requireAvailableEmail(String email, UserAccountIdentifier ownId) {
        boolean used = users.findAll().stream().anyMatch(user -> !user.getId().equals(ownId)
                && email.equalsIgnoreCase(user.getEmail()));
        if (used) throw new BusinessException("EMAIL_EXISTS", "Email đã được tài khoản khác sử dụng");
    }

    private <T> void validate(T form) {
        if (form == null) throw new IllegalArgumentException("Thiếu thông tin tài khoản");
        var failures = validator.validate(form);
        if (!failures.isEmpty()) throw new ConstraintViolationException(failures);
    }

    private StaffView view(UserAccount user) {
        return new StaffView(user.getId().toString(), user.getUsername(), user.getFirstname(), user.getLastname(),
                user.getEmail(), user.isEnabled());
    }

    public record StaffView(String id, String username, String firstName, String lastName, String email, boolean enabled) {}
}
