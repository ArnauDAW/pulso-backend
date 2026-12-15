package com.pulso.security;

import jakarta.servlet.http.HttpServletRequest;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Límite de intentos en memoria (ventana deslizante) para frenar ataques de fuerza
 * bruta al login y el envío masivo de registros o códigos. Con un único servidor
 * basta; si algún día hay varios, habría que guardarlo en una base compartida.
 */
@Component
public class RateLimiter {

    private final Map<String, Deque<Long>> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    @Autowired
    public RateLimiter() {
        this(Clock.systemUTC());
    }

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Cuenta un intento con esa clave y lanza 429 si en la ventana ya se han
     * hecho {@code max}. El mensaje dice cuánto queda para volver a intentarlo.
     */
    public void check(String key, int max, Duration window) {
        long now = clock.millis();
        long since = now - window.toMillis();
        Deque<Long> times = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());

        synchronized (times) {
            while (!times.isEmpty() && times.peekFirst() <= since) {
                times.pollFirst();
            }
            if (times.size() >= max) {
                long waitMinutes = Math.max(1, (times.peekFirst() + window.toMillis() - now + 59_999) / 60_000);
                throw new ResponseStatusException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Demasiados intentos. Vuelve a probar en " + waitMinutes
                                + (waitMinutes == 1 ? " minuto." : " minutos."));
            }
            times.addLast(now);
        }
    }

    /** IP del socio. Detrás de un proxy inverso, la real llega en X-Forwarded-For. */
    public static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    /** Limpia las claves sin intentos recientes para que la memoria no crezca. */
    @Scheduled(fixedDelay = 10 * 60 * 1000)
    public void cleanUp() {
        long oldest = clock.millis() - Duration.ofHours(2).toMillis();
        attempts.entrySet().removeIf(entry -> {
            synchronized (entry.getValue()) {
                return entry.getValue().isEmpty() || entry.getValue().peekLast() < oldest;
            }
        });
    }
}
