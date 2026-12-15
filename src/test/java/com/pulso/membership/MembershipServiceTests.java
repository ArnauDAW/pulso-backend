package com.pulso.membership;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pulso.booking.repository.BookingRepository;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** Límite de clases de cada plan al reservar. */
class MembershipServiceTests {

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final MembershipService service = new MembershipService(
            mock(UserRepository.class), mock(MembershipFeeRepository.class), bookings);

    private static final LocalDateTime SESSION = LocalDateTime.of(2026, 12, 18, 19, 0);

    private User member(MembershipPlan plan) {
        User user = new User();
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", 7L);
        user.setPlan(plan);
        return user;
    }

    private void alreadyBooked(long classes) {
        when(bookings.countClientClassesBetween(eq(7L), any(), any(), anyList())).thenReturn(classes);
    }

    @Test
    void bono8AllowsTheEighthClassButNotTheNinth() {
        alreadyBooked(7);
        assertThatCode(() -> service.checkCanBook(member(MembershipPlan.BONO_8), SESSION)).doesNotThrowAnyException();

        alreadyBooked(8);
        assertThatThrownBy(() -> service.checkCanBook(member(MembershipPlan.BONO_8), SESSION))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("8 clases al mes");
    }

    @Test
    void unlimitedNeverHitsALimit() {
        alreadyBooked(40);
        assertThatCode(() -> service.checkCanBook(member(MembershipPlan.ILIMITADO), SESSION)).doesNotThrowAnyException();
    }

    @Test
    void trialAllowsTwoClassesInTotal() {
        alreadyBooked(2);
        assertThatThrownBy(() -> service.checkCanBook(member(MembershipPlan.PRUEBA), SESSION))
                .hasMessageContaining("prueba gratuita");
    }

    @Test
    void memberWithoutPlanCannotBook() {
        assertThatThrownBy(() -> service.checkCanBook(member(null), SESSION))
                .hasMessageContaining("plan");
    }
}
