# PULSO: backend

API de PULSO, app de gimnasio (proyecto de clase): reservas de clases, rutinas con registro de entrenos y un recomendador de rutinas explicable.
El frontend Angular está en `../frontend`. El README explica el algoritmo, la puesta en marcha y las cuentas demo.

## Cómo trabajar en este proyecto

- Responde en español. Los textos para el usuario final y los comentarios del código también van en español.
- Pregunta antes de hacer commit o push.
- Nunca subas secretos: `application-local.properties` está en `.gitignore`.
- Puerto 8090 y base `pulso_db`. Los puertos 8080/4200 son de otro proyecto: no los uses ni los pares.

## Comandos

```bash
./mvnw spring-boot:run   # API en http://localhost:8090
./mvnw test
node datos-demo/generar-datos.js && psql -U postgres -d pulso_db -f datos-demo/datos-demo.sql
```

## Mapa

- `training/`: ejercicios, rutinas (plantillas del gimnasio y del socio), entrenos y `TrainingController`.
- `training/engine/RoutineRecommender`: algoritmo puro (sin Spring). Tests en `RoutineRecommenderTests`.
- `training/TrainingRecommendationService`: prepara datos, aplica/descarta sugerencias y métricas del admin.
- `recommendation/`: perfil deportivo (`SportProfile`, con altura y peso) y parámetros del recomendador.
- `training/engine/ClientProfiler`: tipo de cliente según la encuesta (edad, IMC, experiencia…) y adaptación de cada rutina a su pauta. Tests en `ClientProfilerTests`.
- `business/`: configuración del negocio (marca blanca: nombre, color, términos, módulos), una sola fila. Solo lectura desde la API: la cambia quien mantiene la plataforma en la tabla `business_settings`.
- `booking/service/PrivateSessionService`: clases particulares a la carta (horas libres según apertura, suspensiones y agenda del monitor). Son reservas con `slot` nulo, `privateSession=true` y `coach`.
- `fitness/`: enums comunes (objetivo, nivel, zonas, `ClassFormat`). `gymclass/`: catálogo de clases (tipo libre en `category_label`, formato en grupo / reducido / personal). `schedule/`: sesiones semanales (ClassSlot).
- `membership/`: planes (MembershipPlan), cuotas mensuales y límite de clases al reservar.
- Flyway: `V1__esquema_pulso.sql` a `V14__lista_de_espera.sql`. La lista de espera vive en el paquete `waitlist`: `WaitlistService.promoteNext` tampoco es `@Transactional` (se llama después de que la cancelación se haya guardado; un socio que no puede reservar no deshace la cancelación, sale de la lista y se prueba con el siguiente). `BookingController` la llama al cancelar, al decir «No voy» y al cambiar de hora. Los grupos de entreno viven en el paquete `group` (`TrainingGroupService`: el bucle que reserva las plazas no es `@Transactional` a propósito, cada reserva va en su transacción y una sesión llena solo se salta). Cualquier `@EntityGraph` de `Booking` debe incluir `group`, o la lectura fuera de la transacción falla. Las columnas SMALLINT necesitan `@JdbcTypeCode(SqlTypes.SMALLINT)`. Se entra con el correo (sujeto del JWT); el teléfono es opcional. Los socios no entran hasta confirmar el correo (`emailVerified`; el login responde 428): el alta en la web envía un código (`EmailVerificationService` + `VerificationMailer`) y la sesión se abre en `/api/auth/confirm-email`. Sin `PULSO_MAIL_HOST` el código se devuelve en `demoCode` y la web lo enseña. No editar migraciones ya aplicadas: añadir una nueva.
