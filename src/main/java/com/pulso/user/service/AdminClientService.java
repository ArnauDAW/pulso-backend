package com.pulso.user.service;

import com.pulso.booking.dto.BookingResponse;
import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.user.verification.EmailVerificationRepository;
import com.pulso.user.dto.admin.AdminClientResponse;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminClientService {

    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final EmailVerificationRepository emailVerificationRepository;

    public AdminClientService(
            UserRepository userRepository,
            BookingRepository bookingRepository,
            EmailVerificationRepository emailVerificationRepository) {
        this.userRepository = userRepository;
        this.bookingRepository = bookingRepository;
        this.emailVerificationRepository = emailVerificationRepository;
    }

    @Transactional(readOnly = true)
    public List<AdminClientResponse> findClients(String search) {
        List<User> clients;

        if (search == null || search.isBlank()) {
            clients = userRepository.findByRoleOrderByNameAsc(Role.CLIENT);
        } else {
            String term = search.trim();

            clients = userRepository
                    .findByRoleAndNameContainingIgnoreCaseOrderByNameAsc(
                            Role.CLIENT, term);

            List<User> phoneMatches = new java.util.ArrayList<>(userRepository
                    .findByRoleAndEmailContainingIgnoreCaseOrderByNameAsc(Role.CLIENT, term));
            phoneMatches.addAll(userRepository
                    .findByRoleAndPhoneContainingOrderByNameAsc(Role.CLIENT, term));

            for (User phoneMatch : phoneMatches) {
                boolean alreadyIncluded = clients.stream()
                        .anyMatch(client -> client.getId().equals(phoneMatch.getId()));

                if (!alreadyIncluded) {
                    clients.add(phoneMatch);
                }
            }

            clients.sort((first, second) -> first.getName().compareToIgnoreCase(second.getName()));
        }

        Map<Long, Long> noShows = new HashMap<>();
        for (Object[] row : bookingRepository.countByStatusPerClient(BookingStatus.NO_SHOW)) {
            noShows.put((Long) row[0], (Long) row[1]);
        }

        return clients.stream()
                .filter(client -> !client.isDeleted())
                .map(client -> {
                    AdminClientResponse response = AdminClientResponse.fromEntity(client);
                    response.setNoShowCount(noShows.getOrDefault(client.getId(), 0L));
                    return response;
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminClientResponse findClient(Long clientId) {
        User client = findClientEntity(clientId);
        AdminClientResponse response = AdminClientResponse.fromEntity(client);
        response.setNoShowCount(bookingRepository.countByClient_IdAndStatus(clientId, BookingStatus.NO_SHOW));
        return response;
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> findClientBookings(Long clientId) {
        findClientEntity(clientId);

        return bookingRepository
                .findByClient_IdOrderByStartTimeDesc(clientId)
                .stream()
                .map(BookingResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> findUpcomingBookings(Long clientId) {
        findClientEntity(clientId);

        LocalDateTime now = LocalDateTime.now();

        return bookingRepository
                .findByClient_IdOrderByStartTimeDesc(clientId)
                .stream()
                .filter(booking -> booking.getStartTime().isAfter(now)
                        && booking.getStatus() == BookingStatus.CONFIRMED)
                .map(BookingResponse::fromEntity)
                .toList();
    }

    /** Corrige el nombre del socio. A partir de ahí el socio ya no puede cambiarlo. */
    @Transactional
    public AdminClientResponse rename(Long clientId, String name) {
        User client = findClientEntity(clientId);
        requireNotDeleted(client);

        client.setName(name.trim());
        client.setNameLocked(true);

        return AdminClientResponse.fromEntity(userRepository.save(client));
    }

    /** Bloquea o desbloquea al socio: bloqueado no puede iniciar sesión ni reservar. */
    @Transactional
    public AdminClientResponse setBlocked(Long clientId, boolean blocked) {
        User client = findClientEntity(clientId);
        requireNotDeleted(client);

        if (client.isBlocked() != blocked) {
            client.setBlocked(blocked);
        }

        return AdminClientResponse.fromEntity(userRepository.save(client));
    }

    /**
     * Elimina la cuenta del socio. Sus datos personales se borran, pero las reservas
     * pasadas se conservan (anónimas) porque forman parte de la contabilidad.
     * Las reservas futuras se cancelan para liberar la agenda.
     *
     * @return número de reservas futuras canceladas
     */
    @Transactional
    public int delete(Long clientId) {
        User client = findClientEntity(clientId);
        requireNotDeleted(client);

        LocalDateTime now = LocalDateTime.now();
        int cancelled = 0;
        for (Booking booking : bookingRepository.findByClient_IdOrderByStartTimeDesc(clientId)) {
            if (booking.getStartTime().isAfter(now)
                    && booking.getStatus() == BookingStatus.CONFIRMED) {
                booking.setStatus(BookingStatus.CANCELLED);
                cancelled++;
            }
        }

        emailVerificationRepository.invalidatePendingByEmail(client.getEmail());

        client.setName("Socio eliminado");
        client.setPhone(null);
        client.setEmail("eliminado-" + client.getId() + "@pulso.local");
        client.setPassword(null);
        client.setActive(false);
        client.setEmailVerified(false);
        client.setBlocked(false);
        client.setDeletedAt(now);
        userRepository.save(client);

        return cancelled;
    }

    private static void requireNotDeleted(User client) {
        if (client.isDeleted()) {
            throw new ResponseStatusException(HttpStatus.GONE, "Este socio ya fue eliminado");
        }
    }

    private User findClientEntity(Long clientId) {
        User user = userRepository.findById(clientId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No se ha encontrado el socio"));

        if (user.getRole() != Role.CLIENT) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "No se ha encontrado el socio");
        }

        return user;
    }
}
