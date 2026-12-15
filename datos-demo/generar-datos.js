#!/usr/bin/env node
/**
 * Generador de datos de demo de PULSO.
 *
 * Escribe datos-demo.sql con socios inventados, su perfil deportivo y unos seis
 * meses de reservas y valoraciones, para que el recomendador tenga con qué trabajar.
 * Usa una semilla fija: con la misma fecha de referencia sale siempre lo mismo.
 *
 *   node generar-datos.js                 (fecha de referencia: hoy)
 *   node generar-datos.js 2026-12-15      (fecha de referencia fija)
 *
 * Después se carga con:
 *   psql -U postgres -d pulso_db -f datos-demo.sql
 *
 * Las cuentas admin@admin.com y arnau@gmail.com usan la contraseña de prueba del README; el resto, la de demo.
 */
const fs = require('fs');
const path = require('path');

// Hash BCrypt de la contraseña de demo (solo para datos inventados en local)
const DEMO_PASSWORD_HASH = '$2a$10$WzzvRQRcUoUkGuvB4f1b3egu.zBEgwjpqtd6wmO112cYziKbKibzG';
// Hash BCrypt de la contraseña de las dos cuentas de prueba principales (admin y Arnau, ver README)
const MAIN_PASSWORD_HASH = '$2a$10$mv4pEP1GQYfk/qJ3pjv51eqv2NGiRj3exTKuMqfDZolGysweMZ.Tm';

