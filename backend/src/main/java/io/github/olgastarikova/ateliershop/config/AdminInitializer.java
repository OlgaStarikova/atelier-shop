package io.github.olgastarikova.ateliershop.config;

import io.github.olgastarikova.ateliershop.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Creates the first admin from ADMIN_EMAIL / ADMIN_PASSWORD on startup (PLAN 2.5):
 * never a password hash in a migration.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminInitializer implements ApplicationRunner {

    private final UserService userService;

    @Value("${app.admin.email:}")
    private String email;

    @Value("${app.admin.password:}")
    private String password;

    @Override
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(email) || !StringUtils.hasText(password)) {
            log.warn("ADMIN_EMAIL / ADMIN_PASSWORD are not set: no admin account is created");
            return;
        }
        userService.createAdminIfMissing(email, password);
    }
}
