package com.pulso.membership;

import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Planes y cuotas. Cada socio tiene un plan con su cuota mensual; los bonos
 * incluyen un número de clases al mes y la prueba gratuita, dos clases en total.
 */
@Service
public class MembershipService {

    /** Estados que gastan una clase del bono (las faltas también; y las cancelaciones tardías, en la consulta). */
    static final List<BookingStatus> COUNTED = List.of(
            BookingStatus.CONFIRMED, BookingStatus.COMPLETED, BookingStatus.NO_SHOW);

    public record PlanInfo(MembershipPlan id, String label, BigDecimal monthlyPrice,
                           Integer classesPerMonth, String summary) {
        static PlanInfo of(MembershipPlan p) {
            return new PlanInfo(p, p.getLabel(), p.getMonthlyPrice(), p.getClassesPerMonth(), p.getSummary());
        }
    }

    public record FeeInfo(Long id, Long userId, String userName, String period, MembershipPlan plan,
                          String planLabel, BigDecimal amount, FeeMethod paymentMethod, LocalDateTime paidAt) {
        static FeeInfo of(MembershipFee f) {
            return new FeeInfo(f.getId(), f.getUser().getId(), f.getUser().getName(),
                    YearMonth.from(f.getPeriod()).toString(), f.getPlan(), f.getPlan().getLabel(),
                    f.getAmount(), f.getPaymentMethod(), f.getPaidAt());
        }
    }

    /** Lo que ve el socio en «Mi cuenta». */
    public record MemberMembership(PlanInfo plan, long usedClasses, Integer includedClasses,
                                   Integer remainingClasses, boolean currentFeePaid, List<FeeInfo> fees) {
    }

    /** Una fila de «Cuotas» en el panel: un socio y su cuota de ese mes. */
    public record FeeRow(Long userId, String name, String phone, MembershipPlan plan, String planLabel,
                         BigDecimal amount, long usedClasses, Integer includedClasses, FeeInfo fee) {
    }

    public record MonthFees(String month, List<FeeRow> rows, BigDecimal expected, BigDecimal collected,
                            int paidCount, int pendingCount, Map<MembershipPlan, Integer> membersByPlan) {
    }

    private final UserRepository userRepository;
    private final MembershipFeeRepository feeRepository;
    private final BookingRepository bookingRepository;

    public MembershipService(UserRepository userRepository, MembershipFeeRepository feeRepository,
                             BookingRepository bookingRepository) {
        this.userRepository = userRepository;
        this.feeRepository = feeRepository;
        this.bookingRepository = bookingRepository;
    }

    public List<PlanInfo> plans() {
        return List.of(MembershipPlan.values()).stream().map(PlanInfo::of).toList();
    }

    /** Clases gastadas: las del mes de esa fecha o, en la prueba, todas. */
    long usedClasses(User user, YearMonth month) {
        if (user.getPlan() != null && user.getPlan().isTrial()) {
            return bookingRepository.countClientClassesBetween(user.getId(),
                    LocalDateTime.of(2000, 1, 1, 0, 0), LocalDateTime.of(2100, 1, 1, 0, 0), COUNTED);
        }
        return bookingRepository.countClientClassesBetween(user.getId(),
                month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay(), COUNTED);
    }