// ---------------------------------------------------------------------------
// Aleatoriedad reproducible (mulberry32)
// ---------------------------------------------------------------------------
const SEED = 20261215;
function mulberry32(a) {
  return function () {
    a |= 0;
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
const rnd = mulberry32(SEED);
const pick = (arr) => arr[Math.floor(rnd() * arr.length)];
const chance = (p) => rnd() < p;
const randInt = (a, b) => a + Math.floor(rnd() * (b - a + 1));
/** Elige un valor de [[valor, peso], ...] con probabilidad proporcional al peso. */
function weightedPick(entries) {
  const total = entries.reduce((s, [, w]) => s + w, 0);
  let r = rnd() * total;
  for (const [v, w] of entries) {
    if ((r -= w) <= 0) return v;
  }
  return entries[entries.length - 1][0];
}
/** Ruido aproximadamente normal (media 0). */
const gauss = () => (rnd() + rnd() + rnd() + rnd() - 2) * 1.2;

// ---------------------------------------------------------------------------
// Fechas
// ---------------------------------------------------------------------------
const refArg = process.argv[2];
const REF = refArg ? new Date(refArg + 'T00:00:00') : new Date(new Date().toDateString());
const HISTORY_DAYS = 182; // ~6 meses de historial
const FUTURE_DAYS = 10; // reservas ya hechas para los próximos días
const pad = (n) => String(n).padStart(2, '0');
const ymd = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const ts = (d) => `${ymd(d)} ${pad(d.getHours())}:${pad(d.getMinutes())}:00`;
const addDays = (d, n) => {
  const x = new Date(d);
  x.setDate(x.getDate() + n);
  return x;
};
const isoDow = (d) => ((d.getDay() + 6) % 7) + 1; // 1 = lunes
// Momento que separa pasado (cerradas) y futuro (confirmadas)
const NOW = refArg ? new Date(REF.getTime() + 8 * 3600000) : new Date();

// ---------------------------------------------------------------------------
// Catálogo de clases
// ---------------------------------------------------------------------------
// [id, nombre, categoría, intensidad, nivel, objetivos, impacto, zonas, precio, minutos, descripción]
const CLASSES = [
  [1, 'Fuerza Total', 'FUERZA', 4, 'INTERMEDIO', ['GANAR_MUSCULO'], 'MEDIO', ['ESPALDA', 'HOMBRO'], 60, 'Circuito de fuerza con barras, mancuernas y kettlebells para todo el cuerpo.'],
  [2, 'Fuerza Iniciación', 'FUERZA', 2, 'PRINCIPIANTE', ['GANAR_MUSCULO', 'BIENESTAR'], 'BAJO', ['ESPALDA'], 45, 'Aprende la técnica de los ejercicios básicos con cargas ligeras.'],
  [3, 'Powerlifting Técnico', 'FUERZA', 5, 'AVANZADO', ['GANAR_MUSCULO'], 'MEDIO', ['ESPALDA', 'RODILLA', 'HOMBRO'], 60, 'Sentadilla, press banca y peso muerto con progresión de cargas.'],
  [4, 'HIIT Express', 'HIIT', 5, 'INTERMEDIO', ['PERDER_PESO', 'RESISTENCIA'], 'ALTO', ['RODILLA', 'TOBILLO'], 30, 'Intervalos de alta intensidad en 30 minutos. Sudor garantizado.'],
  [5, 'Cross Funcional', 'HIIT', 5, 'AVANZADO', ['GANAR_MUSCULO', 'RESISTENCIA'], 'ALTO', ['HOMBRO', 'RODILLA', 'MUNECA'], 60, 'Entrenamiento funcional variado: levantamientos, gimnásticos y metcons.'],
  [6, 'Ciclo Indoor', 'CICLO', 4, 'INTERMEDIO', ['PERDER_PESO', 'RESISTENCIA'], 'BAJO', ['RODILLA'], 45, 'Sesión de bici con música y cambios de ritmo.'],
  [7, 'Ciclo Suave', 'CICLO', 2, 'PRINCIPIANTE', ['BIENESTAR', 'PERDER_PESO'], 'BAJO', ['RODILLA'], 45, 'Bici a ritmo cómodo, ideal para empezar o recuperar.'],
  [8, 'Cardio Step', 'CARDIO', 3, 'PRINCIPIANTE', ['PERDER_PESO'], 'MEDIO', ['TOBILLO', 'RODILLA'], 45, 'Coreografías sencillas sobre el step para quemar calorías.'],
  [9, 'Yoga Vinyasa', 'YOGA', 3, 'INTERMEDIO', ['FLEXIBILIDAD', 'BIENESTAR'], 'BAJO', ['MUNECA', 'HOMBRO'], 60, 'Secuencias dinámicas unidas a la respiración.'],
  [10, 'Yoga Suave', 'YOGA', 1, 'PRINCIPIANTE', ['FLEXIBILIDAD', 'BIENESTAR'], 'BAJO', [], 60, 'Posturas sencillas, respiración y relajación.'],
  [11, 'Pilates Mat', 'PILATES', 2, 'PRINCIPIANTE', ['FLEXIBILIDAD', 'BIENESTAR'], 'BAJO', [], 50, 'Control del core y postura en esterilla.'],
  [12, 'Pilates Avanzado', 'PILATES', 3, 'AVANZADO', ['FLEXIBILIDAD', 'GANAR_MUSCULO'], 'BAJO', ['ESPALDA'], 50, 'Pilates exigente con aros, bandas y fitball.'],
  [13, 'Boxeo', 'BOXEO', 4, 'INTERMEDIO', ['RESISTENCIA', 'PERDER_PESO'], 'MEDIO', ['MUNECA', 'HOMBRO'], 60, 'Técnica de golpeo, saco y trabajo por parejas.'],
  [14, 'Kickboxing', 'BOXEO', 5, 'AVANZADO', ['RESISTENCIA', 'PERDER_PESO'], 'ALTO', ['RODILLA', 'CADERA', 'MUNECA'], 60, 'Golpes de puño y pierna con mucho cardio.'],
  [15, 'Zumba', 'BAILE', 3, 'PRINCIPIANTE', ['PERDER_PESO', 'BIENESTAR'], 'MEDIO', ['TOBILLO', 'RODILLA'], 50, 'Baile latino para moverse y pasarlo bien.'],
  [16, 'Espalda Sana', 'MOVILIDAD', 1, 'PRINCIPIANTE', ['BIENESTAR', 'FLEXIBILIDAD'], 'BAJO', [], 45, 'Ejercicios suaves para aliviar y prevenir el dolor de espalda.'],
  [17, 'Movilidad y Core', 'MOVILIDAD', 2, 'INTERMEDIO', ['FLEXIBILIDAD', 'GANAR_MUSCULO'], 'BAJO', [], 45, 'Movilidad articular y fortalecimiento del abdomen y la zona lumbar.'],
  // Formatos distintos de «en grupo»: entrenamiento personal (1–2 personas) y grupo reducido con un tipo escrito por el admin
  [18, 'Entrenamiento personal', 'FUERZA', 3, 'PRINCIPIANTE', ['GANAR_MUSCULO', 'PERDER_PESO', 'BIENESTAR'], 'BAJO', [], 60, 'Una hora solo para ti con un entrenador: plan a tu medida, técnica y seguimiento. También en pareja.', 'PERSONAL'],
  [19, 'Halterofilia', 'OTRA', 4, 'INTERMEDIO', ['GANAR_MUSCULO'], 'MEDIO', ['HOMBRO', 'MUNECA'], 60, 'Arrancada y dos tiempos en grupo reducido: el entrenador corrige a cada uno.', 'REDUCIDO', 'Halterofilia'],
];
const CLASS = Object.fromEntries(
  CLASSES.map((c) => [
    c[0],
    { id: c[0], name: c[1], category: c[2], intensity: c[3], level: c[4], goals: c[5], impact: c[6], zones: c[7], minutes: c[8], description: c[9], format: c[10] || 'GRUPAL', label: c[11] || null },
  ]),
);

// Horario semanal: [clase, día (1 = lunes), hora, monitor, sala, aforo]
const M = { marta: 'Marta Ruiz', javi: 'Javi Ortega', lucia: 'Lucía Ferrer', dani: 'Dani Molina', sara: 'Sara Vidal', ivan: 'Iván Castro' };
const SLOTS = [
  [1, 1, '19:00', M.javi, 'Sala Fuerza', 16], [1, 3, '19:00', M.javi, 'Sala Fuerza', 16], [1, 5, '18:00', M.javi, 'Sala Fuerza', 16], [1, 2, '07:30', M.ivan, 'Sala Fuerza', 14],
  [2, 2, '10:00', M.ivan, 'Sala Fuerza', 12], [2, 4, '18:00', M.ivan, 'Sala Fuerza', 12], [2, 6, '10:00', M.ivan, 'Sala Fuerza', 12],
  [3, 2, '20:00', M.javi, 'Sala Fuerza', 10], [3, 4, '20:00', M.javi, 'Sala Fuerza', 10],
  [4, 1, '07:30', M.dani, 'Sala Grande', 20], [4, 3, '14:00', M.dani, 'Sala Grande', 20], [4, 5, '07:30', M.dani, 'Sala Grande', 20], [4, 2, '19:00', M.dani, 'Sala Grande', 20],
  [5, 1, '20:00', M.dani, 'Sala Grande', 14], [5, 3, '20:00', M.dani, 'Sala Grande', 14], [5, 6, '11:00', M.dani, 'Sala Grande', 14],
  [6, 1, '18:00', M.sara, 'Sala Ciclo', 22], [6, 2, '14:00', M.sara, 'Sala Ciclo', 22], [6, 3, '18:00', M.sara, 'Sala Ciclo', 22], [6, 4, '19:00', M.sara, 'Sala Ciclo', 22], [6, 6, '10:00', M.sara, 'Sala Ciclo', 22],
  [7, 2, '09:30', M.sara, 'Sala Ciclo', 20], [7, 4, '09:30', M.sara, 'Sala Ciclo', 20],
  [8, 1, '10:00', M.marta, 'Sala Grande', 20], [8, 3, '10:00', M.marta, 'Sala Grande', 20], [8, 5, '19:00', M.marta, 'Sala Grande', 20],
  [9, 2, '19:00', M.lucia, 'Estudio Zen', 16], [9, 4, '07:30', M.lucia, 'Estudio Zen', 16], [9, 6, '11:00', M.lucia, 'Estudio Zen', 16],
  [10, 1, '09:30', M.lucia, 'Estudio Zen', 16], [10, 3, '09:30', M.lucia, 'Estudio Zen', 16], [10, 5, '20:00', M.lucia, 'Estudio Zen', 16], [10, 7, '10:00', M.lucia, 'Estudio Zen', 16],
  [11, 1, '11:00', M.marta, 'Estudio Zen', 14], [11, 2, '18:00', M.marta, 'Estudio Zen', 14], [11, 4, '11:00', M.marta, 'Estudio Zen', 14], [11, 5, '10:00', M.marta, 'Estudio Zen', 14],
  [12, 3, '19:00', M.marta, 'Estudio Zen', 12], [12, 5, '18:00', M.marta, 'Estudio Zen', 12],
  [13, 2, '18:00', M.ivan, 'Sala Box', 16], [13, 4, '19:00', M.ivan, 'Sala Box', 16], [13, 6, '12:00', M.ivan, 'Sala Box', 16],
  [14, 1, '19:00', M.dani, 'Sala Box', 14], [14, 3, '21:00', M.dani, 'Sala Box', 14],
  [15, 2, '20:00', M.sara, 'Sala Grande', 24], [15, 4, '18:00', M.sara, 'Sala Grande', 24], [15, 6, '12:00', M.sara, 'Sala Grande', 24],
  [16, 1, '10:30', M.lucia, 'Estudio Zen', 14], [16, 3, '11:00', M.lucia, 'Estudio Zen', 14], [16, 5, '11:00', M.lucia, 'Estudio Zen', 14],
  [17, 2, '13:30', M.marta, 'Estudio Zen', 14], [17, 4, '20:00', M.marta, 'Estudio Zen', 14], [17, 7, '11:00', M.marta, 'Estudio Zen', 14],
  [18, 1, '09:00', M.javi, 'Sala Fuerza', 1], [18, 2, '16:00', M.ivan, 'Sala Fuerza', 1], [18, 3, '17:00', M.javi, 'Sala Fuerza', 1],
  [18, 4, '09:00', M.ivan, 'Sala Fuerza', 1], [18, 5, '16:00', M.javi, 'Sala Fuerza', 2], [18, 6, '09:00', M.ivan, 'Sala Fuerza', 1],
  [19, 2, '17:00', M.javi, 'Sala Fuerza', 6], [19, 4, '17:00', M.javi, 'Sala Fuerza', 6], [19, 6, '12:00', M.javi, 'Sala Fuerza', 6],
].map((s, i) => ({ id: i + 1, classId: s[0], dow: s[1], time: s[2], coach: s[3], room: s[4], capacity: s[5] }));

/** Franja del día de una hora "HH:mm" (igual que TimeBand en el backend). */
const band = (time) => {
  const h = +time.slice(0, 2);
  return h < 12 ? 'MANANA' : h < 16 ? 'MEDIODIA' : h < 20 ? 'TARDE' : 'NOCHE';
};

// ---------------------------------------------------------------------------
// Tipos de socio: cuánto le gusta cada clase (0–1) y su perfil típico.
// Son los «patrones ocultos» que el filtrado colaborativo tiene que descubrir.
// ---------------------------------------------------------------------------
const ARCHETYPES = {
  musculacion: { share: 0.22, goal: 'GANAR_MUSCULO', levels: ['INTERMEDIO', 'AVANZADO', 'PRINCIPIANTE'], intensity: [4, 5], bands: ['TARDE', 'NOCHE'], likes: { 1: 1, 3: 0.8, 2: 0.6, 5: 0.7, 17: 0.5, 12: 0.2, 4: 0.3, 19: 0.6, 18: 0.4 } },
  quemagrasa: { share: 0.22, goal: 'PERDER_PESO', levels: ['PRINCIPIANTE', 'INTERMEDIO'], intensity: [3, 4, 5], bands: ['MANANA', 'MEDIODIA', 'TARDE'], likes: { 4: 1, 6: 0.9, 15: 0.8, 8: 0.8, 13: 0.4, 7: 0.4, 18: 0.35 } },
  zen: { share: 0.16, goal: 'FLEXIBILIDAD', levels: ['PRINCIPIANTE', 'INTERMEDIO'], intensity: [1, 2, 3], bands: ['MANANA', 'TARDE'], likes: { 9: 1, 10: 0.9, 11: 0.9, 12: 0.5, 17: 0.6, 16: 0.5 } },
  resistencia: { share: 0.16, goal: 'RESISTENCIA', levels: ['INTERMEDIO', 'AVANZADO'], intensity: [4, 5], bands: ['MANANA', 'TARDE', 'NOCHE'], likes: { 6: 1, 13: 0.8, 4: 0.8, 14: 0.6, 5: 0.5, 9: 0.3 } },
  bienestar: { share: 0.14, goal: 'BIENESTAR', levels: ['PRINCIPIANTE'], intensity: [1, 2], bands: ['MANANA', 'MEDIODIA'], likes: { 16: 1, 10: 0.9, 11: 0.8, 7: 0.7, 2: 0.4, 18: 0.5 } },
  lucha: { share: 0.1, goal: 'RESISTENCIA', levels: ['INTERMEDIO', 'AVANZADO'], intensity: [4, 5], bands: ['TARDE', 'NOCHE'], likes: { 13: 1, 14: 0.9, 5: 0.6, 1: 0.5, 4: 0.4 } },
};

const NAMES = ['Lucía', 'Hugo', 'Martina', 'Mateo', 'Sofía', 'Martín', 'María', 'Lucas', 'Julia', 'Leo', 'Paula', 'Daniel', 'Valeria', 'Alejandro', 'Emma', 'Pablo', 'Daniela', 'Manuel', 'Alba', 'Álvaro', 'Carla', 'Adrián', 'Sara', 'David', 'Noa', 'Mario', 'Carmen', 'Diego', 'Lola', 'Javier', 'Irene', 'Marc', 'Laia', 'Jordi', 'Núria', 'Pol', 'Aitana', 'Iker', 'Claudia', 'Sergio', 'Elena', 'Raúl', 'Ana', 'Víctor', 'Marta', 'Óscar', 'Nerea', 'Rubén', 'Andrea', 'Iván', 'Cristina', 'Jorge', 'Beatriz', 'Carlos', 'Rocío', 'Toni', 'Mireia', 'Francisco', 'Pilar', 'Antonio'];
const SURNAMES = ['García', 'Martínez', 'López', 'Sánchez', 'Pérez', 'Gómez', 'Martín', 'Jiménez', 'Ruiz', 'Hernández', 'Díaz', 'Moreno', 'Muñoz', 'Álvarez', 'Romero', 'Alonso', 'Gutiérrez', 'Navarro', 'Torres', 'Domínguez', 'Vázquez', 'Ramos', 'Gil', 'Serrano', 'Blanco', 'Molina', 'Morales', 'Suárez', 'Ortega', 'Delgado', 'Castro', 'Ortiz', 'Rubio', 'Marín', 'Sanz', 'Iglesias', 'Puig', 'Ferrer', 'Vidal', 'Soler'];

// ---------------------------------------------------------------------------
// Socios
// ---------------------------------------------------------------------------
const N_USERS = 320;
const users = [];

function makeProfile(type) {
  const a = ARCHETYPES[type];
  const days = [1, 2, 3, 4, 5, 6, 7].filter(() => chance(0.45));
  if (days.length === 0) days.push(randInt(1, 5));
  const bands = a.bands.filter(() => chance(0.7));
  if (bands.length === 0) bands.push(pick(a.bands));
  const injuries = [];
  if (chance(type === 'bienestar' ? 0.45 : 0.12)) {
    injuries.push(weightedPick([['RODILLA', 4], ['ESPALDA', 4], ['HOMBRO', 2], ['TOBILLO', 1], ['MUNECA', 1], ['CADERA', 1]]));
  }
  const goal = type === 'zen' && chance(0.3) ? 'BIENESTAR' : type === 'lucha' && chance(0.3) ? 'PERDER_PESO' : a.goal;
  return { goal, level: weightedPick(a.levels.map((l, i) => [l, 3 - i])), intensity: pick(a.intensity), days, bands, injuries };
}

// Cuentas de demo con ids fijos (ver README)
users.push({ id: 1, name: 'Admin PULSO', email: 'admin@admin.com', main: true, phone: '+34600000001', role: 'ADMIN', type: null, profile: null, freq: 0 });
users.push({ id: 2, name: 'Arnau Prueba', email: 'arnau@gmail.com', main: true, phone: '+34600000002', role: 'CLIENT', type: 'musculacion', freq: 2.5,
  profile: { goal: 'GANAR_MUSCULO', level: 'INTERMEDIO', intensity: 4, days: [1, 3, 5], bands: ['TARDE'], injuries: [] } });
users.push({ id: 3, name: 'Carlos Demo', email: 'carlos@pulso.demo', phone: '+34600000003', role: 'CLIENT', type: 'zen', freq: 1.5,
  profile: { goal: 'FLEXIBILIDAD', level: 'PRINCIPIANTE', intensity: 2, days: [1, 2, 4], bands: ['MANANA'], injuries: ['RODILLA'] } });
users.push({ id: 4, name: 'Nuria Nueva', email: 'nuria@pulso.demo', phone: '+34600000004', role: 'CLIENT', type: 'quemagrasa', freq: 0,
  profile: { goal: 'PERDER_PESO', level: 'PRINCIPIANTE', intensity: 3, days: [2, 4], bands: ['TARDE'], injuries: [] } });
users.push({ id: 5, name: 'Pedro Sinperfil', email: 'pedro@pulso.demo', phone: '+34600000005', role: 'CLIENT', type: null, profile: null, freq: 0 });
for (const u of users) {
  u.hiddenProfile = u.profile;
  u.joinedDaysAgo = u.id === 4 || u.id === 5 ? 1 : HISTORY_DAYS + 30;
}

const typeEntries = Object.entries(ARCHETYPES).map(([k, v]) => [k, v.share]);
const usedPhones = new Set(users.map((u) => u.phone));
for (let id = users.length + 1; users.length < N_USERS; id++) {
  const type = weightedPick(typeEntries);
  let phone;
  do {
    phone = '+346' + String(randInt(10000000, 99999999));
  } while (usedPhones.has(phone));
  usedPhones.add(phone);
  const isNew = chance(0.08); // recién llegados, sin historial
  const hidden = makeProfile(type);
  users.push({
    id,
    name: `${pick(NAMES)} ${pick(SURNAMES)}`,
    phone: chance(0.7) ? phone : null,
    role: 'CLIENT',
    type,
    hiddenProfile: hidden, // gustos reales aunque no rellene el cuestionario
    profile: chance(0.85) ? hidden : null,
    freq: isNew ? 0 : Math.max(0.3, 1.4 + gauss() * 0.8), // clases por semana
    joinedDaysAgo: isNew ? randInt(0, 6) : randInt(20, HISTORY_DAYS + 120),
  });
}

// ---------------------------------------------------------------------------
// Reservas: cada día, cada socio decide si va y a qué clase según sus gustos,
// sus días y franjas, el aforo y que no tenga otra clase a la misma hora.
// ---------------------------------------------------------------------------
// Plan de cada socio según cuánto entrena (clases por mes)
const PLANS = { PRUEBA: [0, 2], BONO_4: [29, 4], BONO_8: [45, 8], ILIMITADO: [59, null] };
for (const u of users) {
  if (u.role !== 'CLIENT') continue;
  const perMonth = (u.freq || 0) * 4.3;
  u.plan = u.freq === 0 || u.joinedDaysAgo < 7 ? 'PRUEBA' : perMonth <= 4.5 ? 'BONO_4' : perMonth <= 8.5 ? 'BONO_8' : 'ILIMITADO';
}
const monthUse = new Map(); // "userId|AAAA-MM" -> clases (o "userId|total" en la prueba)

const bookings = [];
const sessionCount = new Map(); // "slotId|fecha" -> plazas ocupadas
const userBusy = new Set(); // "userId|fecha hora"

function likeOf(user, classId) {
  const p = user.hiddenProfile;
  const c = CLASS[classId];
  let like = ARCHETYPES[user.type].likes[classId] ?? 0.05;
  if (p.injuries.some((z) => c.zones.includes(z)) && c.impact !== 'BAJO') like *= 0.05; // con lesión casi no va
  if (Math.abs(p.intensity - c.intensity) >= 3) like *= 0.4;
  return like;
}

const slotsByDow = {};
for (const s of SLOTS) (slotsByDow[s.dow] ||= []).push(s);
const HOLIDAYS = ['12-25', '01-01', '01-06', '08-15', '10-12', '11-01', '12-08'];

for (let day = addDays(REF, -HISTORY_DAYS); day <= addDays(REF, FUTURE_DAYS); day = addDays(day, 1)) {
  if (HOLIDAYS.includes(ymd(day).slice(5))) continue;
  const dow = isoDow(day);
  const daySlots = slotsByDow[dow] || [];
  const daysAhead = (day - REF) / 86400000;
  for (const user of users) {
    if (!user.type || user.freq === 0) continue;
    if (-daysAhead > user.joinedDaysAgo) continue;
    const p = user.hiddenProfile;
    const dayFit = p.days.includes(dow) ? 1 : 0.25;
    let prob = (user.freq / 7) * dayFit * (7 / Math.max(2, p.days.length + 1.5));
    if (daysAhead >= 0) prob *= daysAhead < 3 ? 0.8 : 0.45; // las reservas futuras se van haciendo poco a poco
    if (!chance(prob)) continue;

    const options = daySlots
      .map((s) => [s, likeOf(user, s.classId) * (p.bands.includes(band(s.time)) ? 1 : 0.2)])
      .filter(([, w]) => w > 0.01);
    if (options.length === 0) continue;
    const slot = weightedPick(options);

    const [h, m] = slot.time.split(':').map(Number);
    const start = new Date(day);
    start.setHours(h, m, 0, 0);
    const key = `${slot.id}|${ymd(day)}`;
    const busy = `${user.id}|${ts(start)}`;
    if ((sessionCount.get(key) || 0) >= slot.capacity || userBusy.has(busy)) continue;
    const limit = PLANS[user.plan][1];
    const useKey = user.plan === 'PRUEBA' ? user.id + '|total' : user.id + '|' + ymd(day).slice(0, 7);
    if (limit !== null && (monthUse.get(useKey) || 0) >= limit) continue;
    sessionCount.set(key, (sessionCount.get(key) || 0) + 1);
    userBusy.add(busy);

    const cls = CLASS[slot.classId];
    const end = new Date(start.getTime() + cls.minutes * 60000);
    let created = new Date(start.getTime() - randInt(2, 96) * 3600000);
    // Las reservas de clases futuras se hicieron en las últimas horas, no todas en el mismo minuto
    if (created > NOW) created = new Date(NOW.getTime() - randInt(5, 1800) * 60000);
    let status;
    let rating = null;
    if (start < NOW) {
      status = weightedPick([['COMPLETED', 88], ['NO_SHOW', 5], ['CANCELLED', 7]]);
      if (status === 'COMPLETED') {
        if (chance(0.55)) {
          rating = Math.max(1, Math.min(5, Math.round(2.6 + likeOf(user, slot.classId) * 2.2 + gauss() * 0.6)));
        }
      }
    } else {
      status = chance(0.92) ? 'CONFIRMED' : 'CANCELLED';
    }
    // Cancelación tardía (menos de 2 h antes): libera la plaza pero gasta la clase del plan.
    const late = status === 'CANCELLED' && start < NOW && chance(0.3);
    if (status !== 'CANCELLED' || late) monthUse.set(useKey, (monthUse.get(useKey) || 0) + 1);
    bookings.push({ id: bookings.length + 1, userId: user.id, classId: slot.classId, slotId: slot.id, start, end, status, rating, created, late });
  }
}

// ---------------------------------------------------------------------------
// Entrenamiento: ejercicios, rutinas y entrenos (ver entrenos.js)
// ---------------------------------------------------------------------------
const training = require('./entrenos.js')({ users, REF, NOW, q: (v) => (v === null || v === undefined ? 'NULL' : `'${String(v).replace(/'/g, "''")}'`), ts, addDays });

// ---------------------------------------------------------------------------
// SQL
// ---------------------------------------------------------------------------
const q = (v) => (v === null || v === undefined ? 'NULL' : `'${String(v).replace(/'/g, "''")}'`);
const list = (arr) => q([...arr].sort().join(','));
const DAY_NAMES = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];
const out = [];
out.push('-- Datos de demo de PULSO generados por generar-datos.js');
out.push(`-- Semilla ${SEED}, fecha de referencia ${ymd(REF)}. No editar a mano: volver a generar.`);
out.push('BEGIN;');
out.push('TRUNCATE routine_suggestion_feedback, workout_sets, workouts, routine_exercises, routines, exercises, sport_profiles, activity_events, membership_fees, bookings, class_slots, gym_classes, email_verifications, expenses, recurring_expenses, closed_periods, blocked_slots, users RESTART IDENTITY CASCADE;');

out.push('\n-- Clases');
for (const c of Object.values(CLASS)) {
  out.push(`INSERT INTO gym_classes (id, name, description, category, category_label, intensity, level, goals, impact, stressed_zones, duration_minutes, format, active) VALUES (${c.id}, ${q(c.name)}, ${q(c.description)}, ${q(c.category)}, ${q(c.label)}, ${c.intensity}, ${q(c.level)}, ${list(c.goals)}, ${q(c.impact)}, ${list(c.zones)}, ${c.minutes}, ${q(c.format)}, true);`);
}

out.push('\n-- Horario semanal');
for (const s of SLOTS) {
  out.push(`INSERT INTO class_slots (id, class_id, day_of_week, start_time, coach, room, capacity, active) VALUES (${s.id}, ${s.classId}, ${s.dow}, '${s.time}', ${q(s.coach)}, ${q(s.room)}, ${s.capacity}, true);`);
}

out.push('\n-- Usuarios');
// Correo único de cada socio: los de demo son fijos y el resto sale del nombre (nombre.apellido.id@pulso.demo)
const slug = (t) => t.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[^a-z]+/g, '.').replace(/^\.|\.$/g, '');
for (const u of users) u.email = u.email || `${slug(u.name)}.${u.id}@pulso.demo`;
const userRows = users.map((u) => `(${u.id}, ${q(u.name)}, ${u.phone ? q(u.phone) : 'NULL'}, ${q(u.email)}, ${q(u.main ? MAIN_PASSWORD_HASH : DEMO_PASSWORD_HASH)}, ${q(u.role)}, 'WEB', true, true, ${q(ts(addDays(REF, -u.joinedDaysAgo)))}, ${u.plan ? q(u.plan) : 'NULL'})`);
out.push(`INSERT INTO users (id, name, phone, email, password, role, registration_source, active, email_verified, created_at, plan) VALUES\n${userRows.join(',\n')};`);

