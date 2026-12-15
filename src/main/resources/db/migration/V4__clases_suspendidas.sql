-- Reservas canceladas porque el gimnasio suspendió la sesión (día cerrado u horas suspendidas).
-- No gastan clase del plan del socio.
ALTER TABLE appointments ADD COLUMN cancelled_by_gym boolean NOT NULL DEFAULT false;
