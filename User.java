/** Учётная запись. Пароль хранится только в виде хеша (см. PasswordUtil). */
public class User {
    public static final String ROLE_ADMIN = "admin";
    public static final String ROLE_CUSTOMER = "user";

    private final String username;
    private String passwordHash;
    private final String role;

    public User(String username, String passwordHash, String role) {
        this.username = username == null ? "" : username.trim();
        this.passwordHash = passwordHash == null ? "" : passwordHash;
        this.role = (role == null || role.isBlank()) ? ROLE_CUSTOMER : role.trim();
    }

    public String getUsername() { return username; }
    public String getPassword() { return passwordHash; }
    public void setPassword(String passwordHash) { this.passwordHash = passwordHash; }
    public String getRole() { return role; }
    public boolean isAdmin() { return ROLE_ADMIN.equalsIgnoreCase(role); }
}
