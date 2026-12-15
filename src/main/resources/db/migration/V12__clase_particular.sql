-- Clases particulares a la carta: el socio elige actividad, día y hora libre del monitor.
-- No pertenecen a ninguna sesión del horario semanal (slot_id vacío), así que se guarda aquí
-- que es particular y con qué monitor.
ALTER TABLE bookings ADD COLUMN private_session BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE bookings ADD COLUMN coach VARCHAR(80);
