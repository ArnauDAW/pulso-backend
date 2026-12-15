-- Vocabulario de gimnasio: las «citas» (appointments) del proyecto base pasan a ser «reservas» (bookings).

ALTER TABLE appointments RENAME TO bookings;
ALTER TABLE activity_events RENAME COLUMN appointment_id TO booking_id;

-- Restricciones, índices y secuencia con el nombre nuevo
DO $$
DECLARE
    r record;
    seq text;
BEGIN
    FOR r IN
        SELECT conrelid::regclass::text AS tbl, conname
        FROM pg_constraint
        WHERE conname LIKE '%appointment%' AND conrelid IN ('bookings'::regclass, 'activity_events'::regclass)
    LOOP
        EXECUTE format('ALTER TABLE %I RENAME CONSTRAINT %I TO %I',
                       r.tbl, r.conname, replace(r.conname, 'appointment', 'booking'));
    END LOOP;

    FOR r IN
        SELECT indexname FROM pg_indexes
        WHERE schemaname = current_schema() AND indexname LIKE '%appointment%'
    LOOP
        EXECUTE format('ALTER INDEX %I RENAME TO %I', r.indexname, replace(r.indexname, 'appointment', 'booking'));
    END LOOP;

    seq := pg_get_serial_sequence('bookings', 'id');
    IF seq IS NOT NULL AND seq LIKE '%appointment%' THEN
        EXECUTE format('ALTER SEQUENCE %s RENAME TO %I', seq,
                       replace(split_part(seq, '.', 2), 'appointment', 'booking'));
    END IF;
END $$;

-- Tipos de evento de la actividad
UPDATE activity_events
SET event_type = 'BOOKING_' || substr(event_type, length('APPOINTMENT_') + 1)
WHERE event_type LIKE 'APPOINTMENT\_%';
