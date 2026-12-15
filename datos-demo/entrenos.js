/**
 * Datos de entrenamiento para la demo de PULSO: biblioteca de ejercicios, rutinas del
 * gimnasio (plantillas), rutinas de los socios y ~10 semanas de entrenos con progresión.
 *
 * Patrones que el recomendador tiene que descubrir:
 *  - Cada tipo de socio progresa y es constante de forma distinta con cada plantilla
 *    (p. ej. a los de musculación «Fuerza 5×5» les da más fuerza; a los que quieren
 *    adelgazar con IMC alto les cuesta seguir el circuito con saltos y burpees).
 *  - Socios de demo con casos claros (ver README): Arnau toca techo en press de banca
 *    y se estanca en sentadilla; Carlos tiene la rodilla mal y hace sentadillas;
 *    Nuria acaba de llegar, quiere adelgazar y no tiene rutinas.
 *
 * Usa su propio generador aleatorio para no cambiar el resto de datos de la demo.
 */

function mulberry32(a) {
  return function () {
    a |= 0;
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
const rnd = mulberry32(777);
const pick = (arr) => arr[Math.floor(rnd() * arr.length)];
const chance = (p) => rnd() < p;
const randInt = (a, b) => a + Math.floor(rnd() * (b - a + 1));
const weightedPick = (entries) => {
  const total = entries.reduce((s, [, w]) => s + w, 0);
  let r = rnd() * total;
  for (const [v, w] of entries) if ((r -= w) <= 0) return v;
  return entries[entries.length - 1][0];
};

// ---------------------------------------------------------------------------
// Biblioteca de ejercicios
// [id, nombre, músculo, secundarios, material, tipo, nivel, impacto, zonas, peso base (kg), descripción]
// ---------------------------------------------------------------------------
const C = 'COMPUESTO';
const A = 'AISLAMIENTO';
const P = 'PRINCIPIANTE';
const I = 'INTERMEDIO';
const AV = 'AVANZADO';
const EXERCISES = [
  [1, 'Press de banca con barra', 'PECHO', ['TRICEPS', 'HOMBROS'], 'BARRA', C, I, 'BAJO', ['HOMBRO'], 55, 'Tumbado en el banco, baja la barra al pecho y empuja hasta estirar los brazos.'],
  [2, 'Press inclinado con mancuernas', 'PECHO', ['HOMBROS', 'TRICEPS'], 'MANCUERNAS', C, P, 'BAJO', ['HOMBRO'], 20, 'Banco a 30°; trabaja la parte alta del pecho.'],
  [3, 'Press de pecho en máquina', 'PECHO', ['TRICEPS'], 'MAQUINA', C, P, 'BAJO', [], 45, 'Trayectoria guiada: ideal para empezar o para acabar el pecho.'],
  [4, 'Aperturas en polea', 'PECHO', [], 'POLEA', A, P, 'BAJO', [], 12, 'Brazos casi rectos, junta las manos delante del pecho.'],
  [5, 'Flexiones', 'PECHO', ['TRICEPS', 'CORE'], 'PESO_CORPORAL', C, P, 'BAJO', ['MUNECA'], 0, 'Cuerpo en bloque; si cuesta, apoya las rodillas.'],
  [6, 'Fondos en paralelas', 'TRICEPS', ['PECHO', 'HOMBROS'], 'PESO_CORPORAL', C, AV, 'MEDIO', ['HOMBRO'], 0, 'Baja hasta 90° de codo sin forzar el hombro.'],
  [7, 'Dominadas', 'ESPALDA', ['BICEPS'], 'PESO_CORPORAL', C, I, 'BAJO', ['HOMBRO'], 0, 'Sube hasta pasar la barbilla; con goma si hace falta.'],
  [8, 'Jalón al pecho', 'ESPALDA', ['BICEPS'], 'POLEA', C, P, 'BAJO', [], 45, 'Lleva la barra a la parte alta del pecho sacando pecho.'],
  [9, 'Remo con barra', 'ESPALDA', ['BICEPS'], 'BARRA', C, I, 'BAJO', ['ESPALDA'], 50, 'Tronco inclinado y espalda neutra; tira hacia el ombligo.'],
  [10, 'Remo con mancuerna', 'ESPALDA', ['BICEPS'], 'MANCUERNAS', C, P, 'BAJO', [], 22, 'Apoyado en el banco, a una mano.'],
  [11, 'Remo sentado en polea', 'ESPALDA', ['BICEPS'], 'POLEA', C, P, 'BAJO', [], 45, 'Espalda recta, junta las escápulas al final.'],
  [12, 'Peso muerto', 'ISQUIOS', ['GLUTEOS', 'ESPALDA'], 'BARRA', C, AV, 'MEDIO', ['ESPALDA'], 90, 'Levanta la barra del suelo con la espalda neutra.'],
  [13, 'Peso muerto rumano', 'ISQUIOS', ['GLUTEOS'], 'BARRA', C, I, 'BAJO', ['ESPALDA'], 55, 'Rodillas casi rectas, cadera atrás, barra pegada a las piernas.'],
  [14, 'Curl femoral en máquina', 'ISQUIOS', [], 'MAQUINA', A, P, 'BAJO', [], 30, 'Flexiona las rodillas de forma controlada.'],
  [15, 'Sentadilla con barra', 'CUADRICEPS', ['GLUTEOS'], 'BARRA', C, I, 'MEDIO', ['RODILLA', 'ESPALDA'], 65, 'Barra en la espalda, baja hasta que los muslos queden paralelos.'],
  [16, 'Sentadilla goblet', 'CUADRICEPS', ['GLUTEOS'], 'KETTLEBELL', C, P, 'BAJO', ['RODILLA'], 16, 'Con la pesa en el pecho: la mejor para aprender a sentarse.'],
  [17, 'Prensa de piernas', 'CUADRICEPS', ['GLUTEOS'], 'MAQUINA', C, P, 'BAJO', [], 110, 'Espalda apoyada; recorrido controlado, sin bloquear rodillas.'],
  [18, 'Zancadas con mancuernas', 'CUADRICEPS', ['GLUTEOS'], 'MANCUERNAS', C, I, 'MEDIO', ['RODILLA'], 12, 'Paso largo y rodilla trasera casi al suelo.'],
  [19, 'Extensión de cuádriceps', 'CUADRICEPS', [], 'MAQUINA', A, P, 'BAJO', ['RODILLA'], 35, 'Estira las piernas y baja despacio.'],
  [20, 'Hip thrust', 'GLUTEOS', ['ISQUIOS'], 'BARRA', C, I, 'BAJO', [], 70, 'Espalda en el banco, sube la cadera apretando glúteo.'],
  [21, 'Patada de glúteo en polea', 'GLUTEOS', [], 'POLEA', A, P, 'BAJO', [], 12, 'Pierna hacia atrás sin arquear la zona lumbar.'],
  [22, 'Elevación de gemelos de pie', 'GEMELOS', [], 'MAQUINA', A, P, 'BAJO', [], 55, 'Sube de puntillas y baja estirando el talón.'],
  [23, 'Press militar con barra', 'HOMBROS', ['TRICEPS'], 'BARRA', C, I, 'BAJO', ['HOMBRO', 'ESPALDA'], 35, 'De pie, empuja la barra por encima de la cabeza.'],
  [24, 'Press de hombro con mancuernas', 'HOMBROS', ['TRICEPS'], 'MANCUERNAS', C, P, 'BAJO', ['HOMBRO'], 14, 'Sentado con respaldo, sube las mancuernas sin chocar.'],
  [25, 'Elevaciones laterales', 'HOMBROS', [], 'MANCUERNAS', A, P, 'BAJO', [], 7, 'Sube hasta la altura de los hombros con los codos algo flexionados.'],
  [26, 'Face pull', 'HOMBROS', ['ESPALDA'], 'POLEA', A, P, 'BAJO', [], 18, 'Cuerda a la cara abriendo los codos: salud del hombro.'],
  [27, 'Curl con barra', 'BICEPS', [], 'BARRA', A, P, 'BAJO', ['MUNECA'], 22, 'Codos pegados al cuerpo, sin balanceo.'],
  [28, 'Curl martillo', 'BICEPS', [], 'MANCUERNAS', A, P, 'BAJO', [], 11, 'Agarre neutro, también trabaja el antebrazo.'],
  [29, 'Extensión de tríceps en polea', 'TRICEPS', [], 'POLEA', A, P, 'BAJO', [], 20, 'Codos fijos, estira los brazos hacia abajo.'],
  [30, 'Press francés', 'TRICEPS', [], 'BARRA', A, I, 'BAJO', ['MUNECA'], 22, 'Tumbado, baja la barra hacia la frente.'],
  [31, 'Plancha', 'CORE', [], 'PESO_CORPORAL', A, P, 'BAJO', [], 0, 'Antebrazos y puntas de los pies; repeticiones = segundos.'],
  [32, 'Crunch en polea', 'CORE', [], 'POLEA', A, I, 'BAJO', [], 30, 'De rodillas, flexiona el tronco llevando la cuerda al suelo.'],
  [33, 'Rueda abdominal', 'CORE', [], 'PESO_CORPORAL', C, I, 'BAJO', ['ESPALDA'], 0, 'Desde rodillas, rueda adelante sin hundir la zona lumbar.'],
  [34, 'Pallof press', 'CORE', [], 'POLEA', A, P, 'BAJO', [], 10, 'Antirrotación: empuja la polea al frente sin girar.'],
  [35, 'Bird dog', 'CORE', [], 'PESO_CORPORAL', A, P, 'BAJO', [], 0, 'A cuatro patas, estira brazo y pierna contrarios.'],
  [36, 'Bici estática', 'CARDIO', [], 'CARDIO', C, P, 'BAJO', [], 0, 'Repeticiones = minutos a ritmo cómodo.'],
  [37, 'Elíptica', 'CARDIO', [], 'CARDIO', C, P, 'BAJO', [], 0, 'Cardio sin impacto; repeticiones = minutos.'],
  [38, 'Carrera en cinta', 'CARDIO', [], 'CARDIO', C, I, 'ALTO', ['RODILLA', 'TOBILLO'], 0, 'Repeticiones = minutos.'],
  [39, 'Remo ergómetro', 'CARDIO', ['ESPALDA'], 'CARDIO', C, P, 'BAJO', [], 0, 'Piernas, tronco y brazos; repeticiones = minutos.'],
  [40, 'Burpees', 'CARDIO', ['PECHO', 'CUADRICEPS'], 'PESO_CORPORAL', C, I, 'ALTO', ['RODILLA', 'MUNECA'], 0, 'Al suelo, flexión, salto. Muy intenso.'],
  [41, 'Saltos al cajón', 'CUADRICEPS', ['GLUTEOS', 'GEMELOS'], 'PESO_CORPORAL', C, I, 'ALTO', ['RODILLA', 'TOBILLO'], 0, 'Salta al cajón y baja andando.'],
  [42, 'Kettlebell swing', 'GLUTEOS', ['ISQUIOS', 'CORE'], 'KETTLEBELL', C, I, 'MEDIO', ['ESPALDA'], 16, 'Impulso de cadera, no de brazos.'],
  [43, 'Movilidad de cadera 90/90', 'GLUTEOS', [], 'PESO_CORPORAL', A, P, 'BAJO', [], 0, 'Sentado, gira las rodillas de un lado a otro.'],
  [44, 'Puente de glúteo', 'GLUTEOS', ['ISQUIOS'], 'PESO_CORPORAL', A, P, 'BAJO', [], 0, 'Tumbado boca arriba, eleva la cadera.'],
  [45, 'Gato-camello', 'CORE', [], 'PESO_CORPORAL', A, P, 'BAJO', [], 0, 'A cuatro patas, alterna redondear y arquear la espalda.'],
];
const EX = Object.fromEntries(EXERCISES.map((e) => [e[0], { id: e[0], name: e[1], muscle: e[2], equipment: e[4], mech: e[5], base: e[9] }]));
const usesWeight = (ex) => ex.equipment !== 'PESO_CORPORAL' && ex.equipment !== 'CARDIO';

// ---------------------------------------------------------------------------
// Plantillas del gimnasio: [ejercicio, series, reps mín, reps máx, descanso (s)]
// ---------------------------------------------------------------------------
const TEMPLATES = [
  { id: 1, name: 'Full body para empezar', goal: 'GANAR_MUSCULO', level: P, days: 3,
    description: 'Todo el cuerpo en cada sesión con máquinas y ejercicios básicos. La base para tus primeros meses.',
    items: [[16, 3, 10, 12, 90], [3, 3, 8, 12, 90], [8, 3, 10, 12, 90], [24, 3, 10, 12, 75], [14, 2, 10, 15, 60], [31, 3, 30, 45, 45]] },
  { id: 2, name: 'Torso / Pierna', goal: 'GANAR_MUSCULO', level: I, days: 4,
    description: 'Los básicos con barra y accesorios. Alterna días de torso y de pierna.',
    items: [[1, 4, 6, 10, 150], [9, 4, 6, 10, 120], [23, 3, 8, 10, 120], [8, 3, 8, 12, 90], [15, 4, 6, 10, 150], [13, 3, 8, 12, 120], [27, 3, 10, 12, 60], [29, 3, 10, 12, 60]] },
  { id: 3, name: 'Empuje, tirón y pierna', goal: 'GANAR_MUSCULO', level: AV, days: 6,
    description: 'Volumen alto en 6 días. Para quien ya entrena en serio y puede venir casi a diario.',
    items: [[1, 4, 6, 10, 150], [23, 3, 6, 10, 120], [6, 3, 8, 12, 90], [29, 3, 10, 12, 60], [7, 4, 6, 10, 120], [9, 4, 6, 10, 120], [26, 3, 12, 15, 60], [28, 3, 10, 12, 60], [12, 3, 4, 6, 180], [15, 4, 6, 10, 150], [18, 3, 10, 12, 90], [22, 4, 10, 15, 60]] },
  { id: 4, name: 'Fuerza 5×5', goal: 'GANAR_MUSCULO', level: I, days: 3,
    description: 'Pocos ejercicios, mucho peso: cinco series de cinco en los grandes básicos.',
    items: [[15, 5, 5, 5, 180], [1, 5, 5, 5, 180], [9, 5, 5, 5, 150], [23, 3, 5, 5, 150], [12, 1, 5, 5, 180]] },
  { id: 5, name: 'Circuito quema grasa', goal: 'PERDER_PESO', level: P, days: 3,
    description: 'Ejercicios encadenados con poco descanso para gastar más calorías.',
    items: [[16, 3, 12, 15, 45], [5, 3, 10, 15, 45], [10, 3, 12, 15, 45], [42, 3, 15, 20, 45], [40, 3, 10, 15, 45], [36, 1, 15, 20, 0]] },
  { id: 6, name: 'Adelgazar sin impacto', goal: 'PERDER_PESO', level: P, days: 3,
    description: 'Máquinas y cardio sin saltos: cuida rodillas y tobillos mientras pierdes grasa.',
    items: [[17, 3, 12, 15, 60], [3, 3, 12, 15, 60], [11, 3, 12, 15, 60], [20, 3, 12, 15, 60], [34, 3, 10, 12, 45], [37, 1, 20, 30, 0], [36, 1, 15, 20, 0]] },
  { id: 7, name: 'Resistencia metabólica', goal: 'RESISTENCIA', level: I, days: 4,
    description: 'Series largas y cardio para aguantar más: ideal si corres, nadas o haces deportes de combate.',
    items: [[39, 1, 15, 20, 0], [42, 4, 15, 20, 45], [18, 3, 12, 20, 60], [8, 3, 15, 20, 60], [5, 3, 15, 20, 45], [38, 1, 20, 30, 0], [33, 3, 10, 15, 45]] },
  { id: 8, name: 'Core y movilidad', goal: 'FLEXIBILIDAD', level: P, days: 2,
    description: 'Abdomen, cadera y columna: moverte mejor y sin molestias.',
    items: [[31, 3, 30, 45, 45], [35, 3, 10, 12, 30], [44, 3, 12, 15, 45], [43, 2, 8, 10, 30], [34, 3, 10, 12, 45], [45, 2, 10, 12, 30], [37, 1, 10, 15, 0]] },
  { id: 9, name: 'Espalda sana', goal: 'BIENESTAR', level: P, days: 2,
    description: 'Fortalece la espalda y la postura sin cargar la columna. Buena opción si tienes molestias.',
    items: [[35, 3, 10, 12, 30], [44, 3, 12, 15, 45], [11, 3, 12, 15, 60], [26, 3, 12, 15, 60], [34, 3, 10, 12, 45], [45, 2, 10, 12, 30], [36, 1, 15, 20, 0]] },
  { id: 10, name: 'Glúteo y pierna', goal: 'GANAR_MUSCULO', level: I, days: 2,
    description: 'Dos días centrados en tren inferior: glúteo, femoral y cuádriceps.',
    items: [[20, 4, 8, 12, 120], [13, 3, 8, 12, 120], [18, 3, 10, 12, 90], [21, 3, 12, 15, 60], [14, 3, 10, 12, 60], [22, 3, 12, 15, 60]] },
];
const TPL = Object.fromEntries(TEMPLATES.map((t) => [t.id, t]));

// Constancia (fracción de los días previstos que acaba viniendo) y progreso de fuerza
// en 10 semanas de cada tipo de socio con cada plantilla. Es el «patrón oculto».
const FIT = {
  musculacion: { 1: [0.8, 0.14], 2: [0.85, 0.16], 3: [0.45, 0.12], 4: [0.8, 0.22], 10: [0.75, 0.12] },
  quemagrasa: { 5: [0.6, 0.06], 6: [0.85, 0.09], 1: [0.7, 0.1], 7: [0.45, 0.05] },
  zen: { 8: [0.8, 0.03], 9: [0.75, 0.03], 1: [0.5, 0.06] },
  resistencia: { 7: [0.85, 0.1], 5: [0.7, 0.07], 4: [0.6, 0.12] },
  bienestar: { 9: [0.85, 0.04], 8: [0.75, 0.03], 6: [0.6, 0.05] },
  lucha: { 7: [0.8, 0.1], 4: [0.75, 0.15], 3: [0.5, 0.1] },
};
const BMI = { musculacion: [22, 27], quemagrasa: [26, 35], zen: [19.5, 24], resistencia: [20.5, 24.5], bienestar: [22, 30], lucha: [22, 26.5] };
const LEVELS = [P, I, AV];
const STRENGTH = { PRINCIPIANTE: 0.6, INTERMEDIO: 0.85, AVANZADO: 1.1 };

function roundWeight(ex, w) {
  const step = ex.equipment === 'MANCUERNAS' ? 2 : ex.equipment === 'KETTLEBELL' ? 4 : 2.5;
  return Math.max(step, Math.round(w / step) * step);
}

/**
 * @param ctx { users, REF, NOW, q, ts, addDays, ymd }
 * @returns { sql: string[], summary: string, body: Map<userId, {height, weight}> }
 */
module.exports = function generateTraining(ctx) {
  const { users, REF, NOW, q, ts, addDays } = ctx;
  const sql = [];
  const body = new Map();
  const routines = []; // { id, userId, templateId, name, description, goal, level, days, active, created, items }
  const workouts = []; // { id, userId, routineId, name, start, end }
  const sets = []; // [workoutId, exerciseId, setNumber, weight, reps]

  // ---- Cuerpo (altura y peso) de cada socio ----
  for (const u of users) {
    if (!u.type) continue;
    const [lo, hi] = BMI[u.type];
    const height = randInt(156, 192);
    const bmi = lo + rnd() * (hi - lo);
    body.set(u.id, { height, weight: Math.round(bmi * (height / 100) ** 2 * 10) / 10 });
  }
  body.set(2, { height: 178, weight: 74 });
  body.set(3, { height: 176, weight: 79 });
  body.set(4, { height: 163, weight: 88 });

  // ---- Plantillas ----
  const created0 = addDays(REF, -200);
  for (const t of TEMPLATES) {
    routines.push({ id: t.id, userId: null, templateId: null, name: t.name, description: t.description, goal: t.goal, level: t.level, days: t.days, active: true, created: created0, items: t.items });
  }
  let nextRoutine = 100;
  let nextWorkout = 1;

  function copy(userId, templateId, created, active = true) {
    const t = TPL[templateId];
    const r = { id: nextRoutine++, userId, templateId, name: t.name, description: t.description, goal: t.goal, level: t.level, days: t.days, active, created, items: t.items.map((i) => [...i]) };
    routines.push(r);
    return r;
  }

  /**
   * Simula los entrenos de un socio con una rutina.
   * override(exId, index, total) -> { weight, reps: [] } para forzar casos de la demo.
   */
  function simulate(user, routine, { from, to, perWeek, gain, strength, override, hours }) {
    const days = Math.max(1, Math.round((to - from) / 86400000));
    const dates = [];
    for (let d = 0; d < days; d++) {
      const day = addDays(from, d);
      if (hours) {
        if (hours.dows.includes(day.getDay())) dates.push(day);
      } else if (chance(perWeek / 7)) {
        dates.push(day);
      }
    }
    dates.forEach((day, index) => {
      const start = new Date(day);
      const [h, m] = hours ? hours.time : [randInt(7, 21), pick([0, 15, 30, 45])];
      start.setHours(h, m, 0, 0);
      if (start > NOW) return;
      const progress = (start - from) / (70 * 86400000); // 1 = 10 semanas
      const minutes = Math.min(110, 15 + routine.items.reduce((s, it) => s + it[1] * (it[4] / 60 + 0.7), 0) * (0.8 + rnd() * 0.3));
      const end = new Date(start.getTime() + minutes * 60000);
      const w = { id: nextWorkout++, userId: user.id, routineId: routine.id, name: routine.name, start, end };
      workouts.push(w);
      for (const [exId, nSets, rmin, rmax] of routine.items) {
        const ex = EX[exId];
        const forced = override && override(exId, index, dates.length);
        if (ex.equipment === 'CARDIO') {
          for (let s = 1; s <= nSets; s++) sets.push([w.id, exId, s, 0, randInt(rmin, rmax)]);
          continue;
        }
        if (!usesWeight(ex)) {
          const extra = Math.round(progress * (rmax - rmin) * 0.6);
          for (let s = 1; s <= nSets; s++) sets.push([w.id, exId, s, 0, Math.max(1, Math.min(rmax + 3, randInt(rmin, rmax - 1) + extra - (s - 1)))]);
          continue;
        }
        const weight = forced ? forced.weight : roundWeight(ex, ex.base * strength * (1 + gain * progress));
        for (let s = 1; s <= nSets; s++) {
          const reps = forced ? forced.reps[Math.min(s - 1, forced.reps.length - 1)]
            : Math.max(1, Math.min(rmax + 1, rmax - randInt(0, Math.max(1, Math.round((rmax - rmin) * 0.7))) - (s > 2 && chance(0.4) ? 1 : 0)));
          sets.push([w.id, exId, s, weight, reps]);
        }
      }
    });
  }

  // ---- Socios del montón ----
  for (const u of users) {
    if (!u.type || u.id <= 5 || u.freq === 0 || !chance(0.72)) continue;
    const p = u.hiddenProfile;
    const levelIdx = LEVELS.indexOf(p.level);
    const options = Object.entries(FIT[u.type])
      .map(([tid, fit]) => [+tid, fit])
      .filter(([tid]) => LEVELS.indexOf(TPL[tid].level) <= levelIdx + (chance(0.25) ? 1 : 0));
    if (options.length === 0) continue;
    const n = chance(0.3) && options.length > 1 ? 2 : 1;
    const chosen = [];
    while (chosen.length < n) {
      const [tid] = weightedPick(options.filter(([t]) => !chosen.includes(t)).map((o) => [o, 1]));
      chosen.push(tid);
    }
    const { weight } = body.get(u.id);
    const strength = STRENGTH[p.level] * Math.sqrt(weight / 75) * (0.85 + rnd() * 0.3) * (u.type === 'zen' || u.type === 'bienestar' ? 0.8 : 1);
    const bmi = weight / (body.get(u.id).height / 100) ** 2;
    chosen.forEach((tid, i) => {
      let [adh, gain] = FIT[u.type][tid];
      if (bmi >= 30 && tid === 5) adh *= 0.55; // el circuito con saltos les cuesta
      if (bmi >= 30 && tid === 6) adh = Math.min(1, adh * 1.1);
      const startAgo = Math.min(u.joinedDaysAgo, randInt(21, 75));
      const from = addDays(REF, -startAgo);
      const dropped = i === 0 && n === 1 && adh < 0.6 && chance(0.5); // la abandonó
      const to = dropped ? addDays(from, randInt(10, Math.max(11, startAgo - 5))) : NOW;
      const r = copy(u.id, tid, from, !dropped);
      const perWeek = Math.min(TPL[tid].days, p.days.length + 1) * adh * (0.7 + rnd() * 0.5) / (n === 2 ? 1.6 : 1);
      simulate(u, r, { from, to, perWeek, gain: gain * (0.5 + rnd()), strength });
    });
  }

  // ---- Arnau (id 2): Torso / Pierna desde hace 10 semanas, lunes, miércoles y viernes ----
  const arnau = users.find((u) => u.id === 2);
  const arnauFrom = addDays(REF, -70);
  const arnauRoutine = copy(2, 2, arnauFrom);
  simulate(arnau, arnauRoutine, {
    from: arnauFrom, to: NOW, gain: 0.25, strength: 0.62, hours: { dows: [1, 3, 5], time: [18, 30] },
    override(exId, index, total) {
      const left = total - index; // 1 = última sesión
      if (exId === 1) {
        // Press de banca: las 2 últimas sesiones llega a 10 en todas las series con 40 kg
        if (left <= 2) return { weight: 40, reps: [10, 10, 10, 10] };
        if (left <= 6) return { weight: 40, reps: [9, 8, 8, 7] };
        return null;
      }
      if (exId === 15 && left <= 6) return { weight: 50, reps: [8, 8, 7, 7] }; // sentadilla estancada
      return null;
    },
  });
  // Su rutina propia de brazos y hombro, los sábados
  const arnauOwn = { id: nextRoutine++, userId: 2, templateId: null, name: 'Brazos y hombro', description: 'Mi día extra de los sábados.', goal: 'GANAR_MUSCULO', level: I, days: 1, active: true, created: addDays(REF, -35),
    items: [[24, 3, 8, 12, 90], [25, 3, 12, 15, 60], [28, 3, 10, 12, 60], [30, 3, 8, 12, 75]] };
  routines.push(arnauOwn);
  simulate(arnau, arnauOwn, { from: arnauOwn.created, to: NOW, gain: 0.12, strength: 0.6, hours: { dows: [6], time: [11, 0] } });

  // ---- Carlos (id 3): rodilla mal, pero tiene sentadillas y zancadas en su rutina ----
  const carlos = users.find((u) => u.id === 3);
  const carlosFrom = addDays(REF, -28);
  const carlosCore = copy(3, 8, carlosFrom);
  simulate(carlos, carlosCore, { from: carlosFrom, to: NOW, gain: 0.03, strength: 0.6, hours: { dows: [2], time: [9, 0] } });
  const carlosOwn = { id: nextRoutine++, userId: 3, templateId: null, name: 'Mi rutina de pierna', description: null, goal: 'FLEXIBILIDAD', level: P, days: 1, active: true, created: carlosFrom,
    items: [[15, 3, 10, 12, 90], [18, 3, 10, 12, 90], [22, 3, 12, 15, 60], [31, 3, 30, 45, 45]] };
  routines.push(carlosOwn);
  simulate(carlos, carlosOwn, { from: carlosFrom, to: NOW, gain: 0.08, strength: 0.55, hours: { dows: [4], time: [9, 0] } });

  // ---- Valoraciones de sugerencias de las últimas semanas (para las métricas) ----
  const KINDS = [['SUBIR_PESO', 0.8], ['CAMBIAR_EJERCICIO', 0.55], ['ANADIR_EJERCICIO', 0.5], ['AJUSTAR_REPETICIONES', 0.35], ['BAJAR_PESO', 0.6], ['RUTINA', 0.3]];
  const feedback = [];
  const memberRoutines = routines.filter((r) => r.userId && r.userId > 5);
  for (const r of memberRoutines) {
    if (!chance(0.45)) continue;
    const times = randInt(1, 3);
    for (let i = 0; i < times; i++) {
      const [kind, rate] = pick(KINDS);
      const when = addDays(REF, -randInt(1, 40));
      when.setHours(randInt(8, 22), randInt(0, 59));
      feedback.push(`(${r.userId}, ${q(`${kind}:demo${r.id}-${i}`)}, ${q(kind)}, ${q(chance(rate) ? 'APPLIED' : 'DISMISSED')}, ${q(ts(when))})`);
    }
  }

  // ---- SQL ----
  sql.push('\n-- Biblioteca de ejercicios');
  const listOf = (arr) => q([...arr].sort().join(','));
  sql.push(`INSERT INTO exercises (id, name, muscle_group, secondary_muscles, equipment, mechanics, level, impact, stressed_zones, description) VALUES\n${EXERCISES.map(
    (e) => `(${e[0]}, ${q(e[1])}, ${q(e[2])}, ${listOf(e[3])}, ${q(e[4])}, ${q(e[5])}, ${q(e[6])}, ${q(e[7])}, ${listOf(e[8])}, ${q(e[10])})`,
  ).join(',\n')};`);

  sql.push('\n-- Rutinas: plantillas del gimnasio (sin socio) y rutinas de los socios');
  const routineRows = routines.map((r) => {
    const updated = r.created;
    return `(${r.id}, ${r.userId ?? 'NULL'}, ${q(r.name)}, ${q(r.description)}, ${q(r.goal)}, ${q(r.level)}, ${r.days}, ${r.templateId ?? 'NULL'}, ${r.active}, ${q(ts(r.created))}, ${q(ts(updated))})`;
  });
  for (let i = 0; i < routineRows.length; i += 500) {
    sql.push(`INSERT INTO routines (id, user_id, name, description, goal, level, days_per_week, template_id, active, created_at, updated_at) VALUES\n${routineRows.slice(i, i + 500).join(',\n')};`);
  }
  const itemRows = [];
  for (const r of routines) {
    r.items.forEach(([exId, nSets, rmin, rmax, rest], pos) => itemRows.push(`(${r.id}, ${exId}, ${pos}, ${nSets}, ${rmin}, ${rmax}, ${rest}, NULL)`));
  }
  for (let i = 0; i < itemRows.length; i += 1000) {
    sql.push(`INSERT INTO routine_exercises (routine_id, exercise_id, position, sets, reps_min, reps_max, rest_seconds, target_weight_kg) VALUES\n${itemRows.slice(i, i + 1000).join(',\n')};`);
  }

  sql.push('\n-- Entrenos registrados');
  for (let i = 0; i < workouts.length; i += 1000) {
    sql.push(`INSERT INTO workouts (id, user_id, routine_id, name, started_at, finished_at) VALUES\n${workouts
      .slice(i, i + 1000)
      .map((w) => `(${w.id}, ${w.userId}, ${w.routineId}, ${q(w.name)}, ${q(ts(w.start))}, ${q(ts(w.end))})`)
      .join(',\n')};`);
  }
  for (let i = 0; i < sets.length; i += 2000) {
    sql.push(`INSERT INTO workout_sets (workout_id, exercise_id, set_number, weight_kg, reps) VALUES\n${sets
      .slice(i, i + 2000)
      .map((s) => `(${s[0]},${s[1]},${s[2]},${s[3]},${s[4]})`)
      .join(',\n')};`);
  }
  if (feedback.length) {
    sql.push('\n-- Sugerencias aplicadas o descartadas');
    sql.push(`INSERT INTO routine_suggestion_feedback (user_id, suggestion_key, kind, action, created_at) VALUES\n${feedback.join(',\n')};`);
  }

  const memberCount = new Set(memberRoutines.map((r) => r.userId)).size;
  return {
    sql,
    body,
    tables: ['exercises', 'routines', 'workouts'],
    summary: `${EXERCISES.length} ejercicios, ${TEMPLATES.length} plantillas, ${routines.length - TEMPLATES.length} rutinas de ${memberCount + 2} socios, ${workouts.length} entrenos con ${sets.length} series, ${feedback.length} sugerencias valoradas`,
  };
};
