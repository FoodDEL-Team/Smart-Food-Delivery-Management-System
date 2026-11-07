/**
 * Stores the constructor supplied identity and role of an application user. Fields are private and final, and no setters or constructor validation are provided.
 *
 * <p>Example usage:</p>
 * <pre>{@code
 * User customer = new User(1, "Customer", "customer@example.com", "Customer");
 * String role = customer.getRole();
 * }</pre>
 *
 * @since 0.0.1-SNAPSHOT
 * @see #getRole()
 */
public class User {
    /**
     * Database user identifier supplied at construction.
     */
    private final int userId;
    /**
     * Stored name value used by User.
     */
    private final String name;
    /**
     * Stored account email value.
     */
    private final String email;
    /**
     * Stored application or observer audience role.
     */
    private final String role;

    /**
     * Stores the supplied identity values without validating them.
     *
     * <p>Strings may be null; the constructor does not enforce known role names.</p>
     *
     * @param userId database user identifier
     * @param name display name to store
     * @param email account email value
     * @param role application role or selected registration role
     */
    public User(int userId, String name, String email, String role) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.role = role;
    }

    /**
     * Returns the stored database user identifier.
     *
     * @return the stored identifier
     */
    public int getUserId() { return userId; }
    /**
     * Returns the stored account display name.
     *
     * @return the stored name
     */
    public String getName() { return name; }
    /**
     * Returns the email value supplied at construction.
     *
     * @return the stored email, possibly null
     */
    public String getEmail() { return email; }
    /**
     * Returns the stored account or registration role.
     *
     * @return the stored role
     */
    public String getRole() { return role; }
}