/**
 * Respuestas de la encuesta inicial (edad, sexo, experiencia, minutos). Salen de un hash del id y no
 * del generador aleatorio, para no cambiar el resto de datos de demo. Los socios principales son fijos.
 */
const SURVEY_FIXED = {
  2: { age: 27, sex: 'HOMBRE', minutes: 60 },
  3: { age: 45, sex: 'HOMBRE', minutes: 45 },
  4: { age: 52, sex: 'MUJER', minutes: 45 },
  5: { age: 66, sex: 'HOMBRE', minutes: 45 },
};
function survey(u) {
  const h = (u.id * 2654435761) % 4294967296;
  const r = h % 100;
  const age = r < 4 ? 16 + (h % 2) : r < 70 ? 18 + (h % 27) : r < 88 ? 45 + (h % 15) : 60 + (h % 16);
  const sex = h % 25 === 0 ? 'OTRO' : h % 2 ? 'HOMBRE' : 'MUJER';
  const level = u.profile.level;
  const experience = level === 'AVANZADO' ? 'MAS_2_ANOS' : level === 'INTERMEDIO' ? 'HASTA_2_ANOS' : h % 3 === 0 ? 'NUNCA' : 'MENOS_6_MESES';
  const minutes = [45, 60, 60, 90, 30][h % 5];
  return { age, sex, experience, minutes, ...(SURVEY_FIXED[u.id] || {}) };
}
const YEAR = REF.getFullYear();

