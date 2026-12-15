package com.pulso.recommendation;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Lee y guarda los parámetros del recomendador (si no hay fila, usa los valores por defecto). */
@Service
public class RecommenderSettingsService {

    private final RecommenderSettingsRepository repository;

    public RecommenderSettingsService(RecommenderSettingsRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public RecommenderSettings get() {
        return repository.findById(RecommenderSettings.SINGLETON_ID).orElseGet(RecommenderSettings::new);
    }

    @Transactional
    public RecommenderSettings update(double alphaBase, int coldStart, int neighbors, int minCommon, int maxPerCategory) {
        if (alphaBase < 0 || alphaBase > 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El peso del contenido debe estar entre 0 y 1");
        }
        if (coldStart < 1 || coldStart > 100 || neighbors < 1 || neighbors > 500 || minCommon < 1 || minCommon > 10
                || maxPerCategory < 0 || maxPerCategory > 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Algún parámetro está fuera de rango");
        }
        RecommenderSettings settings = get();
        settings.setAlphaBase(alphaBase);
        settings.setColdStartInteractions(coldStart);
        settings.setNeighbors(neighbors);
        settings.setMinCommon(minCommon);
        settings.setMaxPerCategory(maxPerCategory);
        return repository.save(settings);
    }
}
