package com.pulso.training;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Cálculo de los músculos trabajados que pinta el mapa del cuerpo. */
class MuscleLoadTests {

    private static Exercise exercise(String name, MuscleGroup main, MuscleGroup... secondary) {
        Exercise e = new Exercise();
        e.setName(name);
        e.setMuscleGroup(main);
        e.setSecondaryMuscles(secondary.length == 0 ? EnumSet.noneOf(MuscleGroup.class) : EnumSet.of(secondary[0], secondary));
        return e;
    }

    @Test
    void principalCuentaUnaSerieYSecundarioMedia() {
        Exercise bench = exercise("Press de banca", MuscleGroup.PECHO, MuscleGroup.TRICEPS, MuscleGroup.HOMBROS);
        Exercise curl = exercise("Curl", MuscleGroup.BICEPS);
        Workout w = new Workout();
        for (int i = 1; i <= 4; i++) w.addSet(bench, i, new BigDecimal("60"), 8);
        for (int i = 1; i <= 3; i++) w.addSet(curl, i, new BigDecimal("12"), 10);

        Map<String, Double> load = TrainingService.muscleLoad(List.of(w)).stream()
                .collect(Collectors.toMap(TrainingDtos.MuscleLoadDto::muscle, TrainingDtos.MuscleLoadDto::sets));

        assertThat(load).containsEntry("PECHO", 4.0).containsEntry("BICEPS", 3.0)
                .containsEntry("TRICEPS", 2.0).containsEntry("HOMBROS", 2.0).hasSize(4);
        // Ordenado de más a menos trabajo
        assertThat(TrainingService.muscleLoad(List.of(w)).getFirst().muscle()).isEqualTo("PECHO");
    }

    @Test
    void sinEntrenosNoHayMusculos() {
        assertThat(TrainingService.muscleLoad(List.of())).isEmpty();
    }
}
