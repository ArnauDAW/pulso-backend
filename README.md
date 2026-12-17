# PULSO: backend

API de **PULSO**, la app de un gimnasio (proyecto de clase). Los socios reservan plaza en las clases
dirigidas y, como en una app de registro de entrenos, apuntan sus rutinas y cada serie que hacen.
La pieza central es un **recomendador de rutinas explicable**: propone cambios en las rutinas activas
(subir peso, cambiar un ejercicio estancado o que carga una lesión…) y rutinas nuevas según la altura,
el peso, el perfil del socio, las rutinas que ya tiene y lo que les funcionó a socios parecidos.

El frontend Angular está en la carpeta hermana `../frontend`.

## Stack

Spring Boot 4.1.1 · Java 21 · PostgreSQL · Flyway · Spring Data JPA · Spring Security con JWT.

## Puesta en marcha

1. Crea la base de datos:
   ```bash
   psql -U postgres -c "CREATE DATABASE pulso_db"
   ```
2. Copia `application-local.properties.example` como `application-local.properties` (está en `.gitignore`):
   pon la contraseña de PostgreSQL y un `PULSO_JWT_SECRET` propio (Base64, mínimo 32 bytes,
   por ejemplo con `openssl rand -base64 48`).
3. Arranca la API en **http://localhost:8090**. Flyway crea las tablas (`V1__esquema_pulso.sql`, `V2__cuotas.sql`, `V3__cancelacion_tardia.sql`, `V4__clases_suspendidas.sql`, `V5__reservas.sql`, `V6__rutinas.sql`, `V7__acceso_por_correo.sql`, `V8__encuesta_inicial.sql`, `V9__negocio.sql`, `V10__tipo_de_clase_libre.sql`, `V11__formato_de_clase.sql`, `V12__clase_particular.sql`, `V13__grupos_de_entreno.sql` y `V14__lista_de_espera.sql`):
   ```bash
   ./mvnw spring-boot:run
   ```
4. Carga los datos de demostración, con la API ya arrancada una vez:
   ```bash
   node datos-demo/generar-datos.js            # fecha de referencia: hoy
   node datos-demo/generar-datos.js 2026-12-15 # o una fecha concreta
   psql -U postgres -d pulso_db -f datos-demo/datos-demo.sql
   ```
   El generador es determinista (semilla fija). Crea 320 socios en 6 perfiles de comportamiento,
   17 clases, 53 sesiones semanales, unos 6 meses de reservas, asistencias y valoraciones, y (en
   `entrenos.js`) 45 ejercicios, 10 rutinas del gimnasio, ~280 rutinas de socios y ~3.000 entrenos
   con ~57.000 series de las últimas 10 semanas. Cada tipo de socio progresa y es constante de forma
   distinta con cada rutina: es el patrón que tiene que descubrir la parte colaborativa. Las reservas futuras salen a partir de
   la fecha de referencia: **regenera los datos el mismo día de la demo**.
   También rellena el panel «Actividad» con las últimas 3 semanas (reservas, cancelaciones, asistencias,
   valoraciones, cuotas y entrenos), con los mismos textos que guarda el servidor.
   Y crea dos grupos de entreno que empiezan ese día: «Madrugadores HIIT» (lunes y viernes, 1 mes) y
   «Halterofilia de tarde» (martes y jueves, hasta fin de mes, con Carlos de socio fijo). Respetan el aforo y los
   festivos; las sesiones de la primera semana ya tienen respuestas y hay alguien que paga por clase en una sesión.

Tests: `./mvnw test`. `RoutineRecommenderTests` cubre el algoritmo.

### Cuentas de prueba

Se entra con el **correo** y la contraseña (el teléfono es solo un dato de contacto opcional).

