package com.pulso.group;

import com.pulso.booking.entity.Booking;
import com.pulso.booking.entity.BookingStatus;
import com.pulso.booking.repository.BookingRepository;
import com.pulso.booking.service.BookingManager;
import com.pulso.schedule.ClassSlot;
import com.pulso.schedule.ClassSlotRepository;
import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Grupos de entreno fijos. Al crear o ampliar un grupo se reserva la plaza de cada
 * socio en cada sesión del periodo; las que no se pueden (sesión llena, gimnasio cerrado,
 * el socio ya tiene otra clase) se saltan y se cuentan.
 *
 * Las reservas se crean una a una, cada una en su transacción, para que una sesión
 * llena no deshaga las demás: por eso los métodos que reservan no son @Transactional.
 */
@Service
public class TrainingGroupService {

    /** Un grupo dura como mucho 3 meses: se amplía cuando haga falta. */
    static final int MAX_DAYS = 92;

    public record SlotInfo(Long id, Long classId, String className, int dayOfWeek, String startTime,
                           String coach, String room, int capacity) {
        static SlotInfo of(ClassSlot s) {
            return new SlotInfo(s.getId(), s.getGymClass().getId(), s.getGymClass().getName(), s.getDayOfWeek(),
                    s.getStartTime().toString(), s.getCoach(), s.getRoom(), s.getCapacity());
        }
    }

    /** Plan del socio: «mensual» (Ilimitado o bono) o sin plan / prueba (paga por clase). */
    public record MemberInfo(Long id, String name, String email, String plan) {
    }

    /** Invitado a una sola sesión del grupo (paga la clase suelta o solo viene ese día). */
    public record GuestInfo(Long bookingId, Long userId, String name, LocalDateTime startTime, String plan) {
    }

    /** Respuestas de las próximas sesiones: va, no va y sin responder. */
    public record Answers(int going, int notGoing, int pending) {
    }

    public record GroupInfo(Long id, String name, LocalDate startDate, LocalDate endDate, boolean active,
                            List<SlotInfo> slots, List<MemberInfo> members, List<GuestInfo> guests,
                            int upcomingSessions, LocalDateTime nextSession, Answers nextAnswers, Answers upcomingAnswers) {
    }

    /** Lo que ha pasado al reservar: plazas creadas y sesiones que no se pudieron. */
    public record ScheduleResult(GroupInfo group, int created, int skipped) {
    }

    private final TrainingGroupRepository groups;
    private final ClassSlotRepository slots;
    private final UserRepository users;
    private final BookingRepository bookings;
    private final BookingManager bookingManager;

    public TrainingGroupService(TrainingGroupRepository groups, ClassSlotRepository slots, UserRepository users,
                                BookingRepository bookings, BookingManager bookingManager) {
        this.groups = groups;
        this.slots = slots;
        this.users = users;
        this.bookings = bookings;
        this.bookingManager = bookingManager;
    }

    @Transactional(readOnly = true)
    public List<GroupInfo> list() {
        LocalDateTime now = LocalDateTime.now();
        Map<Long, List<Booking>> upcoming = bookings.findByGroupIsNotNullAndStartTimeAfter(now).stream()
                .collect(Collectors.groupingBy(b -> b.getGroup().getId()));
        return groups.findAllByOrderByActiveDescStartDateDesc().stream()
                .map(g -> info(g, upcoming.getOrDefault(g.getId(), List.of())))
                .toList();
    }

    public ScheduleResult create(String name, List<Long> slotIds, List<Long> memberIds, LocalDate start, LocalDate end) {
        String cleanName = name == null ? "" : name.trim();
        if (cleanName.isEmpty() || cleanName.length() > 80) {
            throw bad("Ponle un nombre al grupo (hasta 80 caracteres)");
        }
        List<ClassSlot> chosenSlots = activeSlots(slotIds);
        List<User> members = clients(memberIds);
        checkPeriod(start, end);
        checkCapacity(chosenSlots, members.size());

        TrainingGroup group = new TrainingGroup();
        group.setName(cleanName);
        group.setStartDate(start);
        group.setEndDate(end);
        group.getSlots().addAll(chosenSlots);
        group.getMembers().addAll(members);
        group = groups.save(group);

        int[] counts = book(group, chosenSlots, members, start, end);
        return new ScheduleResult(find(group.getId()), counts[0], counts[1]);
    }

    /** Alarga el grupo hasta otra fecha (otra semana, otro mes…) y reserva las sesiones nuevas. */
    public ScheduleResult extend(Long groupId, LocalDate newEnd) {
        TrainingGroup group = load(groupId);
        if (!group.isActive()) {
            throw bad("El grupo está terminado");
        }
        if (newEnd == null || !newEnd.isAfter(group.getEndDate())) {
            throw bad("La nueva fecha tiene que ser posterior al final actual (" + group.getEndDate() + ")");
        }
        checkPeriod(group.getEndDate().plusDays(1), newEnd);
        LocalDate from = group.getEndDate().plusDays(1);
        group.setEndDate(newEnd);
        groups.save(group);
        int[] counts = book(group, new ArrayList<>(group.getSlots()), new ArrayList<>(group.getMembers()), from, newEnd);
        return new ScheduleResult(find(groupId), counts[0], counts[1]);
    }

