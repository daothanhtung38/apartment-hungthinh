package com.hungthinh.hungthinh.models.configunation;

import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.implement.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AdminSeeder implements ApplicationRunner {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    @Value("${app.bootstrap-admin.enabled:true}") private boolean enabled;
    @Value("${app.bootstrap-admin.username:admin}") private String username;
    @Value("${app.bootstrap-admin.password:}") private String password;

    @Override @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled || users.existsByRole(UserRole.ADMIN)) return;
        if (username == null || !username.matches("[A-Za-z0-9_.-]{4,50}")) throw new IllegalStateException("Invalid bootstrap admin username");
        if (password == null || password.isBlank()) throw new IllegalStateException("Set BOOTSTRAP_ADMIN_PASSWORD before the first startup, or disable BOOTSTRAP_ADMIN_ENABLED");
        AuthService.validatePassword(password);
        if (users.existsByUsername(username)) throw new IllegalStateException("Bootstrap username is already in use; existing users are never promoted automatically");
        users.saveAndFlush(User.builder().username(username).password(encoder.encode(password)).role(UserRole.ADMIN).build());
    }
}