| Correo | Contraseña | Quién | Para enseñar |
|---|---|---|---|
| admin@admin.com | `Hola2003!$` | Admin PULSO | Panel de administración: reservas, socios, clases, rutinas y recomendador, finanzas |
| arnau@gmail.com | `Hola2003!$` | Arnau Prueba (socio) | 10 semanas de Torso / Pierna: **subir peso** en press de banca, un ejercicio **estancado**, rutinas nuevas, historial y reservas |
| carlos@pulso.demo | `Demo1234` | Carlos Demo | **Lesión de rodilla** con sentadillas en su rutina: propone cambiarlas por prensa |
| nuria@pulso.demo | `Demo1234` | Nuria Nueva | Recién llegada, quiere adelgazar, **IMC 33** y sin rutinas: «Adelgazar sin impacto» primero |
| pedro@pulso.demo | `Demo1234` | Pedro Sinperfil | Sin perfil: la app le pide rellenarlo antes de recomendar |

El resto de socios inventados tienen correos `nombre.apellido.ID@pulso.demo` y la contraseña `Demo1234`.
Todas son cuentas de datos inventados, solo para la base local.

**Correos y códigos.** Quien se registra en la web no puede entrar hasta confirmar su correo con un código
de 6 cifras (caduca en 10 minutos, 5 intentos); lo mismo para activar una cuenta de recepción o recuperar
la contraseña. Con un servidor SMTP configurado (`PULSO_MAIL_HOST`, ver [deploy/DESPLIEGUE.md](deploy/DESPLIEGUE.md))
el código llega por correo. Sin él, como en la base local, se muestra en pantalla (`demoCode`).

## Producción

Con Docker en un servidor (base de datos, backend, web con HTTPS y copias diarias): [deploy/DESPLIEGUE.md](deploy/DESPLIEGUE.md).

## Entrenamiento (rutinas y entrenos)

Paquete `com.pulso.training`. Funciona como una app de registro de entrenos:

- **Biblioteca de ejercicios** (`exercises`): 45 ejercicios con grupo muscular, material, tipo
  (compuesto o aislamiento), nivel, impacto y zonas que cargan.
- **Rutinas** (`routines` + `routine_exercises`): las del gimnasio son plantillas (`user_id` nulo) que
  gestiona el admin; el socio puede copiarlas (`template_id` apunta a la original) o crear las suyas.
  Cada ejercicio lleva series, rango de repeticiones, descanso y peso objetivo. Se pueden archivar.
- **Entrenos** (`workouts` + `workout_sets`): cada serie hecha con su peso y repeticiones. Con ellas se
  calculan el volumen (peso × repeticiones), los récords (1RM estimado con la fórmula de Epley:
  `peso · (1 + reps / 30)`), la racha de semanas y las series por músculo.
- **Perfil deportivo** (`sport_profiles`): objetivo, nivel, días, lesiones, **altura y peso** (IMC).

## El recomendador de rutinas

Código: `com.pulso.training.engine.RoutineRecommender`, que no depende de Spring ni de la base de datos
(`RoutineRecommenderTests` lo prueba). `TrainingRecommendationService` le pasa los datos y aplica las
sugerencias. Hace dos cosas:

### 1. Cambios en las rutinas activas del socio

Reglas explicables sobre su historial de series. Cada sugerencia trae sus motivos y se puede
**aplicar** (cambia la rutina) o **descartar**; durante 30 días no vuelve a salir (`routine_suggestion_feedback`).

| Prioridad | Sugerencia | Cuándo |
|---|---|---|
| 100 | Cambiar ejercicio | Carga una zona que el socio marcó como lesionada → otro del mismo músculo que no la cargue |
| 90 | Cambiar ejercicio | IMC ≥ 30 y ejercicio de impacto alto → alternativa de menor impacto |
| 80 | Subir peso | Las 2 últimas sesiones llegó al tope del rango en todas las series → +5 kg (compuestos de pierna) o +2,5 kg |
| 70 | Bajar peso | Las 2 últimas sesiones no llegó al mínimo en la mayoría de series → −10 % |
| 60 | Cambiar ejercicio | Estancamiento: el mejor 1RM de las 3 últimas sesiones no supera en un 1 % al de las 3 anteriores → variante del mismo músculo, mejor con otro material |
| 50 | Añadir ejercicio | A sus rutinas les falta pierna, tirón o empuje; el empuje dobla al tirón; o quiere perder peso y no hace cardio |
| 40 | Ajustar repeticiones | Un compuesto está fuera del rango de su objetivo (ganar músculo 6–12, resistencia 12–20, resto 10–15) |