out.push('\n-- Perfiles deportivos');
const profRows = users
  .filter((u) => u.profile)
  .map((u) => {
    const p = u.profile;
    const b = training.body.get(u.id) || {};
    const s = survey(u);
    // Un 15 % de los perfiles aún no ha puesto altura y peso
    const withBody = b.height && (u.id <= 5 || chance(0.85));
    return `(${u.id}, ${q(p.goal)}, ${q(p.level)}, ${p.intensity}, ${list(p.days.map((d) => DAY_NAMES[d - 1]))}, ${list(p.bands)}, ${list(p.injuries)}, ${withBody ? b.height : 'NULL'}, ${withBody ? b.weight : 'NULL'}, ${YEAR - s.age}, ${q(s.sex)}, ${q(s.experience)}, ${s.minutes}, ${q(ts(addDays(REF, -randInt(1, 60))))})`;
  });
out.push(`INSERT INTO sport_profiles (user_id, goal, level, preferred_intensity, available_days, time_bands, injuries, height_cm, weight_kg, birth_year, sex, experience, session_minutes, updated_at) VALUES\n${profRows.join(',\n')};`);

out.push('\n-- Reservas');
for (let i = 0; i < bookings.length; i += 500) {
  const rows = bookings.slice(i, i + 500).map(
    (b) => `(${b.id}, ${b.userId}, ${b.classId}, ${b.slotId}, ${q(ts(b.start))}, ${q(ts(b.end))}, ${q(b.status)}, ${b.rating ?? 'NULL'}, ${b.rating ? q(ts(addDays(b.end, 1))) : 'NULL'}, ${b.late}, ${q(ts(b.created))})`,
  );
  out.push(`INSERT INTO bookings (id, client_id, class_id, slot_id, start_time, end_time, status, rating, rated_at, late_cancellation, created_at) VALUES\n${rows.join(',\n')};`);
}

