package com.stocklock.auth.service;

import com.stocklock.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

@Component
public class DevelopmentSeedAccountProfileEnforcer implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(DevelopmentSeedAccountProfileEnforcer.class);

    private final UserRepository userRepository;
    private final Environment environment;

    public DevelopmentSeedAccountProfileEnforcer(UserRepository userRepository, Environment environment) {
        this.userRepository = userRepository;
        this.environment = environment;
    }

    @Override
    public void afterSingletonsInstantiated() {
        boolean developmentProfileActive = environment.acceptsProfiles(Profiles.of("dev"));
        int updated = developmentProfileActive
                ? userRepository.enableDevelopmentSeedAccounts()
                : userRepository.disableDevelopmentSeedAccounts();
        if (updated > 0) {
            log.info("{} development seed account(s) {} for the active profile",
                    updated, developmentProfileActive ? "enabled" : "disabled");
        }
    }
}
