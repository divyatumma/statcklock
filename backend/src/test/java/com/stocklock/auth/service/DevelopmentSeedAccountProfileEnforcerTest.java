package com.stocklock.auth.service;

import com.stocklock.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.mockito.Mockito.*;

class DevelopmentSeedAccountProfileEnforcerTest {

    private final UserRepository userRepository = mock(UserRepository.class);

    @Test
    void enablesExactSeedAccountsWhenDevProfileIsActive() {
        when(userRepository.enableDevelopmentSeedAccounts()).thenReturn(2);
        var environment = new MockEnvironment();
        environment.setActiveProfiles("dev");
        var enforcer = new DevelopmentSeedAccountProfileEnforcer(
                userRepository, environment);

        enforcer.afterSingletonsInstantiated();

        verify(userRepository).enableDevelopmentSeedAccounts();
        verify(userRepository, never()).disableDevelopmentSeedAccounts();
    }

    @Test
    void disablesSeedAccountIdentitiesOutsideDevProfile() {
        when(userRepository.disableDevelopmentSeedAccounts()).thenReturn(2);
        var environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        var enforcer = new DevelopmentSeedAccountProfileEnforcer(
                userRepository, environment);

        enforcer.afterSingletonsInstantiated();

        verify(userRepository).disableDevelopmentSeedAccounts();
        verify(userRepository, never()).enableDevelopmentSeedAccounts();
    }
}
