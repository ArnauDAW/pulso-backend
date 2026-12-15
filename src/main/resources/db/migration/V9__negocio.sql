-- Configuración del negocio («marca blanca»): una sola fila que edita el administrador.
-- Con ella la misma aplicación sirve para un gimnasio, un box de CrossFit, un estudio de yoga…
-- sin tocar el código: nombre, tipo de centro, colores, cómo se llaman las clases y los socios,
-- datos de contacto y qué módulos se ven.
CREATE TABLE business_settings (
    id                 SMALLINT     PRIMARY KEY CHECK (id = 1),
    name               VARCHAR(60)  NOT NULL,
    business_type      VARCHAR(20)  NOT NULL,
    tagline            VARCHAR(160) NOT NULL,
    primary_color      VARCHAR(7)   NOT NULL CHECK (primary_color ~ '^#[0-9a-fA-F]{6}$'),
    logo_url           VARCHAR(500),
    class_term         VARCHAR(30)  NOT NULL,
    class_term_plural  VARCHAR(30)  NOT NULL,
    member_term        VARCHAR(30)  NOT NULL,
    member_term_plural VARCHAR(30)  NOT NULL,
    street             VARCHAR(120),
    city               VARCHAR(60),
    postal_code        VARCHAR(10),
    phone              VARCHAR(30),
    email              VARCHAR(120),
    instagram_url      VARCHAR(300),
    module_classes     BOOLEAN      NOT NULL DEFAULT TRUE,
    module_training    BOOLEAN      NOT NULL DEFAULT TRUE,
    module_fees        BOOLEAN      NOT NULL DEFAULT TRUE,
    updated_at         TIMESTAMP    NOT NULL DEFAULT now()
);

-- Valores de la demo (los que antes estaban fijos en el frontend)
INSERT INTO business_settings (id, name, business_type, tagline, primary_color, class_term, class_term_plural,
                               member_term, member_term_plural, street, city, postal_code, phone, email)
VALUES (1, 'PULSO', 'GIMNASIO', 'Reserva tus clases y apunta tus rutinas en la misma app.', '#ff5a36',
        'Clase', 'Clases', 'Socio', 'Socios', 'Calle del Ritmo, 12', 'València', '46000', '+34 600 000 000',
        'hola@pulso.test');