Como mucho `maxPerCategory` sugerencias por rutina, y no se proponen dos veces la misma alternativa.

### 2. Rutinas nuevas (híbrido contenido + colaborativo)

Para cada plantilla del gimnasio que el socio no tiene activa:

**Contenido** (0–1): `0,30·objetivo + 0,20·nivel + 0,15·días + 0,15·cuerpo + 0,20·complemento`.
- *Objetivo*: igual 1, relacionado 0,5 (perder peso ~ resistencia, flexibilidad ~ bienestar).
- *Nivel*: el suyo 1, uno menos 0,6, uno más 0,3.
- *Días*: 1 si caben en sus días disponibles; −0,35 por cada día de más.
- *Cuerpo (IMC = peso / altura²)*: < 18,5 favorece ganar músculo; 25–30 favorece perder peso y
  resistencia con poco impacto; ≥ 30 premia la proporción de ejercicios de impacto bajo.
- *Complemento*: `0,6·series en zonas que apenas entrena + 0,4·(1 − Jaccard con sus ejercicios)`.
- Lesiones: se multiplica por `1 − 0,8·(fracción de ejercicios que cargan la zona)` y se avisa.

**Colaborativo**: socios parecidos (k vecinos con similitud ≥ 0,5), con
`sim = 0,4·objetivo + 0,2·nivel + 0,25·IMC + 0,15·días` (si ya tiene plantillas, `0,7·sim + 0,3·Jaccard`
de plantillas en común). Para cada vecino que ha hecho al menos `minCommon` entrenos con la plantilla:
`éxito = 0,5·constancia + 0,5·progreso`, con constancia = entrenos por semana / días de la rutina y
progreso = ganancia del 1RM estimado / 15 %. La nota es la media ponderada por similitud (hacen falta 2 vecinos).

**Mezcla**: `puntuación = α·contenido + (1 − α)·colaborativo`, con
`α(n) = 1 − (1 − α_base)·min(1, n / n₀)` y *n* = entrenos registrados del socio: sin historial manda su
perfil; con historial pesa más lo que les funcionó a los parecidos. **Diversidad**: como mucho
`maxPerCategory` rutinas del mismo objetivo.

### Métricas y panel

El admin ve rutinas activas, entrenos por semana, sugerencias aplicadas y descartadas por tipo, y la
constancia y fuerza ganada de los socios con cada plantilla. Puede cambiar los parámetros, gestionar las
plantillas y ver **«¿Qué vería este socio?»** con el desglose perfil / socios parecidos, más un simulador
que cambia α base solo para ese socio y marca con ↑/↓ cómo se mueve cada rutina.

## Endpoints principales

