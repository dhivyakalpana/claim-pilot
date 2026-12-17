package com.claimpilot.orchestrator.config;

import com.claimpilot.orchestrator.domain.UserAccount;
import com.claimpilot.orchestrator.repo.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the "adjuster" account from ADJUSTER_PASSWORD on first start. No default password is ever created. */
@Component
public class Seeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(Seeder.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String adjusterPassword;

    public Seeder(UserRepository users, PasswordEncoder encoder, @Value("${app.seed.adjuster-password:}") String adjusterPassword) {
        this.users = users;
        this.encoder = encoder;
        this.adjusterPassword = adjusterPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adjusterPassword.isBlank()) { log.warn("ADJUSTER_PASSWORD not set: no adjuster account created."); return; }
        if (users.findByUsername("adjuster").isEmpty()) {
            users.save(new UserAccount("adjuster", encoder.encode(adjusterPassword), "ADJUSTER"));
            log.info("Created 'adjuster' account.");
        }
    }
}
