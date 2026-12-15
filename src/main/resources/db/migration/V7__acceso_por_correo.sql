-- PULSO pasa a identificar a los socios por su correo electrónico en vez de por el teléfono.
-- El correo es obligatorio y único (en minúsculas); el teléfono queda como dato de contacto opcional.

UPDATE users SET email = 'socio' || id || '@pulso.local' WHERE email IS NULL OR email = '';
UPDATE users SET email = lower(trim(email));

ALTER TABLE users ALTER COLUMN email SET NOT NULL;
ALTER TABLE users ALTER COLUMN phone DROP NOT NULL;
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_phone_key;
ALTER TABLE users RENAME COLUMN phone_verified TO email_verified;

-- Los códigos (activar la cuenta o recuperar la contraseña) se piden ahora con el correo.
DELETE FROM phone_verifications;
ALTER TABLE phone_verifications RENAME TO email_verifications;
ALTER TABLE email_verifications RENAME COLUMN phone TO email;
ALTER TABLE email_verifications ALTER COLUMN email TYPE varchar(150);
ALTER INDEX idx_phone_verifications_phone RENAME TO idx_email_verifications_email;