out.push('\n-- Cuotas mensuales (las pasadas, todas cobradas; la de este mes, casi todas)');
const feeRows = [];
const thisMonth = ymd(REF).slice(0, 7);
for (const u of users) {
  if (!u.plan || u.plan === 'PRUEBA') continue;
  const joined = addDays(REF, -u.joinedDaysAgo);
  for (let d = new Date(joined.getFullYear(), joined.getMonth(), 1); d <= REF; d = new Date(d.getFullYear(), d.getMonth() + 1, 1)) {
    const month = ymd(d).slice(0, 7);
    if (month === thisMonth && !chance(0.82)) continue;
    const method = weightedPick([['DOMICILIACION', 70], ['TARJETA', 20], ['EFECTIVO', 10]]);
    const paidAt = d < joined ? joined : addDays(d, method === 'DOMICILIACION' ? 1 : randInt(0, 6));
    feeRows.push(`(${u.id}, '${month}-01', ${q(u.plan)}, ${PLANS[u.plan][0].toFixed(2)}, '${method}', ${q(ts(paidAt > NOW ? NOW : paidAt))})`);
  }
}
for (let i = 0; i < feeRows.length; i += 500) {
  out.push(`INSERT INTO membership_fees (user_id, period, plan, amount, payment_method, paid_at) VALUES\n${feeRows.slice(i, i + 500).join(',\n')};`);
}

