# Despliegue de PULSO

Todo corre con Docker en un único servidor:

| Servicio  | Qué es                                                                 |
|-----------|------------------------------------------------------------------------|
| `db`      | PostgreSQL 17 (datos en el volumen `db-data`)                          |
| `backend` | Spring Boot (puerto 8090 dentro de Docker, no se abre fuera)          |
| `web`     | Caddy: sirve la web de Angular, reenvía `/api` al backend y pone HTTPS |
| `backup`  | Copia diaria de la base de datos en `deploy/backups/`                  |

## 1. Lo que necesitas

- Un servidor Linux con Docker y los puertos 80 y 443 abiertos (en Google Cloud: una VM con
  «Permitir tráfico HTTP/HTTPS»). Con 2 GB de RAM y 2 GB de swap basta.
- Un dominio que apunte a su IP. Sin dominio propio sirve `IP-CON-GUIONES.sslip.io`
  (por ejemplo `34-175-1-2.sslip.io`), que ya resuelve a esa IP.

## 2. Primer despliegue

```bash
mkdir pulso && cd pulso
git clone https://github.com/ArnauDAW/pulso-backend.git
git clone https://github.com/ArnauDAW/pulso-frontend.git

cd pulso-backend/deploy
cp .env.example .env
nano .env                         # dominio, contraseña de la base de datos y secreto JWT
docker compose up -d --build      # la primera vez tarda unos minutos
docker compose logs -f backend    # espera a "Started PulsoBackendApplication"
```

Flyway crea las tablas en el primer arranque.

### Correo para confirmar las cuentas

Quien se registra no entra hasta confirmar su correo con un código. Para que el código llegue por
correo, rellena en `.env` las variables `PULSO_MAIL_*`. Con Gmail:

1. En la cuenta de Google que enviará los correos, activa la verificación en dos pasos.
2. Crea una contraseña de aplicación en https://myaccount.google.com/apppasswords (16 letras).
3. En `.env`: `PULSO_MAIL_HOST=smtp.gmail.com`, `PULSO_MAIL_PORT=587`,
   `PULSO_MAIL_USERNAME=` la dirección y `PULSO_MAIL_PASSWORD=` la contraseña de aplicación.
4. `docker compose up -d` para aplicar el cambio.

Google Cloud bloquea el puerto 25, así que usa el 587. Sin estas variables la web enseña el código
en pantalla (como en local), y cualquiera podría registrarse con un correo inventado.

## 3. Datos de demostración

Con el backend arrancado una vez:

```bash
# (opcional) regenerar los datos con la fecha de hoy: las reservas futuras salen desde ese día
docker run --rm -v "$PWD/..":/app -w /app node:24-alpine node datos-demo/generar-datos.js

docker compose exec -T db psql -q -U pulso -d pulso_db < ../datos-demo/datos-demo.sql
docker compose restart backend
```

**Después, cambia la contraseña del administrador** desde el panel (Mi cuenta): la de prueba está en
el README, que es público.

## 4. Actualizar a una nueva versión

```bash
cd ~/pulso/pulso-backend && git pull
cd ../pulso-frontend && git pull
cd ../pulso-backend/deploy && docker compose up -d --build
```

## 5. Copias de seguridad

Se hacen solas cada noche a las 03:30 (`deploy/backups/db-AAAA-MM-DD.sql.gz`, 14 días).
Copia manual y restauración:

```bash
docker compose exec -T db pg_dump -U pulso --no-owner --no-acl pulso_db | gzip > backups/manual-$(date +%F-%H%M).sql.gz

docker compose stop backend
docker compose exec db dropdb -U pulso pulso_db && docker compose exec db createdb -U pulso pulso_db
gunzip -c backups/db-AAAA-MM-DD.sql.gz | docker compose exec -T db psql -q -U pulso -d pulso_db
docker compose start backend
```

## 6. Vigilancia

`https://TU_DOMINIO/api/health` responde `{"status":"ok"}` si el backend y la base de datos funcionan.
Errores: `docker compose logs --since 24h backend | grep -E "ERROR|WARN"`.
