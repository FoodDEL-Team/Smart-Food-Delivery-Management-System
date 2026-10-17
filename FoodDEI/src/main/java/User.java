public class User {
    private int user_id;
    private String name;
    private String email;
    private String password_hash;
    private String role;

    public User(int user_id, String name, String email,
                String password_hash, String role) {
        this.user_id = user_id;
        this.name = name;
        this.email = email;
        this.password_hash = password_hash;
        this.role = role;
    }
public String getName() {
    return name;
}
}