out.push(...training.sql);

out.push('\n-- Gastos de los últimos meses');
const EXPENSES = [['Alquiler del local', 'RENT', 2400], ['Nóminas de monitores', 'SALARIES', 6200], ['Luz y agua', 'SUPPLIES', 640], ['Mantenimiento de máquinas', 'EQUIPMENT', 280], ['Publicidad en redes', 'MARKETING', 150]];
for (let back = 6; back >= 0; back--) {
  const d = new Date(REF.getFullYear(), REF.getMonth() - back, 5);
  if (d > REF) continue;
  for (const [concept, category, amount] of EXPENSES) {
    const value = category === 'SUPPLIES' || category === 'EQUIPMENT' ? amount * (0.8 + rnd() * 0.4) : amount;
    out.push(`INSERT INTO expenses (concept, category, amount, expense_date, created_at) VALUES (${q(concept)}, '${category}', ${value.toFixed(2)}, '${ymd(d)}', '${ymd(d)} 10:00:00');`);
  }
}

out.push('\n-- Festivos');
const year = REF.getFullYear();
out.push(`INSERT INTO closed_periods (start_date, end_date, reason) VALUES ('${year}-12-25', '${year}-12-25', 'Navidad'), ('${year + 1}-01-01', '${year + 1}-01-01', 'Año Nuevo'), ('${year + 1}-01-06', '${year + 1}-01-06', 'Reyes');`);

out.push('\n-- Actividad de las últimas 3 semanas, sacada de las reservas, cuotas y entrenos de arriba');
out.push(activitySql(ts(NOW)));

