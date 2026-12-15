package com.pulso.recommendation;

import com.pulso.fitness.BodyZone;
import com.pulso.fitness.Goal;
import com.pulso.fitness.Experience;
import com.pulso.fitness.Level;
import com.pulso.fitness.Sex;
import com.pulso.fitness.TimeBand;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Perfil deportivo del socio (objetivo, nivel, días, lesiones, altura y peso). */
@Service
public class SportProfileService {

    public record ProfileDto(
            @NotNull(message = "Elige tu objetivo") Goal goal,
            @NotNull(message = "Elige tu nivel") Level level,
            @NotNull(message = "Elige la intensidad") @Min(1) @Max(5) Integer preferredIntensity,
            Set<DayOfWeek> availableDays,
            Set<TimeBand> timeBands,
            Set<BodyZone> injuries,
            @jakarta.validation.constraints.Min(value = 120, message = "La altura debe estar entre 120 y 230 cm")
            @jakarta.validation.constraints.Max(value = 230, message = "La altura debe estar entre 120 y 230 cm") Integer heightCm,
            @jakarta.validation.constraints.DecimalMin(value = "30", message = "El peso debe estar entre 30 y 250 kg")
            @jakarta.validation.constraints.DecimalMax(value = "250", message = "El peso debe estar entre 30 y 250 kg") java.math.BigDecimal weightKg,
            @Min(value = 14, message = "La edad debe estar entre 14 y 99 años")
            @Max(value = 99, message = "La edad debe estar entre 14 y 99 años") Integer age,
            Sex sex,
            Experience experience,
            @Min(value = 20, message = "Elige entre 20 y 180 minutos por sesión")
            @Max(value = 180, message = "Elige entre 20 y 180 minutos por sesión") Integer sessionMinutes,
            LocalDateTime updatedAt) {

        static ProfileDto from(SportProfile p) {
            return new ProfileDto(p.getGoal(), p.getLevel(), p.getPreferredIntensity(), p.getAvailableDays(),
                    p.getTimeBands(), p.getInjuries(), p.getHeightCm(), p.getWeightKg(), p.getAge(), p.getSex(),
                    p.getExperience(), p.getSessionMinutes(), p.getUpdatedAt());
        }
    }

    private final SportProfileRepository repository;
    private final UserRepository userRepository;

    public SportProfileService(SportProfileRepository repository, UserRepository userRepository) {
        this.repository = repository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public Optional<ProfileDto> find(Long userId) {
        return repository.findByUser_Id(userId).map(ProfileDto::from);
    }

    @Transactional
    public ProfileDto save(Long userId, ProfileDto dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
        SportProfile profile = repository.findByUser_Id(userId).orElseGet(SportProfile::new);
        profile.setUser(user);
        profile.setGoal(dto.goal());
        profile.setLevel(dto.level());
        profile.setPreferredIntensity(dto.preferredIntensity());
        profile.setAvailableDays(dto.availableDays());
        profile.setTimeBands(dto.timeBands());
        profile.setInjuries(dto.injuries());
        profile.setHeightCm(dto.heightCm());
        profile.setBirthYear(dto.age() == null ? null : java.time.Year.now().getValue() - dto.age());
        profile.setSex(dto.sex());
        profile.setExperience(dto.experience());
        profile.setSessionMinutes(dto.sessionMinutes());
        profile.setWeightKg(dto.weightKg() == null ? null : dto.weightKg().setScale(1, java.math.RoundingMode.HALF_UP));
        return ProfileDto.from(repository.saveAndFlush(profile));
    }
}
