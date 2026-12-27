package com.ebank.auth.config;

import com.ebank.auth.domain.Role;
import com.ebank.auth.domain.User;
import com.ebank.auth.repository.UserRepository;
import com.ebank.auth.validation.PasswordPolicy;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Admins cannot self-register. The first admin comes from ADMIN_BOOTSTRAP_EMAIL / ADMIN_BOOTSTRAP_PASSWORD. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AdminBootstrapProperties props;
    private final UserRepository users;
    private final PasswordEncoder encoder;

    public AdminBootstrap(AdminBootstrapProperties props, UserRepository users, PasswordEncoder encoder) {
        this.props = props;
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(props.email()) || !StringUtils.hasText(props.password())) {
            return;
        }
        if (users.existsByRole(Role.ADMIN)) {
            return;
        }
        String problem = PasswordPolicy.violation(props.password());
        if (problem != null) {
            throw new IllegalStateException("ADMIN_BOOTSTRAP_PASSWORD is too weak: " + problem);
        }
        String email = props.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) {
            log.warn("Bootstrap admin not created: the email is already used by a non-admin account");
            return;
        }
        User admin = users.save(new User(email, encoder.encode(props.password()),
                StringUtils.hasText(props.fullName()) ? props.fullName() : "Platform Admin", null, Role.ADMIN));
        log.info("Bootstrap ADMIN account created (id={})", admin.getId());
    }
}
