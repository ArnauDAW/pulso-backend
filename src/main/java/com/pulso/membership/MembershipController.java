package com.pulso.membership;

import com.pulso.activity.service.ActivityEventService;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import java.time.YearMonth;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Planes (público), el plan del socio y las cuotas (administración). */
@RestController
public class MembershipController {

    public record FeeRequest(Long userId, String month, FeeMethod method) {
    }

    public record PlanRequest(MembershipPlan plan) {
    }

    private final MembershipService memberships;
    private final ActivityEventService activity;
    private final UserRepository userRepository;

    public MembershipController(MembershipService memberships, ActivityEventService activity,
                                UserRepository userRepository) {
        this.memberships = memberships;
        this.activity = activity;
        this.userRepository = userRepository;
    }

    @GetMapping("/api/memberships/plans")
    public List<MembershipService.PlanInfo> plans() {
        return memberships.plans();
    }

    @GetMapping("/api/memberships/me")
    public MembershipService.MemberMembership mine(Authentication authentication) {
        return memberships.forMember(currentUser(authentication).getId());
    }

    @GetMapping("/api/admin/memberships")
    public MembershipService.MonthFees month(@RequestParam(required = false) String month) {
        return memberships.month(month == null ? YearMonth.now() : parse(month));
    }

    @GetMapping("/api/admin/memberships/fees")
    public List<MembershipService.FeeInfo> fees(@RequestParam String from, @RequestParam String to) {
        return memberships.feesBetween(parse(from), parse(to));
    }

    @PostMapping("/api/admin/memberships/fees")
    @ResponseStatus(HttpStatus.CREATED)
    public MembershipService.FeeInfo register(@RequestBody FeeRequest request, Authentication authentication) {
        if (request.userId() == null || request.month() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Faltan el socio o el mes");
        }
        MembershipService.FeeInfo fee = memberships.registerFee(request.userId(), parse(request.month()), request.method());
        activity.record("FEE_REGISTERED", "Cuota de " + fee.period() + " de " + fee.userName() + " cobrada ("
                + fee.planLabel() + ", " + fee.amount() + " €, " + fee.paymentMethod() + ")", null, currentUser(authentication));
        return fee;
    }

    @DeleteMapping("/api/admin/memberships/fees/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long id, Authentication authentication) {
        MembershipService.FeeInfo fee = memberships.removeFee(id);
        activity.record("FEE_REMOVED", "Cuota de " + fee.period() + " de " + fee.userName() + " anulada",
                null, currentUser(authentication));
    }

    @PutMapping("/api/admin/memberships/{userId}/plan")
    public MembershipService.PlanInfo changePlan(@PathVariable Long userId, @RequestBody PlanRequest request,
                                                 Authentication authentication) {
        User user = memberships.changePlan(userId, request.plan());
        activity.record("PLAN_CHANGED", user.getName() + " pasa al plan " + user.getPlan().getLabel(),
                null, currentUser(authentication));
        return memberships.plans().stream().filter(p -> p.id() == user.getPlan()).findFirst().orElseThrow();
    }

    private static YearMonth parse(String month) {
        try {
            return YearMonth.parse(month);
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mes no válido (AAAA-MM)");
        }
    }

    private User currentUser(Authentication authentication) {
        if (authentication == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Inicia sesión");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));
    }
}