| Método | Ruta | Quién |
|---|---|---|
| POST | `/api/auth/register`, `/api/auth/confirm-email` | público: alta (envía un código al correo, sin sesión) y confirmación del correo con ese código (devuelve la sesión) |
| POST | `/api/auth/login` | público: entrada con correo y contraseña; `428` si el socio aún no ha confirmado su correo |
| POST | `/api/auth/verification/request`, `/api/auth/activate` | público: pedir un código al correo y crear la contraseña (activar cuenta de recepción o recuperar acceso) |
| PATCH | `/api/account/profile`, `/api/account/password` | socio: nombre, correo y teléfono; contraseña |
| GET | `/api/classes` | público: catálogo de clases (crear y editar: solo admin). Cada clase tiene `format` (`GRUPAL`, `REDUCIDO` hasta 8, `PERSONAL` 1–2 personas) y un tipo de la lista o escrito por el admin (`categoryName`) |
| GET | `/api/business` | público: configuración del negocio (nombre, tipo, color, logo, cómo se llaman las clases y los socios, contacto y módulos activos). Solo lectura: se cambia en la tabla `business_settings` (lo gestiona quien mantiene la plataforma). |
| GET | `/api/memberships/plans` | público: tarifas (prueba gratuita, Bono 4, Bono 8, Ilimitado) |
| GET | `/api/memberships/me` | socio: su plan, clases usadas este mes y sus cuotas |
| GET | `/api/schedule/classes`, `/api/schedule/sessions?from&to` | público: horario y sesiones con plazas |
| POST | `/api/bookings` | socio: reservar |
| GET | `/api/bookings/private/activities`, `/api/bookings/private/free?classId=&date=` | público: actividades que se pueden pedir como clase particular (con sus monitores) y horas libres de un día: el gimnasio abre, no está suspendido y algún monitor de esa actividad no da otra clase ni otra particular (cada 30 min, con 2 h de antelación, hasta 21 días) |
| POST | `/api/bookings/private` | socio: reservar una clase particular a la carta (`classId`, `startTime`, `notes`). Se guarda sin sesión del horario (`private_session`, `coach`); no se cambia de hora, se cancela y se pide otra |
| POST | `/api/bookings/admin/private` | admin: clase particular apuntada en recepción para un socio (mismo cuerpo que `/api/bookings/admin`). Comprueba igual que el socio que la hora siga libre; el socio puede estar pendiente de activar |
| PATCH | `/api/bookings/{id}/rating` | socio: valorar una clase hecha |
| PATCH | `/api/bookings/{id}/attendance` | socio: responder a una sesión de su grupo (`{"going": true\|false}`). «No voy» libera la plaza con la regla de las 2 horas; «Al final voy» la recupera si sigue habiendo sitio |
| GET | `/api/exercises`, `/api/routines/templates` | público: biblioteca de ejercicios y rutinas del gimnasio |
| GET/POST | `/api/routines` | socio: sus rutinas / crear una |
| PUT/DELETE | `/api/routines/{id}` | socio: editar o borrar una rutina suya |
| PATCH | `/api/routines/{id}/active` | socio: archivar o reactivar |
| POST | `/api/routines/from-template/{id}?recommended=false&adapt=true` | socio: copiar una rutina del gimnasio (con `adapt`, ya adaptada a su tipo de cliente) |
| GET | `/api/workouts/exercises` | socio: lo que ha hecho en cada ejercicio (sesiones, series, mejor serie, 1RM y última vez) |
| GET/POST | `/api/workouts` | socio: historial / registrar un entreno (devuelve los récords batidos) |
| GET | `/api/workouts/week?start=` | socio: registro de una semana (días, totales frente a la anterior, músculos trabajados, récords y objetivo de días) |
| GET | `/api/workouts/progress?exerciseId=` | socio: 1RM estimado, mejor serie y volumen de un ejercicio en cada entreno |
| GET | `/api/workouts/stats`, `/api/workouts/last-sets` | socio: volumen, racha, récords / series de la última vez |
| GET | `/api/training/recommendations?limit=4` | socio: ajustes de sus rutinas y rutinas nuevas |
| POST | `/api/training/suggestions/apply`, `/dismiss` | socio: aplicar o descartar una sugerencia (`{ key }`) |
| GET/PUT | `/api/profile/sport` | socio: perfil deportivo (con altura y peso) |
| POST/PUT/DELETE | `/api/admin/routines/templates` | admin: rutinas del gimnasio |
| GET/POST | `/api/admin/groups` | admin: grupos de entreno (mismos socios en las mismas sesiones cada semana, máx. 92 días). Al crear se reserva la plaza de cada socio en cada sesión del periodo; las que no caben se saltan y se cuentan (`created`, `skipped`) |
| POST | `/api/admin/groups/{id}/extend` · `/members` · `/guests` | admin: ampliar el periodo, añadir un socio fijo o apuntar a alguien a una sola sesión (`{userId, startTime}`, quien paga por clase) |
| DELETE · POST | `/api/admin/groups/{id}/members/{userId}` · `/api/admin/groups/{id}/end` | admin: sacar a un socio o terminar el grupo; sus plazas futuras se liberan sin gastar clase |
| POST · DELETE | `/api/waitlist` · `/api/waitlist/{id}` | socio: apuntarse a la lista de espera de una sesión completa (`{classId, startTime}`; solo con más de 2 h de margen, si su plan le deja reservar y no tiene otra clase a esa hora) o salir. Devuelve su puesto |
| GET | `/api/waitlist/my` · `/api/admin/waitlist` | socio: sus esperas con el puesto en cada cola / admin: todas las colas de sesiones futuras. Si alguien cancela, dice «No voy» o cambia de hora con más de 2 h, la plaza pasa sola al primero de la cola que pueda reservarla (actividad `WAITLIST_PROMOTED`; quien no puede sale de la lista, `WAITLIST_SKIPPED`) |
| GET | `/api/admin/recommender/metrics?days=30` | admin |
| PUT | `/api/admin/recommender/settings` | admin |
| GET | `/api/admin/recommender/users/{id}?alphaBase=0.3` | admin: explicar a un socio (`alphaBase` opcional: simulación) |
| POST | `/api/admin/recommender/users/{id}/suggestions/apply`, `/dismiss` | admin: aplicar o descartar en la rutina del socio un cambio propuesto (`{ key }`) |
| POST | `/api/admin/recommender/users/{id}/routines/from-template/{templateId}?recommended=true` | admin: ponerle al socio una rutina del gimnasio, adaptada a su perfil |
| PATCH | `/api/admin/recommender/users/{id}/routines/{routineId}/active` | admin: quitar o volver a poner una rutina del socio (`{ active }`) |
| POST/PUT/DELETE | `/api/admin/schedule/slots` | admin: sesiones semanales (el aforo máximo depende del formato de la clase) |
| GET | `/api/admin/schedule/occupancy?weeks=4` | admin: ocupación media de cada sesión semanal |
| GET | `/api/admin/memberships?month=AAAA-MM` | admin: cuotas del mes (cobradas y pendientes) |
| GET | `/api/admin/memberships/fees?from=AAAA-MM&to=AAAA-MM` | admin: cuotas cobradas (finanzas) |
| POST/DELETE | `/api/admin/memberships/fees` | admin: cobrar o anular una cuota |
| PUT | `/api/admin/memberships/{id}/plan` | admin: cambiar el plan de un socio |

