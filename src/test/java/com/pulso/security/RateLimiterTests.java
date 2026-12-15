package com.pulso.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class RateLimiterTests {

    /** Reloj que se puede adelantar a mano. */
    private static final class MovableClock extends Clock {
        Instant now = Instant.parse("2026-11-13T10:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void blocksAfterTheLimitAndAllowsAgainWhenTheWindowPasses() {
        MovableClock clock = new MovableClock();
        RateLimiter limiter = new RateLimiter(clock);

        for (int i = 0; i < 3; i++) {
            limiter.check("login:+34600", 3, Duration.ofMinutes(15));
        }
        assertThatThrownBy(() -> limiter.check("login:+34600", 3, Duration.ofMinutes(15)))
                .hasMessageContaining("Demasiados intentos");
        // Otra clave no se ve afectada
        assertThatCode(() -> limiter.check("login:+34611", 3, Duration.ofMinutes(15))).doesNotThrowAnyException();

        clock.now = clock.now.plus(Duration.ofMinutes(16));
        assertThatCode(() -> limiter.check("login:+34600", 3, Duration.ofMinutes(15))).doesNotThrowAnyException();
    }
}