out.push('\n-- Contadores de las tablas con ids fijos');
for (const t of ['users', 'gym_classes', 'class_slots', 'bookings', ...training.tables]) {
  out.push(`SELECT setval(pg_get_serial_sequence('${t}', 'id'), (SELECT MAX(id) FROM ${t}));`);
}
out.push('\n-- Grupos de entreno de ejemplo (empiezan el día de referencia)');
out.push(groupsSql(ymd(REF)));
out.push('COMMIT;');

fs.writeFileSync(path.join(__dirname, 'datos-demo.sql'), out.join('\n') + '\n');

const completed = bookings.filter((b) => b.status === 'COMPLETED').length;
console.log(`Generado datos-demo.sql (referencia ${ymd(REF)}):`);
console.log(`  ${users.length} usuarios, ${profRows.length} perfiles, ${CLASSES.length} clases, ${SLOTS.length} huecos semanales`);
console.log(`  ${bookings.length} reservas (${completed} asistidas, ${bookings.filter((b) => b.rating).length} valoradas)`);
console.log(`  ${feeRows.length} cuotas cobradas; planes: ${JSON.stringify(users.filter((u) => u.plan).reduce((a, u) => ((a[u.plan] = (a[u.plan] || 0) + 1), a), {}))}`);
console.log(`  ${training.summary}`);

/**
 * Movimientos del panel «Actividad» con los mismos textos que guarda el servidor.
 * Se calculan en SQL a partir de lo ya insertado, así cuadran siempre con las reservas.
 */
function activitySql(now) {
  const since = `TIMESTAMP '${now}' - INTERVAL '21 days'`;
  const until = `TIMESTAMP '${now}'`;
  const admin = `(SELECT id FROM users WHERE role = 'ADMIN' ORDER BY id LIMIT 1)`;
  const adminName = `(SELECT name FROM users WHERE role = 'ADMIN' ORDER BY id LIMIT 1)`;
  return `INSERT INTO activity_events (event_type, description, actor_id, actor_name, booking_id, created_at)
SELECT * FROM (
  -- Reservas nuevas: casi todas por la web, una de cada siete en recepción
  SELECT CASE WHEN b.id % 7 = 0 THEN 'BOOKING_CREATED_IN_PERSON' ELSE 'BOOKING_CREATED' END,
         CASE WHEN b.private_session THEN 'Clase particular pedida por ' || u.name || ': ' || c.name || ' con ' || b.coach
              WHEN b.id % 7 = 0 THEN 'Reserva en recepción para ' || u.name || ': ' || c.name
              ELSE 'Nueva reserva web de ' || u.name || ': ' || c.name END,
         CASE WHEN b.id % 7 = 0 THEN ${admin} ELSE u.id END,
         CASE WHEN b.id % 7 = 0 THEN ${adminName} ELSE u.name END,
         b.id, b.created_at
  FROM bookings b JOIN users u ON u.id = b.client_id JOIN gym_classes c ON c.id = b.class_id
  WHERE b.created_at BETWEEN ${since} AND ${until}
  UNION ALL
  -- Cancelaciones: el socio, o el gimnasio si suspendió la sesión
  SELECT CASE WHEN b.cancelled_by_gym THEN 'BOOKING_SUSPENDED' ELSE 'BOOKING_CANCELLED_BY_CLIENT' END,
         CASE WHEN b.cancelled_by_gym
              THEN 'La reserva #' || b.id || ' (' || u.name || ', ' || c.name || ') se ha cancelado porque el gimnasio suspendió la sesión'
              ELSE 'Reserva #' || b.id || ' cancelada' END,
         CASE WHEN b.cancelled_by_gym THEN NULL ELSE u.id END,
         CASE WHEN b.cancelled_by_gym THEN NULL ELSE u.name END,
         b.id,
         GREATEST(b.created_at + INTERVAL '10 minutes',
                  b.start_time - CASE WHEN b.late_cancellation THEN INTERVAL '3 hours' ELSE INTERVAL '26 hours' END)
  FROM bookings b JOIN users u ON u.id = b.client_id JOIN gym_classes c ON c.id = b.class_id
  WHERE b.status = 'CANCELLED'
  UNION ALL
  -- Asistencia: una de cada tres la marca el monitor; el resto se cierra sola a medianoche
  SELECT CASE WHEN b.id % 3 = 0 THEN 'BOOKING_COMPLETED_BY_ADMIN' ELSE 'BOOKING_AUTO_COMPLETED' END,
         CASE WHEN b.id % 3 = 0 THEN 'Reserva #' || b.id || ' marcada como asistida'
              ELSE 'La reserva #' || b.id || ' (' || u.name || ') se ha marcado como completada automáticamente al terminar el día de la reserva' END,
         CASE WHEN b.id % 3 = 0 THEN ${admin} END,
         CASE WHEN b.id % 3 = 0 THEN ${adminName} END,
         b.id,
         CASE WHEN b.id % 3 = 0 THEN b.end_time + INTERVAL '5 minutes' ELSE date_trunc('day', b.start_time) + INTERVAL '23 hours 59 minutes' END
  FROM bookings b JOIN users u ON u.id = b.client_id
  WHERE b.status = 'COMPLETED'
  UNION ALL
  SELECT 'BOOKING_NO_SHOW', 'Reserva #' || b.id || ': ' || u.name || ' no vino', ${admin}, ${adminName}, b.id, b.end_time + INTERVAL '10 minutes'
  FROM bookings b JOIN users u ON u.id = b.client_id
  WHERE b.status = 'NO_SHOW'
  UNION ALL
  SELECT 'BOOKING_RATED', u.name || ' ha valorado ' || c.name || ' con ' || b.rating || '/5', u.id, u.name, b.id, b.rated_at
  FROM bookings b JOIN users u ON u.id = b.client_id JOIN gym_classes c ON c.id = b.class_id
  WHERE b.rated_at IS NOT NULL
  UNION ALL
  -- Cuotas cobradas
  SELECT 'FEE_REGISTERED',
         'Cuota de ' || to_char(f.period, 'YYYY-MM') || ' de ' || u.name || ' cobrada ('
           || CASE f.plan WHEN 'PRUEBA' THEN 'Prueba gratuita' WHEN 'BONO_4' THEN 'Bono 4' WHEN 'BONO_8' THEN 'Bono 8' ELSE 'Ilimitado' END
           || ', ' || f.amount || ' €, ' || f.payment_method || ')',
         ${admin}, ${adminName}, NULL, f.paid_at
  FROM membership_fees f JOIN users u ON u.id = f.user_id
  UNION ALL
  -- Entrenos apuntados por los socios
  SELECT 'WORKOUT_LOGGED',
         u.name || ' ha registrado el entreno «' || w.name || '» (' || (SELECT COUNT(*) FROM workout_sets s WHERE s.workout_id = w.id) || ' series)',
         u.id, u.name, NULL, w.finished_at
  FROM workouts w JOIN users u ON u.id = w.user_id
  WHERE w.finished_at IS NOT NULL
) e (event_type, description, actor_id, actor_name, booking_id, created_at)
WHERE e.created_at BETWEEN ${since} AND ${until}
ORDER BY e.created_at;`;
}

