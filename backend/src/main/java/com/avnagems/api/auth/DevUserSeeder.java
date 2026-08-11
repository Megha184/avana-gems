package com.avnagems.api.auth;

import com.avnagems.api.account.Address;
import com.avnagems.api.account.AddressRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds demo accounts for the {@code dev} profile so the storefront can be logged into
 * immediately, without registering. Idempotent — never re-creates existing accounts.
 *
 * <pre>
 *   Customer :  demo@avanagems.com  /  avana123
 *   Admin    :  admin@avanagems.com /  admin123
 * </pre>
 *
 * The customer also gets a default saved address so checkout can be completed in one click.
 */
@Component
@Profile("dev")
@Order(2)
public class DevUserSeeder implements CommandLineRunner {

    private final UserRepository users;
    private final AddressRepository addresses;
    private final PasswordEncoder passwordEncoder;

    public DevUserSeeder(UserRepository users, AddressRepository addresses, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.addresses = addresses;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        User demo = ensureUser("Divya Soulseeker", "demo@avanagems.com", "9876543210", "avana123", Role.CUSTOMER);
        ensureUser("Avana Admin", "admin@avanagems.com", "9000000000", "admin123", Role.ADMIN);

        if (demo != null && addresses.findByUserIdOrderByIsDefaultDescIdDesc(demo.getId()).isEmpty()) {
            Address a = new Address();
            a.setUserId(demo.getId());
            a.setName("Divya Soulseeker");
            a.setLine1("14, Moonstone Residency");
            a.setLine2("Koregaon Park");
            a.setCity("Pune");
            a.setState("Maharashtra");
            a.setPincode("411001");
            a.setPhone("9876543210");
            a.setDefault(true);
            addresses.save(a);
        }
    }

    private User ensureUser(String name, String email, String phone, String rawPassword, Role role) {
        String normalized = email.trim().toLowerCase();
        if (users.existsByEmail(normalized)) {
            return users.findByEmail(normalized).orElse(null);
        }
        User u = new User();
        u.setName(name);
        u.setEmail(normalized);
        u.setPhone(phone);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        return users.save(u);
    }
}
