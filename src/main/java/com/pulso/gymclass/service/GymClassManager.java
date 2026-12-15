package com.pulso.gymclass.service;

import com.pulso.fitness.ClassCategory;
import com.pulso.gymclass.dto.GymClassRequest;
import com.pulso.gymclass.dto.GymClassResponse;
import com.pulso.gymclass.entity.GymClass;
import com.pulso.gymclass.repository.GymClassRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@Transactional
public class GymClassManager {

    private final GymClassRepository repository;
    private final com.pulso.schedule.ClassSlotRepository slotRepository;

    public GymClassManager(GymClassRepository repository, com.pulso.schedule.ClassSlotRepository slotRepository) {
        this.repository = repository;
        this.slotRepository = slotRepository;
    }

    @Transactional(readOnly = true)
    public List<GymClassResponse> findAllActive() {
        return repository.findByActiveTrueOrderByNameAsc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<GymClassResponse> findAllForAdmin() {
        return repository.findAll().stream()
                .sorted(java.util.Comparator.comparing(GymClass::getName, String.CASE_INSENSITIVE_ORDER))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public GymClassResponse findActiveById(Long id) {
        GymClass gymClass = repository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Clase no encontrada"));

        return toResponse(gymClass);
    }

    public GymClassResponse create(GymClassRequest request) {
        GymClass gymClass = new GymClass();
        updateFields(gymClass, request);

        return toResponse(repository.save(gymClass));
    }

    public GymClassResponse update(
            Long id,
            GymClassRequest request) {
        GymClass gymClass = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Clase no encontrada"));

        if (!gymClass.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No se puede editar una clase desactivada");
        }

        updateFields(gymClass, request);

        return toResponse(repository.save(gymClass));
    }

    public void deactivate(Long id) {
        GymClass gymClass = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Clase no encontrada"));

        gymClass.setActive(false);
        repository.save(gymClass);
    }

    /** Vuelve a ofrecer una clase desactivada. */
    public GymClassResponse reactivate(Long id) {
        GymClass gymClass = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Clase no encontrada"));

        gymClass.setActive(true);
        return toResponse(repository.save(gymClass));
    }

    private void updateFields(
            GymClass gymClass,
            GymClassRequest request) {
        gymClass.setName(request.name().trim());
        gymClass.setDescription(request.description());
        // Tipo: el escrito a mano si lo hay (de la lista o nuevo); si no, el elegido
        String typed = request.categoryName() == null ? "" : request.categoryName().trim();
        if (!typed.isEmpty()) {
            ClassCategory known = ClassCategory.fromName(typed);
            gymClass.setCategory(known);
            gymClass.setCategoryLabel(known == ClassCategory.OTRA ? typed : null);
        } else if (request.category() != null) {
            gymClass.setCategory(request.category());
            gymClass.setCategoryLabel(null);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe o elige el tipo de clase");
        }
        if (request.format() != null && request.format() != gymClass.getFormat()) {
            gymClass.setFormat(request.format());
            // Si pasa a personal o reducido, las sesiones que ya tiene se ajustan al aforo máximo
            if (gymClass.getId() != null) {
                int max = request.format().getMaxCapacity();
                slotRepository.findByGymClass_IdAndActiveTrue(gymClass.getId()).stream()
                        .filter(slot -> slot.getCapacity() > max)
                        .forEach(slot -> slot.setCapacity(max));
            }
        }
        gymClass.setIntensity(request.intensity());
        gymClass.setLevel(request.level());
        gymClass.setGoals(request.goals());
        gymClass.setImpact(request.impact());
        gymClass.setStressedZones(request.stressedZones());
        gymClass.setDurationMinutes(request.durationMinutes());
    }

    private GymClassResponse toResponse(GymClass gymClass) {
        return GymClassResponse.from(gymClass);
    }
}
