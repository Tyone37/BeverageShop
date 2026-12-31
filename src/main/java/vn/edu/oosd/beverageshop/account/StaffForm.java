package vn.edu.oosd.beverageshop.account;

import jakarta.validation.constraints.*;

/** Chỉ nhận hồ sơ nhân viên; vai trò và trạng thái do máy chủ quyết định. */
public final class StaffForm {
    private StaffForm() {}

    public record Profile(
            @NotBlank(message = "Nhập tên nhân viên") @Size(max = 100, message = "Tên tối đa 100 ký tự") String firstName,
            @NotBlank(message = "Nhập họ và tên đệm") @Size(max = 100, message = "Họ tối đa 100 ký tự") String lastName,
            @NotBlank(message = "Nhập email") @Email(message = "Email không hợp lệ")
            @Size(max = 254, message = "Email tối đa 254 ký tự") String email) {
        public Profile {
            firstName = clean(firstName); lastName = clean(lastName); email = clean(email);
        }
    }

    public record Create(
            @NotBlank(message = "Nhập tên đăng nhập")
            @Pattern(regexp = "[a-zA-Z0-9._-]{3,50}", message = "Tên đăng nhập gồm 3–50 chữ, số hoặc dấu . _ -") String username,
            @NotBlank(message = "Nhập mật khẩu")
            @Size(min = 8, max = 64, message = "Mật khẩu gồm 8–64 ký tự") String password,
            @NotBlank(message = "Nhập tên nhân viên") @Size(max = 100, message = "Tên tối đa 100 ký tự") String firstName,
            @NotBlank(message = "Nhập họ và tên đệm") @Size(max = 100, message = "Họ tối đa 100 ký tự") String lastName,
            @NotBlank(message = "Nhập email") @Email(message = "Email không hợp lệ")
            @Size(max = 254, message = "Email tối đa 254 ký tự") String email) {
        public Create {
            username = clean(username); firstName = clean(firstName); lastName = clean(lastName); email = clean(email);
        }

        @AssertTrue(message = "Mật khẩu quá dài; hãy dùng ít ký tự hơn (tối đa 72 byte UTF-8)")
        public boolean isPasswordWithinByteLimit() {
            return password == null || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72;
        }

        @Override public String toString() { return "Create[username=" + username + ", password=[REDACTED]]"; }
    }

    private static String clean(String text) { return text == null ? null : text.strip(); }
}
