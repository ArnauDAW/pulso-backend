package com.pulso.security;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfig {

        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder();
        }

        @Value("${app.cors.allowed-origins:http://localhost:4200}")
        private List<String> allowedOrigins;

        @Bean
        public CorsConfigurationSource corsConfigurationSource() {
                CorsConfiguration configuration = new CorsConfiguration();

                configuration.setAllowedOrigins(allowedOrigins);

                configuration.setAllowedMethods(
                                List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));

                configuration.setAllowedHeaders(
                                List.of("*"));

                configuration.setAllowCredentials(true);

                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();

                source.registerCorsConfiguration("/api/**", configuration);

                return source;
        }

        @Bean
        public SecurityFilterChain securityFilterChain(
                        HttpSecurity http,
                        JwtAuthenticationFilter jwtAuthenticationFilter) throws Exception {

                http
                                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                                .csrf(csrf -> csrf.disable())

                                .formLogin(form -> form.disable())

                                .httpBasic(basic -> basic.disable())

                                .sessionManagement(session -> session
                                                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                                .exceptionHandling(exceptions -> exceptions
                                                .authenticationEntryPoint(
                                                                (request, response, exception) -> response.sendError(
                                                                                HttpStatus.UNAUTHORIZED.value()))
                                                .accessDeniedHandler(
                                                                (request, response, exception) -> response.sendError(
                                                                                HttpStatus.FORBIDDEN.value())))

                                .authorizeHttpRequests(auth -> auth

                                                // Autenticación y endpoints públicos generales
                                                .requestMatchers(
                                                                "/api/auth/**",
                                                                "/error")
                                                .permitAll()

                                                // Consulta pública de clases
                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/classes",
                                                                "/api/classes/*",
                                                                "/api/memberships/plans",
                                                                "/api/exercises",
                                                                "/api/routines/templates")
                                                .permitAll()

                                                // Consulta pública del horario y de las sesiones con plazas libres
                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/schedule/day",
                                                                "/api/schedule/week",
                                                                "/api/schedule/classes",
                                                                "/api/schedule/sessions",
                                                                "/api/health",
                                                                "/api/business")
                                                .permitAll()

                                                // Errores de la web (para el log del servidor)
                                                .requestMatchers(HttpMethod.POST, "/api/client-errors")
                                                .permitAll()

                                                // Gestión de clases solo para administradores (consultar es público)
                                                .requestMatchers(HttpMethod.GET, "/api/classes/admin/**")
                                                .hasRole("ADMIN")
                                                .requestMatchers(HttpMethod.POST, "/api/classes", "/api/classes/**")
                                                .hasRole("ADMIN")
                                                .requestMatchers(HttpMethod.PUT, "/api/classes/**")
                                                .hasRole("ADMIN")
                                                .requestMatchers(HttpMethod.PATCH, "/api/classes/**")
                                                .hasRole("ADMIN")
                                                .requestMatchers(HttpMethod.DELETE, "/api/classes/**")
                                                .hasRole("ADMIN")

                                                // Reservas en recepción: solo administradores
                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/bookings/admin", "/api/bookings/admin/private")
                                                .hasRole("ADMIN")

                                                // Clases particulares: ver huecos libres es público; pedirla, solo socios
                                                .requestMatchers(HttpMethod.GET, "/api/bookings/private/activities",
                                                                "/api/bookings/private/free")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.POST, "/api/bookings/private")
                                                .hasRole("CLIENT")

                                                // Crear reservas web: solo socios autenticados
                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/bookings")
                                                .hasRole("CLIENT")

                                                // Consultar las propias reservas
                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/bookings/my")
                                                .hasRole("CLIENT")

                                                // Consultar todas las reservas: solo administradores
                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/bookings")
                                                .hasRole("ADMIN")

                                                // Cerrar reservas: solo administradores
                                                .requestMatchers(
                                                                HttpMethod.PATCH,
                                                                "/api/bookings/*/complete",
                                                                "/api/bookings/*/no-show")
                                                .hasRole("ADMIN")

                                                // Valorar una clase: solo el socio
                                                .requestMatchers(HttpMethod.PATCH, "/api/bookings/*/rating", "/api/bookings/*/attendance")
                                                .hasRole("CLIENT")

                                                // Cancelar o cambiar de sesión: socios o administradores
                                                .requestMatchers(
                                                                HttpMethod.PATCH,
                                                                "/api/bookings/*/cancel",
                                                                "/api/bookings/*/reschedule")
                                                .hasAnyRole("CLIENT", "ADMIN")

                                                // Todas las rutas administrativas
                                                .requestMatchers("/api/admin/**")
                                                .hasRole("ADMIN")

                                                // Cualquier otra petición requiere autenticación
                                                .anyRequest().authenticated())

                                .addFilterBefore(
                                                jwtAuthenticationFilter,
                                                UsernamePasswordAuthenticationFilter.class);

                return http.build();
        }
}
