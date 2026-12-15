-- Encuesta inicial del socio: edad, sexo, experiencia y minutos por sesión.
-- El recomendador los usa para clasificar al socio y adaptar las rutinas (series, repeticiones,
-- descanso, impacto y duración). Todos son opcionales para no romper los perfiles que ya existen.
ALTER TABLE sport_profiles
    ADD COLUMN birth_year      SMALLINT,
    ADD COLUMN sex             VARCHAR(10),
    ADD COLUMN experience      VARCHAR(20),
    ADD COLUMN session_minutes SMALLINT;

ALTER TABLE sport_profiles
    ADD CONSTRAINT chk_sport_profiles_session_minutes CHECK (session_minutes IS NULL OR session_minutes BETWEEN 20 AND 180);
