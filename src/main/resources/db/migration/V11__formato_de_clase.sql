-- Formato de la clase: en grupo, grupo reducido o entrenamiento personal (1 a 1 o en pareja).
-- Las clases que ya existen son en grupo. El aforo de cada sesión se valida según el formato.
ALTER TABLE gym_classes ADD COLUMN format VARCHAR(20) NOT NULL DEFAULT 'GRUPAL'
    CHECK (format IN ('GRUPAL', 'REDUCIDO', 'PERSONAL'));
