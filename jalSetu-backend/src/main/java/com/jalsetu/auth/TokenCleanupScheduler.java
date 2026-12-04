package com.jalsetu.auth;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class TokenCleanupScheduler {

    private final InvalidatedTokenRepository invalidatedTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;

    @Scheduled(fixedDelay = 3600000)
    @Transactional
    public void purgeExpiredTokens() {
        Instant now = Instant.now();
        int purgedJwt = invalidatedTokenRepository.deleteExpiredTokens(now);
        int purgedReset = passwordResetTokenRepository.deleteExpiredOrUsedTokens(now);
        if (purgedJwt > 0 || purgedReset > 0) {
            log.info("Purged {} expired JWTs and {} expired/used password reset tokens", purgedJwt, purgedReset);
        }
    }
}