    /** Comprueba que al socio le quedan clases en su plan para el mes de esa sesión. */
    @Transactional(readOnly = true)
    public void checkCanBook(User user, LocalDateTime sessionStart) {
        MembershipPlan plan = user.getPlan();
        if (plan == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Aún no tienes un plan. Pasa por recepción para elegir uno.");
        }
        Integer included = plan.getClassesPerMonth();
        if (included == null) {
            return;
        }
        long used = usedClasses(user, YearMonth.from(sessionStart));
        if (used >= included) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, plan.isTrial()
                    ? "Ya has usado las " + included + " clases de tu prueba gratuita. Elige un plan en recepción para seguir entrenando."
                    : "Tu " + plan.getLabel() + " incluye " + included + " clases al mes y ya las tienes todas. "
                      + "Cancela alguna o pásate a un plan mayor.");
        }
    }

    @Transactional(readOnly = true)
    public MemberMembership forMember(Long userId) {
        User user = findClient(userId);
        YearMonth now = YearMonth.now();
        MembershipPlan plan = user.getPlan();
        long used = plan == null ? 0 : usedClasses(user, now);
        Integer included = plan == null ? null : plan.getClassesPerMonth();
        List<FeeInfo> fees = feeRepository.findByUser_IdOrderByPeriodDesc(userId).stream()
                .limit(12).map(FeeInfo::of).toList();
        boolean paid = plan == null || plan.isTrial()
                || fees.stream().anyMatch(f -> f.period().equals(now.toString()));
        return new MemberMembership(plan == null ? null : PlanInfo.of(plan), used, included,
                included == null ? null : (int) Math.max(0, included - used), paid, fees);
    }

    /** Socios con plan de pago y su cuota de ese mes. */
    @Transactional(readOnly = true)
    public MonthFees month(YearMonth month) {
        LocalDate period = month.atDay(1);
        LocalDateTime monthEnd = month.plusMonths(1).atDay(1).atStartOfDay();
        Map<Long, MembershipFee> paid = new HashMap<>();
        for (MembershipFee f : feeRepository.findByPeriodBetweenOrderByPeriodAscPaidAtAsc(period, period)) {
            paid.put(f.getUser().getId(), f);
        }

        Map<Long, Long> used = new HashMap<>();
        for (Object[] row : bookingRepository.countClassesPerClientBetween(
                period.atStartOfDay(), monthEnd, COUNTED)) {
            used.put((Long) row[0], (Long) row[1]);
        }

        List<FeeRow> rows = new ArrayList<>();
        Map<MembershipPlan, Integer> byPlan = new java.util.EnumMap<>(MembershipPlan.class);
        BigDecimal expected = BigDecimal.ZERO;
        BigDecimal collected = BigDecimal.ZERO;
        int paidCount = 0;
        for (User u : userRepository.findByRoleOrderByNameAsc(Role.CLIENT)) {
            MembershipFee fee = paid.get(u.getId());
            boolean member = u.getPlan() != null && !u.isDeleted() && u.getCreatedAt().isBefore(monthEnd);
            if (!member && fee == null) {
                continue;
            }
            if (u.getPlan() != null) {
                byPlan.merge(u.getPlan(), 1, Integer::sum);
            }
            MembershipPlan plan = fee != null ? fee.getPlan() : u.getPlan();
            if (plan.isTrial()) {
                continue;
            }
            BigDecimal amount = fee != null ? fee.getAmount() : plan.getMonthlyPrice();
            expected = expected.add(amount);
            if (fee != null) {
                collected = collected.add(fee.getAmount());
                paidCount++;
            }
            rows.add(new FeeRow(u.getId(), u.getName(), u.getPhone(), plan, plan.getLabel(), amount,
                    used.getOrDefault(u.getId(), 0L), plan.getClassesPerMonth(),
                    fee == null ? null : FeeInfo.of(fee)));
        }
        rows.sort(Comparator.comparing((FeeRow r) -> r.fee() != null).thenComparing(FeeRow::name));
        return new MonthFees(month.toString(), rows, expected, collected, paidCount, rows.size() - paidCount, byPlan);
    }

    @Transactional(readOnly = true)
    public List<FeeInfo> feesBetween(YearMonth from, YearMonth to) {
        return feeRepository.findByPeriodBetweenOrderByPeriodAscPaidAtAsc(from.atDay(1), to.atDay(1))
                .stream().map(FeeInfo::of).toList();
    }

    @Transactional
    public FeeInfo registerFee(Long userId, YearMonth month, FeeMethod method) {
        if (method == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica cómo ha pagado");
        }
        User user = findClient(userId);
        if (user.getPlan() == null || user.getPlan().isTrial()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este socio no tiene un plan de pago");
        }
        if (month.isAfter(YearMonth.now().plusMonths(1))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solo se puede cobrar hasta el mes que viene");
        }
        if (feeRepository.findByUser_IdAndPeriod(userId, month.atDay(1)).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La cuota de ese mes ya está cobrada");
        }
        MembershipFee fee = new MembershipFee();
        fee.setUser(user);
        fee.setPeriod(month.atDay(1));
        fee.setPlan(user.getPlan());
        fee.setAmount(user.getPlan().getMonthlyPrice());
        fee.setPaymentMethod(method);
        fee.setPaidAt(LocalDateTime.now());
        return FeeInfo.of(feeRepository.save(fee));
    }

    @Transactional
    public FeeInfo removeFee(Long feeId) {
        MembershipFee fee = feeRepository.findById(feeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se ha encontrado la cuota"));
        FeeInfo info = FeeInfo.of(fee);
        feeRepository.delete(fee);
        return info;
    }

    @Transactional
    public User changePlan(Long userId, MembershipPlan plan) {
        if (plan == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige un plan");
        }
        User user = findClient(userId);
        user.setPlan(plan);
        return userRepository.save(user);
    }

    private User findClient(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se ha encontrado el socio"));
        if (user.getRole() != Role.CLIENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solo los socios tienen plan");
        }
        return user;
    }
}
