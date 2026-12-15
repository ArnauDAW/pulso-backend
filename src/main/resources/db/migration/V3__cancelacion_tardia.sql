-- Cancelación tardía y limpieza de valores que venían del proyecto base.

-- Ya no hay reservas «pendientes de pago» ni altas por WhatsApp.
ALTER TABLE appointments DROP CONSTRAINT appointments_status_check;
ALTER TABLE appointments ADD CONSTRAINT appointments_status_check
    CHECK (status IN ('CONFIRMED', 'CANCELLED', 'COMPLETED', 'NO_SHOW'));

ALTER TABLE users DROP CONSTRAINT users_registration_source_check;
ALTER TABLE users ADD CONSTRAINT users_registration_source_check
    CHECK (registration_source IN ('WEB', 'IN_PERSON'));

-- Cancelada por el socio con menos de 2 horas de antelación: la plaza se libera,
-- pero la clase cuenta en su plan.
ALTER TABLE appointments ADD COLUMN late_cancellation boolean NOT NULL DEFAULT false;