/**
 * Dos grupos de entreno de ejemplo que empiezan el día de referencia. Se reservan en SQL
 * igual que lo hace el servidor: sesión a sesión, sin pasar del aforo ni duplicar a nadie.
 * Las sesiones de la primera semana ya tienen respuestas (unos van, otros no han dicho nada).
 */
function groupsSql(startDate) {
  return `DO $grupos$
DECLARE
  inicio DATE := DATE '${startDate}';
  g RECORD; s RECORD; dia DATE; socio BIGINT; hora TIMESTAMP; ocupadas INT; gid BIGINT;
BEGIN
  FOR g IN SELECT * FROM (VALUES
      ('Madrugadores HIIT', 'HIIT Express', TIME '07:30', 'ILIMITADO', 6, 29),
      ('Halterofilia de tarde', 'Halterofilia', TIME '17:00', 'BONO_8', 4, 16)
    ) AS v(nombre, clase, hora_inicio, plan, socios, dias)
  LOOP
    INSERT INTO training_groups (name, start_date, end_date, active, created_at)
    VALUES (g.nombre, inicio, inicio + g.dias, true, inicio - 1 + TIME '10:00') RETURNING id INTO gid;

    INSERT INTO training_group_slots (group_id, slot_id)
    SELECT gid, cs.id FROM class_slots cs JOIN gym_classes gc ON gc.id = cs.class_id
    WHERE gc.name = g.clase AND cs.start_time = g.hora_inicio AND cs.active;

    INSERT INTO training_group_members (group_id, user_id)
    SELECT gid, u.id FROM users u
    WHERE u.role = 'CLIENT' AND u.active AND NOT COALESCE(u.blocked, false) AND u.plan = g.plan
    ORDER BY u.id OFFSET 3 LIMIT g.socios;
    -- Carlos (cuenta de prueba) entrena con el grupo de halterofilia
    IF g.clase = 'Halterofilia' THEN
      INSERT INTO training_group_members (group_id, user_id)
      SELECT gid, id FROM users WHERE email = 'carlos@pulso.demo';
    END IF;

    FOR s IN SELECT cs.*, gc.duration_minutes FROM training_group_slots ts
             JOIN class_slots cs ON cs.id = ts.slot_id JOIN gym_classes gc ON gc.id = cs.class_id
             WHERE ts.group_id = gid LOOP
      FOR dia IN SELECT d::date FROM generate_series(inicio, inicio + g.dias, INTERVAL '1 day') d
                 WHERE EXTRACT(ISODOW FROM d) = s.day_of_week
                   AND NOT EXISTS (SELECT 1 FROM closed_periods cp
                                   WHERE d::date BETWEEN cp.start_date AND COALESCE(cp.end_date, cp.start_date)) LOOP
        hora := dia + s.start_time;
        FOR socio IN SELECT user_id FROM training_group_members WHERE group_id = gid ORDER BY user_id LOOP
          SELECT COUNT(*) INTO ocupadas FROM bookings
          WHERE slot_id = s.id AND start_time = hora AND status <> 'CANCELLED';
          EXIT WHEN ocupadas >= s.capacity;
          CONTINUE WHEN EXISTS (SELECT 1 FROM bookings WHERE client_id = socio AND start_time = hora AND status <> 'CANCELLED');
          INSERT INTO bookings (client_id, class_id, slot_id, start_time, end_time, status, created_at,
                                late_cancellation, cancelled_by_gym, private_session, group_id, attendance_confirmed)
          VALUES (socio, s.class_id, s.id, hora, hora + make_interval(mins => s.duration_minutes), 'CONFIRMED',
                  inicio - 1 + TIME '10:00', false, false, false, gid,
                  CASE WHEN dia < inicio + 7 AND socio % 3 <> 0 THEN true END);
        END LOOP;
      END LOOP;
    END LOOP;

    INSERT INTO activity_events (event_type, description, actor_name, created_at)
    SELECT 'GROUP_CREATED', 'Grupo «' || g.nombre || '» creado: ' ||
           (SELECT COUNT(*) FROM training_group_members WHERE group_id = gid) || ' socios, ' ||
           (SELECT COUNT(*) FROM bookings WHERE group_id = gid) || ' plazas reservadas hasta el ' || to_char(inicio + g.dias, 'DD/MM/YYYY'),
           'Admin PULSO', inicio - 1 + TIME '10:00';
  END LOOP;

  -- Una persona que paga por clase, apuntada solo a una sesión del grupo de HIIT
  INSERT INTO bookings (client_id, class_id, slot_id, start_time, end_time, status, created_at,
                        late_cancellation, cancelled_by_gym, private_session, group_id, attendance_confirmed)
  SELECT u.id, b.class_id, b.slot_id, b.start_time, b.end_time, 'CONFIRMED', inicio - 1 + TIME '11:00',
         false, false, false, b.group_id, true
  FROM (SELECT * FROM bookings WHERE group_id = (SELECT id FROM training_groups WHERE name = 'Madrugadores HIIT')
        ORDER BY start_time LIMIT 1) b
  CROSS JOIN LATERAL (SELECT id FROM users WHERE role = 'CLIENT' AND active AND plan = 'PRUEBA'
                      AND id NOT IN (SELECT client_id FROM bookings WHERE start_time = b.start_time)
                      ORDER BY id LIMIT 1) u;
END
$grupos$;`;
}
