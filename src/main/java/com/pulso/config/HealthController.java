package com.pulso.config;

import com.pulso.security.RateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Size;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

/**
 * - GET /api/health: comprueba que el backend y la base de datos responden. Lo
 *   usa el monitor externo (UptimeRobot u otro) que avisa si la web se cae.
 * - POST /api/client-errors: la web envía aquí los errores que ve el usuario, para
 *   que queden en el log del servidor (docker compose logs backend).
 */
@RestController
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger("pulso.web-errors");

    private final JdbcTemplate jdbc;
    private final RateLimiter rateLimiter;

    public HealthController(JdbcTemplate jdbc, RateLimiter rateLimiter) {
        this.jdbc = jdbc;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping("/api/health")
    public ResponseEntity<Map<String, Object>> health() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok(Map.of("status", "ok", "time", Instant.now().toString()));
        } catch (Exception exception) {
            log.error("Health check: la base de datos no responde: {}", exception.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("status", "error", "detail", "La base de datos no responde"));
        }
    }

    public record ClientError(
            @Size(max = 500) String message,
            @Size(max = 300) String url,
            @Size(max = 4000) String stack,
            @Size(max = 300) String userAgent) {
    }

    @PostMapping("/api/client-errors")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clientError(@RequestBody ClientError error, HttpServletRequest request) {
        rateLimiter.check("client-errors:" + RateLimiter.clientIp(request), 30, Duration.ofMinutes(10));
        log.warn("Error en la web · {} · {} · {}\n{}",
                truncate(error.url(), 300),
                truncate(error.message(), 500),
                truncate(error.userAgent(), 300),
                truncate(error.stack(), 4000));
    }

    private static String truncate(String value, int max) {
        if (value == null) return "-";
        String clean = value.replaceAll("[\\r\\n\\t]+", " ").trim();
        return clean.length() > max ? clean.substring(0, max) + "…" : clean;
    }
}