    public ScheduleResult addMember(Long groupId, Long userId) {
        TrainingGroup group = load(groupId);
        if (!group.isActive()) {
            throw bad("El grupo está terminado");
        }
        User member = clients(List.of(userId)).getFirst();
        if (group.getMembers().stream().anyMatch(u -> u.getId().equals(userId))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, member.getName() + " ya está en el grupo");
        }
        checkCapacity(new ArrayList<>(group.getSlots()), group.getMembers().size() + 1);
        group.getMembers().add(member);
        groups.save(group);
        int[] counts = book(group, new ArrayList<>(group.getSlots()), List.of(member), group.getStartDate(), group.getEndDate());
        return new ScheduleResult(find(groupId), counts[0], counts[1]);
    }

    /**
     * Apunta a alguien a una sola sesión del grupo sin hacerlo fijo: quien paga por clase
     * o solo quiere venir ese día. Ya va confirmado, porque lo ha pedido él.
     */
    public ScheduleResult addGuest(Long groupId, Long userId, LocalDateTime startTime) {
        TrainingGroup group = load(groupId);
        if (!group.isActive()) {
            throw bad("El grupo está terminado");
        }
        User guest = clients(List.of(userId)).getFirst();
        if (group.getMembers().stream().anyMatch(u -> u.getId().equals(userId))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, guest.getName() + " ya es fijo en el grupo");
        }
        if (startTime == null || startTime.toLocalDate().isBefore(group.getStartDate())
                || startTime.toLocalDate().isAfter(group.getEndDate())) {
            throw bad("Elige una sesión dentro del periodo del grupo");
        }
        ClassSlot slot = group.getSlots().stream()
                .filter(s -> s.getDayOfWeek() == startTime.getDayOfWeek().getValue()
                        && s.getStartTime().equals(startTime.toLocalTime()))
                .findFirst()
                .orElseThrow(() -> bad("Esa hora no es una sesión del grupo"));
        Booking booking = bookingManager.createGroupBooking(group, userId, slot, startTime);
        booking.setAttendanceConfirmed(true);
        bookings.save(booking);
        return new ScheduleResult(find(groupId), 1, 0);
    }

    /** Saca a un socio del grupo y libera sus plazas futuras (sin gastar clase). */
    @Transactional
    public GroupInfo removeMember(Long groupId, Long userId) {
        TrainingGroup group = load(groupId);
        if (!group.getMembers().removeIf(u -> u.getId().equals(userId))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ese socio no está en el grupo");
        }
        releaseFuture(bookings.findByGroup_IdAndClient_IdAndStatusAndStartTimeAfter(
                groupId, userId, BookingStatus.CONFIRMED, LocalDateTime.now()));
        return find(groupId);
    }

    /** Termina el grupo: libera todas sus plazas futuras. Las pasadas se quedan como estaban. */
    @Transactional
    public GroupInfo end(Long groupId) {
        TrainingGroup group = load(groupId);
        group.setActive(false);
        LocalDate today = LocalDate.now();
        if (group.getEndDate().isAfter(today)) {
            group.setEndDate(today.isBefore(group.getStartDate()) ? group.getStartDate() : today);
        }
        releaseFuture(bookings.findByGroup_IdAndStatusAndStartTimeAfter(groupId, BookingStatus.CONFIRMED, LocalDateTime.now()));
        return find(groupId);
    }

    @Transactional(readOnly = true)
    public GroupInfo find(Long groupId) {
        TrainingGroup group = load(groupId);
        List<Booking> upcoming = bookings.findByGroup_IdAndStatusAndStartTimeAfter(groupId, BookingStatus.CONFIRMED, LocalDateTime.now());
        List<Booking> declined = bookings.findByGroup_IdAndStatusAndStartTimeAfter(groupId, BookingStatus.CANCELLED, LocalDateTime.now());
        List<Booking> all = new ArrayList<>(upcoming);
        all.addAll(declined);
        return info(group, all);
    }

    // ── internos ──

    /** Reserva cada sesión del periodo para cada socio. Devuelve [creadas, saltadas]. */
    private int[] book(TrainingGroup group, List<ClassSlot> groupSlots, List<User> members, LocalDate from, LocalDate to) {
        LocalDateTime now = LocalDateTime.now();
        int created = 0;
        int skipped = 0;
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            for (ClassSlot slot : groupSlots) {
                if (slot.getDayOfWeek() != day.getDayOfWeek().getValue()) continue;
                LocalDateTime start = day.atTime(slot.getStartTime());
                if (!start.isAfter(now)) continue;
                for (User member : members) {
                    try {
                        bookingManager.createGroupBooking(group, member.getId(), slot, start);
                        created++;
                    } catch (ResponseStatusException e) {
                        skipped++;
                    }
                }
            }
        }
        return new int[] { created, skipped };
    }

    private void releaseFuture(List<Booking> future) {
        for (Booking b : future) {
            b.setStatus(BookingStatus.CANCELLED);
            b.setCancelledByGym(true);
        }
        bookings.saveAll(future);
    }

    private GroupInfo info(TrainingGroup g, List<Booking> upcoming) {
        List<SlotInfo> slotInfos = g.getSlots().stream()
                .sorted(Comparator.comparingInt(ClassSlot::getDayOfWeek).thenComparing(ClassSlot::getStartTime))
                .map(SlotInfo::of).toList();
        List<MemberInfo> memberInfos = g.getMembers().stream()
                .sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER))
                .map(u -> new MemberInfo(u.getId(), u.getName(), u.getEmail(), planLabel(u))).toList();
        java.util.Set<Long> memberIds = g.getMembers().stream().map(User::getId).collect(Collectors.toSet());
        List<GuestInfo> guests = upcoming.stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED && !memberIds.contains(b.getClient().getId()))
                .sorted(Comparator.comparing(Booking::getStartTime))
                .map(b -> new GuestInfo(b.getId(), b.getClient().getId(), b.getClient().getName(), b.getStartTime(),
                        planLabel(b.getClient())))
                .toList();
        // Solo cuentan las plazas del grupo de verdad: las que liberó el gimnasio no.
        List<Booking> own = upcoming.stream().filter(b -> !b.isCancelledByGym()).toList();
        LocalDateTime next = own.stream().map(Booking::getStartTime).min(LocalDateTime::compareTo).orElse(null);
        List<Booking> nextOnes = next == null ? List.of() : own.stream().filter(b -> b.getStartTime().equals(next)).toList();
        int sessions = (int) own.stream().map(b -> b.getStartTime().truncatedTo(ChronoUnit.MINUTES)).distinct().count();
        return new GroupInfo(g.getId(), g.getName(), g.getStartDate(), g.getEndDate(), g.isActive(), slotInfos, memberInfos, guests,
                sessions, next, answers(nextOnes), answers(own));
    }

    private static String planLabel(User u) {
        if (u.getPlan() == null || u.getPlan().isTrial()) return "Por clase";
        return u.getPlan().getLabel();
    }

    private static Answers answers(List<Booking> list) {
        int going = 0, notGoing = 0, pending = 0;
        for (Booking b : list) {
            if (Boolean.FALSE.equals(b.getAttendanceConfirmed()) || b.getStatus() == BookingStatus.CANCELLED) notGoing++;
            else if (Boolean.TRUE.equals(b.getAttendanceConfirmed())) going++;
            else pending++;
        }
        return new Answers(going, notGoing, pending);
    }

    private TrainingGroup load(Long id) {
        return groups.findWithAllById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe ese grupo"));
    }

    private List<ClassSlot> activeSlots(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw bad("Elige al menos una sesión del horario");
        }
        List<ClassSlot> found = slots.findAllById(new LinkedHashSet<>(ids)).stream().filter(ClassSlot::isActive).toList();
        if (found.size() != new LinkedHashSet<>(ids).size()) {
            throw bad("Alguna de las sesiones ya no está en el horario");
        }
        return found;
    }

    private List<User> clients(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw bad("Añade al menos un socio al grupo");
        }
        List<User> found = users.findAllById(new LinkedHashSet<>(ids)).stream()
                .filter(u -> u.getRole() == Role.CLIENT && !u.isDeleted() && !u.isBlocked())
                .toList();
        if (found.size() != new LinkedHashSet<>(ids).size()) {
            throw bad("Algún socio no existe, está bloqueado o eliminado");
        }
        return found;
    }

    private static void checkPeriod(LocalDate start, LocalDate end) {
        if (start == null || end == null || end.isBefore(start)) {
            throw bad("Indica desde qué día y hasta cuándo dura el grupo");
        }
        if (end.isBefore(LocalDate.now())) {
            throw bad("El grupo tiene que acabar hoy o más adelante");
        }
        if (ChronoUnit.DAYS.between(start, end) > MAX_DAYS) {
            throw bad("Un grupo dura como mucho 3 meses: luego se amplía");
        }
    }

    private static void checkCapacity(List<ClassSlot> groupSlots, int people) {
        for (ClassSlot slot : groupSlots) {
            if (people > slot.getCapacity()) {
                throw bad("El grupo tiene " + people + " socios y la sesión de " + slot.getGymClass().getName()
                        + " solo tiene " + slot.getCapacity() + " plazas");
            }
        }
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
