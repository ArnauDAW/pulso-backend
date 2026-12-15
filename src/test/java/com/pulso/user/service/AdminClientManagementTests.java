package com.pulso.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.security.JwtService;
import com.pulso.user.dto.LoginRequest;
import com.pulso.user.dto.UpdateProfileRequest;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;
import com.pulso.user.verification.EmailVerificationRepository;
import com.pulso.user.verification.EmailVerificationService;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class AdminClientManagementTests {

    private static final String EMAIL = "ana@pulso.test";

    private UserRepository users;
    private BookingRepository bookings;
    private EmailVerificationRepository verifications;
    private AdminClientService admin;
    private User client;

    @BeforeEach
    void setUp() throws Exception {
        users = mock(UserRepository.class);
        bookings = mock(BookingRepository.class);
        verifications = mock(EmailVerificationRepository.class);
        admin = new AdminClientService(users, bookings, verifications);

        client = new User();
        setId(client, 7L);
        client.setName("Ana");
        client.setEmail(EMAIL);
        client.setRole(Role.CLIENT);
        client.setActive(true);
        client.setEmailVerified(true);
        client.setPassword(new BCryptPasswordEncoder(4).encode("secreta123"));
        when(users.findById(7L)).thenReturn(Optional.of(client));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(client));
        when(users.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void renamingLocksTheNameForTheClient() {
        admin.rename(7L, "  Ana María López ");

        assertThat(client.getName()).isEqualTo("Ana María López");
        assertThat(client.isNameLocked()).isTrue();

        UpdateProfileRequest request = new UpdateProfileRequest("Otro nombre", EMAIL, null);
        assertThatThrownBy(() -> authService().updateProfile(EMAIL, request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void aBlockedClientCannotLogIn() {
        admin.setBlocked(7L, true);
        assertThat(client.isBlocked()).isTrue();
        assertThat(client.getBlockedAt()).isNotNull();

        LoginRequest login = new LoginRequest(EMAIL, "secreta123");
        assertThatThrownBy(() -> authService().login(login))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        admin.setBlocked(7L, false);
        assertThat(authService().login(login).name()).isEqualTo("Ana");
    }

    @Test
    void deletingAnonymisesTheClientAndCancelsFutureBookings() {
        Booking future = booking(LocalDateTime.now().plusDays(2), BookingStatus.CONFIRMED);
        Booking past = booking(LocalDateTime.now().minusDays(10), BookingStatus.COMPLETED);
        when(bookings.findByClient_IdOrderByStartTimeDesc(7L)).thenReturn(List.of(future, past));

        int cancelled = admin.delete(7L);

        assertThat(cancelled).isEqualTo(1);
        assertThat(future.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(past.getStatus()).isEqualTo(BookingStatus.COMPLETED);
        assertThat(client.getName()).isEqualTo("Socio eliminado");
        assertThat(client.getEmail()).isEqualTo("eliminado-7@pulso.local");
        assertThat(client.getPassword()).isNull();
        assertThat(client.isActive()).isFalse();
        assertThat(client.isDeleted()).isTrue();
        verify(verifications).invalidatePendingByEmail(EMAIL);
    }

    private AuthService authService() {
        return new AuthService(users, new BCryptPasswordEncoder(4), mock(JwtService.class), mock(EmailVerificationService.class));
    }

    private static Booking booking(LocalDateTime start, BookingStatus status) {
        Booking booking = new Booking();
        booking.setStartTime(start);
        booking.setStatus(status);
        return booking;
    }

    private static void setId(User user, Long id) throws Exception {
        Field field = User.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(user, id);
    }
}