## Planes y cuotas

En PULSO no se paga cada clase: cada socio tiene un **plan** con su cuota mensual.
La **prueba gratuita** (2 clases en total) es el plan de quien se registra en la web; el **Bono 4** y el
**Bono 8** incluyen 4 u 8 clases al mes, y el **Ilimitado**, todas. Al reservar desde la web se comprueba
que le quedan clases (las faltas también cuentan); en recepción el admin puede reservar igualmente.
Las finanzas suman las cuotas cobradas (domiciliación, tarjeta o efectivo) por fecha de cobro.

**Cancelación tardía.** El socio puede cancelar gratis hasta 2 horas antes de la clase. Si cancela
después, la plaza se libera igualmente, pero la reserva queda marcada como cancelación tardía
(`late_cancellation`) y gasta una clase de su plan. Las cancelaciones desde recepción nunca son tardías.

**Clases suspendidas.** Al añadir días cerrados u horas suspendidas desde «Apertura», las reservas
confirmadas de esas sesiones que aún no han empezado se cancelan solas (`cancelled_by_gym`), no gastan
clase del plan y quedan en la actividad (`BOOKING_SUSPENDED`). La respuesta dice cuántas se cancelaron.
Una reserva solo puede estar confirmada, cancelada, asistida o como falta (no hay reservas pendientes de pago).

## Origen

PULSO reutiliza la base técnica de otro proyecto propio (reservas, autenticación, horario de
apertura, finanzas y actividad). Se quitaron pagos online, notificaciones por mensajería, galería,
fidelidad, lista de espera, penalizaciones, el estado «pendiente de pago», el vocabulario de «citas» (ahora todo es `booking`: paquete, tabla `bookings` y `/api/bookings`), el precio por servicio y el cobro de cada reserva, y se
añadieron las clases con sesiones y aforo, los planes con cuota mensual, el perfil deportivo, las
valoraciones, las rutinas con registro de entrenos y el recomendador de rutinas. (Hubo una primera
versión que recomendaba clases; se sustituyó por la de rutinas en `V6__rutinas.sql`.)
