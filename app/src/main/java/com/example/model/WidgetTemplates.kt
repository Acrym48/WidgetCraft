package com.example.model

object WidgetTemplates {
    val all: List<WidgetTemplate> = listOf(
        WidgetTemplate(
            id = "tpl_material_clock",
            title = "Material Часы",
            description = "Минималистичный циферблат с метками часов, точным временем и датой. Нажатие меняет стиль.",
            category = "Время",
            sizePreset = WidgetSizePreset.TWO_BY_TWO,
            refreshInterval = WidgetRefreshInterval.EVERY_MINUTE,
            htmlCode = """
<div class="clock-card" id="clockCard">
  <div class="date-pill" id="dateText">Пн, 1 дек</div>
  <div class="dial-box">
    <svg viewBox="0 0 120 120" class="dial">
      <circle cx="60" cy="60" r="55" class="dial-ring"/>
      <g id="hourTicks"></g>
      <line id="hourHand" x1="60" y1="64" x2="60" y2="33" class="hand hour"/>
      <line id="minHand" x1="60" y1="66" x2="60" y2="21" class="hand min"/>
      <line id="secHand" x1="60" y1="70" x2="60" y2="17" class="hand sec"/>
      <circle cx="60" cy="60" r="4.5" class="pivot"/>
    </svg>
  </div>
  <div class="digital" id="digitalTime">00:00</div>
</div>
            """.trimIndent(),
            cssCode = """
.clock-card {
  width: 100%;
  height: 100%;
  background: var(--md-primary-container);
  color: var(--md-on-primary-container);
  border-radius: 26px;
  padding: clamp(8px, 6vmin, 14px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  gap: clamp(3px, 2vmin, 6px);
  cursor: pointer;
}
.clock-card.alt {
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);
}
.date-pill {
  flex-shrink: 0;
  background: var(--md-surface);
  color: var(--md-primary);
  font-size: clamp(10px, 6.2vmin, 12px);
  font-weight: 700;
  line-height: 1.1;
  padding: clamp(3px, 2.2vmin, 5px) clamp(8px, 5vmin, 12px);
  border-radius: 999px;
}
.dial-box {
  flex: 1;
  min-height: 0;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
.dial {
  height: 100%;
  max-height: 54vmin;
  width: auto;
  aspect-ratio: 1 / 1;
  flex-shrink: 0;
}
.dial-ring {
  fill: var(--md-surface-container-lowest);
  stroke: var(--md-outline-variant);
  stroke-width: 2;
}
.tick { stroke: var(--md-outline); stroke-width: 1.8; stroke-linecap: round; opacity: 0.55; }
.tick.major { stroke: var(--md-primary); stroke-width: 2.6; opacity: 0.9; }
.hand { stroke-linecap: round; transform-origin: 60px 60px; }
.hand.hour { stroke: var(--md-on-surface); stroke-width: 5.2; }
.hand.min { stroke: var(--md-primary); stroke-width: 3.4; }
.hand.sec { stroke: var(--md-tertiary); stroke-width: 1.8; }
.pivot { fill: var(--md-primary); }
.digital {
  flex-shrink: 0;
  font-size: clamp(14px, 10.5vmin, 21px);
  font-weight: 800;
  line-height: 1;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.4px;
}
            """.trimIndent(),
            jsCode = """
const days = ['Вс', 'Пн', 'Вт', 'Ср', 'Чт', 'Пт', 'Сб'];
const months = ['янв', 'фев', 'мар', 'апр', 'май', 'июн', 'июл', 'авг', 'сен', 'окт', 'ноя', 'дек'];
const card = document.getElementById('clockCard');
const ticksGroup = document.getElementById('hourTicks');

for (let i = 0; i < 12; i++) {
  const angle = (i * 30) * Math.PI / 180;
  const r1 = i % 3 === 0 ? 43 : 46;
  const r2 = 50;
  const line = document.createElementNS('http://www.w3.org/2000/svg', 'line');
  line.setAttribute('x1', (60 + r1 * Math.sin(angle)).toFixed(1));
  line.setAttribute('y1', (60 - r1 * Math.cos(angle)).toFixed(1));
  line.setAttribute('x2', (60 + r2 * Math.sin(angle)).toFixed(1));
  line.setAttribute('y2', (60 - r2 * Math.cos(angle)).toFixed(1));
  line.setAttribute('class', i % 3 === 0 ? 'tick major' : 'tick');
  ticksGroup.appendChild(line);
}

if (localStorage.getItem('wc_clock_alt') === '1') {
  card.classList.add('alt');
}
card.addEventListener('click', () => {
  card.classList.toggle('alt');
  localStorage.setItem('wc_clock_alt', card.classList.contains('alt') ? '1' : '0');
});

function updateClock() {
  const now = new Date();
  const s = now.getSeconds();
  const m = now.getMinutes() + s / 60;
  const h = (now.getHours() % 12) + m / 60;
  document.getElementById('hourHand').style.transform = `rotate(${'$'}{h * 30}deg)`;
  document.getElementById('minHand').style.transform = `rotate(${'$'}{m * 6}deg)`;
  document.getElementById('secHand').style.transform = `rotate(${'$'}{s * 6}deg)`;
  const hh = String(now.getHours()).padStart(2, '0');
  const mm = String(now.getMinutes()).padStart(2, '0');
  document.getElementById('digitalTime').textContent = `${'$'}{hh}:${'$'}{mm}`;
  document.getElementById('dateText').textContent = `${'$'}{days[now.getDay()]}, ${'$'}{now.getDate()} ${'$'}{months[now.getMonth()]}`;
}

updateClock();
window.onWidgetUpdate = updateClock;
setInterval(updateClock, 1000);
            """.trimIndent()
        ),
        WidgetTemplate(
            id = "tpl_water_tracker",
            title = "Трекер воды",
            description = "Счётчик выпитой воды с уровнем заполнения, процентом цели и сохранением.",
            category = "Здоровье",
            sizePreset = WidgetSizePreset.TWO_BY_TWO,
            htmlCode = """
<div class="hydro">
  <div class="wave" id="waveBg"></div>
  <div class="content">
    <div class="top-row">
      <span class="header">Вода</span>
      <span class="pct-badge" id="pctBadge">38%</span>
    </div>
    <div class="center-val">
      <div class="value"><span id="mlText">750</span><small> мл</small></div>
      <div class="goal" id="goalText">Цель 2000 мл</div>
    </div>
    <div class="controls">
      <button class="pill minus" id="minusBtn">−250</button>
      <button class="pill plus" id="plusBtn">+250</button>
    </div>
  </div>
</div>
            """.trimIndent(),
            cssCode = """
.hydro {
  position: relative;
  overflow: hidden;
  width: 100%;
  height: 100%;
  background: var(--md-surface-container-low);
  color: var(--md-on-surface);
  border-radius: 26px;
  border: 1px solid var(--md-outline-variant);
}
.wave {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 0%;
  background: var(--md-primary-container);
  transition: height 0.35s cubic-bezier(.2,.8,.2,1);
  border-top-left-radius: 18px;
  border-top-right-radius: 18px;
}
.content {
  position: relative;
  z-index: 2;
  height: 100%;
  padding: clamp(8px, 6.5vmin, 14px);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: clamp(4px, 2vmin, 8px);
}
.top-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-shrink: 0;
}
.header {
  font-size: clamp(11px, 6.8vmin, 13px);
  font-weight: 700;
  color: var(--md-on-surface-variant);
}
.pct-badge {
  background: var(--md-surface);
  color: var(--md-primary);
  border-radius: 999px;
  padding: clamp(2px, 1.5vmin, 4px) clamp(7px, 4vmin, 10px);
  font-size: clamp(10px, 6vmin, 12px);
  font-weight: 800;
  font-variant-numeric: tabular-nums;
}
.center-val {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  min-height: 0;
}
.value {
  font-size: clamp(20px, 17vmin, 32px);
  font-weight: 800;
  line-height: 1.05;
  color: var(--md-primary);
  font-variant-numeric: tabular-nums;
}
.value small { font-size: 0.48em; font-weight: 700; }
.goal {
  font-size: clamp(10px, 5.8vmin, 12px);
  color: var(--md-on-surface-variant);
  margin-top: 2px;
}
.controls { display: flex; gap: clamp(5px, 3vmin, 8px); width: 100%; flex-shrink: 0; }
.pill {
  flex: 1;
  border: none;
  border-radius: 999px;
  padding: clamp(6px, 4vmin, 9px) 4px;
  font-weight: 800;
  font-size: clamp(11px, 6.5vmin, 13px);
  cursor: pointer;
}
.pill.plus { background: var(--md-primary); color: var(--md-on-primary); }
.pill.minus { background: var(--md-surface); color: var(--md-on-surface); }
            """.trimIndent(),
            jsCode = """
const GOAL = 2000;
let currentMl = Number(localStorage.getItem('wc_water_ml') || 750);

function updateUI() {
  currentMl = Math.max(0, Math.min(4000, currentMl));
  localStorage.setItem('wc_water_ml', String(currentMl));
  const pct = Math.min(100, Math.round((currentMl / GOAL) * 100));
  document.getElementById('mlText').textContent = currentMl;
  document.getElementById('pctBadge').textContent = `${'$'}{pct}%`;
  document.getElementById('goalText').textContent = `Цель ${'$'}{GOAL} мл`;
  document.getElementById('waveBg').style.height = `${'$'}{pct}%`;
}

document.getElementById('plusBtn').addEventListener('click', () => { currentMl += 250; updateUI(); });
document.getElementById('minusBtn').addEventListener('click', () => { currentMl -= 250; updateUI(); });
updateUI();
            """.trimIndent()
        ),
        WidgetTemplate(
            id = "tpl_pomodoro",
            title = "Фокус-таймер",
            description = "Pomodoro-таймер с ровным кольцом прогресса, переключением 25м/5м и сбросом.",
            category = "Продуктивность",
            sizePreset = WidgetSizePreset.TWO_BY_TWO,
            htmlCode = """
<div class="pomo">
  <div class="top">
    <button class="mode-pill" id="modeBtn">Фокус 25м</button>
    <span class="state" id="stateLabel">Готов</span>
  </div>
  <div class="ring-stage">
    <div class="ring-wrap">
      <svg viewBox="0 0 120 120" class="ring">
        <circle cx="60" cy="60" r="50" class="track"/>
        <circle cx="60" cy="60" r="50" class="progress" id="progressRing"/>
      </svg>
      <div class="time" id="timerDisplay">25:00</div>
    </div>
  </div>
  <div class="actions">
    <button class="btn primary" id="toggleBtn">Старт</button>
    <button class="btn tonal" id="resetBtn">Сброс</button>
  </div>
</div>
            """.trimIndent(),
            cssCode = """
.pomo {
  width: 100%;
  height: 100%;
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);
  border-radius: 26px;
  padding: clamp(8px, 6vmin, 14px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  gap: clamp(4px, 2vmin, 6px);
}
.top {
  width: 100%;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-shrink: 0;
}
.mode-pill {
  border: none;
  background: var(--md-tertiary-container);
  color: var(--md-on-tertiary-container);
  padding: clamp(3px, 2vmin, 4px) clamp(7px, 4vmin, 10px);
  border-radius: 999px;
  font-size: clamp(10px, 5.8vmin, 12px);
  font-weight: 700;
  cursor: pointer;
}
.state {
  color: var(--md-on-surface-variant);
  font-size: clamp(10px, 5.8vmin, 12px);
  font-weight: 600;
}
.ring-stage {
  flex: 1;
  min-height: 0;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
.ring-wrap {
  position: relative;
  height: 100%;
  max-height: 54vmin;
  width: auto;
  aspect-ratio: 1 / 1;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}
.ring { width: 100%; height: 100%; transform: rotate(-90deg); }
.track { fill: none; stroke: var(--md-outline-variant); stroke-width: 8; opacity: 0.45; }
.progress {
  fill: none;
  stroke: var(--md-primary);
  stroke-width: 8;
  stroke-linecap: round;
  stroke-dasharray: 314.16;
  stroke-dashoffset: 0;
  transition: stroke-dashoffset 0.3s ease;
}
.time {
  position: absolute;
  font-size: clamp(14px, 11vmin, 22px);
  font-weight: 800;
  font-variant-numeric: tabular-nums;
}
.actions { display: flex; gap: clamp(5px, 3vmin, 8px); width: 100%; flex-shrink: 0; }
.btn {
  flex: 1;
  border: none;
  border-radius: 999px;
  padding: clamp(6px, 3.8vmin, 9px) 4px;
  font-size: clamp(11px, 6.2vmin, 13px);
  font-weight: 700;
  cursor: pointer;
}
.btn.primary { background: var(--md-primary); color: var(--md-on-primary); }
.btn.tonal { background: var(--md-secondary-container); color: var(--md-on-secondary-container); }
            """.trimIndent(),
            jsCode = """
let focusMode = true;
let total = 25 * 60;
let remaining = total;
let timerId = null;

const display = document.getElementById('timerDisplay');
const ring = document.getElementById('progressRing');
const toggleBtn = document.getElementById('toggleBtn');
const stateLabel = document.getElementById('stateLabel');
const modeBtn = document.getElementById('modeBtn');

function render() {
  const m = String(Math.floor(remaining / 60)).padStart(2, '0');
  const s = String(remaining % 60).padStart(2, '0');
  display.textContent = `${'$'}{m}:${'$'}{s}`;
  const fraction = 1 - remaining / total;
  ring.style.strokeDashoffset = (314.16 * fraction).toFixed(1);
}

modeBtn.addEventListener('click', () => {
  clearInterval(timerId);
  timerId = null;
  focusMode = !focusMode;
  total = (focusMode ? 25 : 5) * 60;
  remaining = total;
  modeBtn.textContent = focusMode ? 'Фокус 25м' : 'Пауза 5м';
  toggleBtn.textContent = 'Старт';
  stateLabel.textContent = 'Готов';
  render();
});

toggleBtn.addEventListener('click', () => {
  if (timerId) {
    clearInterval(timerId);
    timerId = null;
    toggleBtn.textContent = 'Старт';
    stateLabel.textContent = 'Пауза';
  } else {
    toggleBtn.textContent = 'Пауза';
    stateLabel.textContent = 'Идёт';
    timerId = setInterval(() => {
      if (remaining > 0) {
        remaining--;
        render();
      } else {
        clearInterval(timerId);
        timerId = null;
        toggleBtn.textContent = 'Старт';
        stateLabel.textContent = 'Готово';
      }
    }, 1000);
  }
});

document.getElementById('resetBtn').addEventListener('click', () => {
  clearInterval(timerId);
  timerId = null;
  remaining = total;
  toggleBtn.textContent = 'Старт';
  stateLabel.textContent = 'Готов';
  render();
});

render();
            """.trimIndent()
        ),
        WidgetTemplate(
            id = "tpl_quick_counter",
            title = "Счётчик 1×1",
            description = "Компактный виджет-счётчик на одну ячейку: нажатие прибавляет +1.",
            category = "Инструменты",
            sizePreset = WidgetSizePreset.ONE_BY_ONE,
            htmlCode = """
<div class="tile" id="tileBtn">
  <span class="lbl">Счёт</span>
  <span class="num" id="numText">0</span>
  <button class="rst" id="rstBtn">Сброс</button>
</div>
            """.trimIndent(),
            cssCode = """
.tile {
  width: 100%;
  height: 100%;
  background: var(--md-secondary-container);
  color: var(--md-on-secondary-container);
  border-radius: 26px;
  padding: clamp(6px, 8vmin, 14px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  cursor: pointer;
}
.lbl {
  font-size: clamp(9px, 9vmin, 12px);
  font-weight: 700;
  opacity: 0.78;
}
.num {
  font-size: clamp(22px, 28vmin, 42px);
  font-weight: 800;
  line-height: 1;
  color: var(--md-primary);
  font-variant-numeric: tabular-nums;
}
.rst {
  border: none;
  border-radius: 999px;
  padding: clamp(3px, 3.5vmin, 6px) clamp(8px, 8vmin, 14px);
  background: var(--md-surface);
  color: var(--md-on-surface);
  font-size: clamp(9px, 8vmin, 11px);
  font-weight: 700;
  cursor: pointer;
}
            """.trimIndent(),
            jsCode = """
let val = Number(localStorage.getItem('wc_tile_cnt') || 0);
const numEl = document.getElementById('numText');
function render() {
  numEl.textContent = val;
  localStorage.setItem('wc_tile_cnt', String(val));
}
document.getElementById('tileBtn').addEventListener('click', (e) => {
  if (e.target && e.target.id === 'rstBtn') return;
  val++;
  render();
});
document.getElementById('rstBtn').addEventListener('click', (e) => {
  e.stopPropagation();
  val = 0;
  render();
});
render();
            """.trimIndent()
        ),
        WidgetTemplate(
            id = "tpl_breathing",
            title = "Дыхание 4-4-4",
            description = "Карточка для быстрого расслабления с циклом дыхания в ритме Material You.",
            category = "Здоровье",
            sizePreset = WidgetSizePreset.TWO_BY_TWO,
            htmlCode = """
<div class="breath-card" id="breathBtn">
  <div class="b-top">
    <span class="b-tag">Баланс</span>
    <span class="b-step" id="cycleText">Цикл 0</span>
  </div>
  <div class="orb-wrap">
    <div class="orb" id="orbEl">
      <span class="phase" id="phaseText">Вдох</span>
    </div>
  </div>
  <div class="b-hint">Нажмите для шага</div>
</div>
            """.trimIndent(),
            cssCode = """
.breath-card {
  width: 100%;
  height: 100%;
  background: var(--md-tertiary-container);
  color: var(--md-on-tertiary-container);
  border-radius: 26px;
  padding: clamp(8px, 6vmin, 14px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  gap: clamp(4px, 2vmin, 6px);
  cursor: pointer;
}
.b-top {
  width: 100%;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-shrink: 0;
}
.b-tag {
  background: var(--md-surface);
  color: var(--md-tertiary);
  padding: clamp(2px, 1.8vmin, 4px) clamp(8px, 4vmin, 10px);
  border-radius: 999px;
  font-size: clamp(10px, 5.8vmin, 12px);
  font-weight: 700;
}
.b-step { font-size: clamp(10px, 5.8vmin, 12px); font-weight: 700; opacity: 0.85; }
.orb-wrap {
  flex: 1;
  min-height: 0;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
.orb {
  height: 100%;
  max-height: 52vmin;
  width: auto;
  aspect-ratio: 1 / 1;
  flex-shrink: 0;
  border-radius: 50%;
  background: var(--md-tertiary);
  color: var(--md-on-tertiary);
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 0 0 clamp(4px, 3vmin, 8px) rgba(255,255,255,0.28);
  transition: transform 0.35s ease;
}
.orb.hold { transform: scale(1.06); }
.orb.out { transform: scale(0.86); }
.phase { font-size: clamp(12px, 7.5vmin, 15px); font-weight: 800; }
.b-hint { flex-shrink: 0; font-size: clamp(10px, 5.5vmin, 11px); font-weight: 600; opacity: 0.78; }
            """.trimIndent(),
            jsCode = """
const phases = [
  { label: 'Вдох · 4с', cls: '' },
  { label: 'Пауза · 4с', cls: 'hold' },
  { label: 'Выдох · 4с', cls: 'out' }
];
let step = 0;
let cycles = Number(localStorage.getItem('wc_breath_cycles') || 0);
const orbEl = document.getElementById('orbEl');
const phaseEl = document.getElementById('phaseText');
const cycleEl = document.getElementById('cycleText');

function render() {
  const p = phases[step];
  phaseEl.textContent = p.label;
  orbEl.className = 'orb ' + p.cls;
  cycleEl.textContent = `Цикл ${'$'}{cycles}`;
}

document.getElementById('breathBtn').addEventListener('click', () => {
  step = (step + 1) % phases.length;
  if (step === 0) {
    cycles++;
    localStorage.setItem('wc_breath_cycles', String(cycles));
  }
  render();
});
render();
            """.trimIndent()
        ),
        WidgetTemplate(
            id = "tpl_habit_tracker",
            title = "Привычки дня",
            description = "Широкий виджет 4×2 с 4 ежедневными привычками и общей полосой прогресса.",
            category = "Здоровье",
            sizePreset = WidgetSizePreset.FOUR_BY_TWO,
            htmlCode = """
<div class="habits">
  <div class="h-head">
    <span class="h-title">Привычки дня</span>
    <span class="h-count" id="habitScore">0 / 4</span>
  </div>
  <div class="bar-track"><div class="bar-fill" id="habitBar"></div></div>
  <div class="h-grid" id="habitGrid"></div>
</div>
            """.trimIndent(),
            cssCode = """
.habits {
  width: 100%;
  height: 100%;
  background: var(--md-surface-container-low);
  color: var(--md-on-surface);
  border-radius: 26px;
  border: 1px solid var(--md-outline-variant);
  padding: clamp(10px, 6vmin, 14px) clamp(12px, 7vmin, 16px);
  display: flex;
  flex-direction: column;
  gap: clamp(6px, 3vmin, 10px);
}
.h-head { display: flex; justify-content: space-between; align-items: center; flex-shrink: 0; }
.h-title { font-size: clamp(12px, 7vmin, 14px); font-weight: 800; }
.h-count {
  font-size: clamp(11px, 6vmin, 12px);
  font-weight: 800;
  color: var(--md-primary);
  background: var(--md-primary-container);
  padding: 2px 9px;
  border-radius: 999px;
  font-variant-numeric: tabular-nums;
}
.bar-track {
  width: 100%;
  height: 6px;
  border-radius: 999px;
  background: var(--md-surface-container-highest);
  overflow: hidden;
  flex-shrink: 0;
}
.bar-fill {
  height: 100%;
  width: 0%;
  background: var(--md-primary);
  border-radius: 999px;
  transition: width 0.25s ease;
}
.h-grid {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  grid-template-rows: repeat(2, 1fr);
  gap: clamp(6px, 3vmin, 8px);
}
.h-chip {
  border: none;
  border-radius: 16px;
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);
  padding: 0 10px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: clamp(11px, 6.2vmin, 13px);
  font-weight: 700;
  cursor: pointer;
}
.h-chip.done {
  background: var(--md-primary-container);
  color: var(--md-on-primary-container);
}
.h-dot {
  width: 18px;
  height: 18px;
  aspect-ratio: 1 / 1;
  flex-shrink: 0;
  border-radius: 50%;
  border: 2px solid var(--md-outline);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
}
.h-chip.done .h-dot {
  background: var(--md-primary);
  border-color: var(--md-primary);
  color: var(--md-on-primary);
}
            """.trimIndent(),
            jsCode = """
const items = [
  { id: 'water', label: '💧 Вода' },
  { id: 'sport', label: '🏃 Зарядка' },
  { id: 'read', label: '📖 Чтение' },
  { id: 'sleep', label: '😴 Сон 8ч' }
];
let state = JSON.parse(localStorage.getItem('wc_habits_v1') || '{}');
const grid = document.getElementById('habitGrid');
const score = document.getElementById('habitScore');
const bar = document.getElementById('habitBar');

function render() {
  grid.innerHTML = '';
  let doneCount = 0;
  items.forEach(item => {
    const done = !!state[item.id];
    if (done) doneCount++;
    const btn = document.createElement('button');
    btn.className = 'h-chip' + (done ? ' done' : '');
    btn.innerHTML = `<span>${'$'}{item.label}</span><span class="h-dot">${'$'}{done ? '✓' : ''}</span>`;
    btn.addEventListener('click', () => {
      state[item.id] = !state[item.id];
      localStorage.setItem('wc_habits_v1', JSON.stringify(state));
      render();
    });
    grid.appendChild(btn);
  });
  score.textContent = `${'$'}{doneCount} / ${'$'}{items.length}`;
  bar.style.width = `${'$'}{Math.round((doneCount / items.length) * 100)}%`;
}
render();
            """.trimIndent()
        ),
        WidgetTemplate(
            id = "tpl_day_checklist",
            title = "Список дел",
            description = "Интерактивный чек-лист 4×2 с отметкой задач, прогрессом и выбором цвета карточки.",
            category = "Заметки",
            sizePreset = WidgetSizePreset.FOUR_BY_TWO,
            htmlCode = """
<div class="todo-card" id="todoCard">
  <div class="todo-top">
    <span class="todo-title" id="todoStatus">Задачи · 1/3</span>
    <div class="dots">
      <button class="dot p1" data-tone="primary"></button>
      <button class="dot p2" data-tone="secondary"></button>
      <button class="dot p3" data-tone="tertiary"></button>
    </div>
  </div>
  <div class="todo-list" id="todoList"></div>
</div>
            """.trimIndent(),
            cssCode = """
.todo-card {
  width: 100%;
  height: 100%;
  background: var(--md-secondary-container);
  color: var(--md-on-secondary-container);
  border-radius: 26px;
  padding: clamp(10px, 6vmin, 14px) clamp(12px, 7vmin, 16px);
  display: flex;
  flex-direction: column;
  gap: clamp(6px, 3vmin, 10px);
}
.todo-top { display: flex; justify-content: space-between; align-items: center; flex-shrink: 0; }
.todo-title { font-size: clamp(12px, 7vmin, 14px); font-weight: 800; }
.dots { display: flex; gap: 6px; }
.dot {
  width: 16px;
  height: 16px;
  aspect-ratio: 1 / 1;
  flex-shrink: 0;
  border-radius: 50%;
  border: 2px solid var(--md-surface);
  cursor: pointer;
}
.dot.p1 { background: var(--md-primary); }
.dot.p2 { background: var(--md-secondary); }
.dot.p3 { background: var(--md-tertiary); }
.todo-list {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 5px;
}
.todo-row {
  flex: 1;
  border: none;
  border-radius: 14px;
  background: rgba(255,255,255,0.45);
  color: inherit;
  padding: 0 10px;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: clamp(11px, 6.2vmin, 13px);
  font-weight: 600;
  text-align: left;
  cursor: pointer;
}
.todo-box {
  width: 16px;
  height: 16px;
  aspect-ratio: 1 / 1;
  flex-shrink: 0;
  border-radius: 6px;
  border: 2px solid currentColor;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 800;
}
.todo-row.done { opacity: 0.6; text-decoration: line-through; }
.todo-row.done .todo-box {
  background: var(--md-primary);
  border-color: var(--md-primary);
  color: var(--md-on-primary);
}
            """.trimIndent(),
            jsCode = """
const defaults = [
  { text: 'Проверить почту и план дня', done: true },
  { text: 'Сделать 25 минут глубокого фокуса', done: false },
  { text: 'Прогулка вечером 30 минут', done: false }
];
let tasks = JSON.parse(localStorage.getItem('wc_todo_v1') || 'null') || defaults;
const card = document.getElementById('todoCard');
const listEl = document.getElementById('todoList');
const statusEl = document.getElementById('todoStatus');

function applyTone(tone) {
  localStorage.setItem('wc_todo_tone', tone);
  if (tone === 'primary') {
    card.style.background = 'var(--md-primary-container)';
    card.style.color = 'var(--md-on-primary-container)';
  } else if (tone === 'tertiary') {
    card.style.background = 'var(--md-tertiary-container)';
    card.style.color = 'var(--md-on-tertiary-container)';
  } else {
    card.style.background = 'var(--md-secondary-container)';
    card.style.color = 'var(--md-on-secondary-container)';
  }
}

function render() {
  listEl.innerHTML = '';
  let doneCount = 0;
  tasks.forEach((t, idx) => {
    if (t.done) doneCount++;
    const btn = document.createElement('button');
    btn.className = 'todo-row' + (t.done ? ' done' : '');
    btn.innerHTML = `<span class="todo-box">${'$'}{t.done ? '✓' : ''}</span><span>${'$'}{t.text}</span>`;
    btn.addEventListener('click', () => {
      tasks[idx].done = !tasks[idx].done;
      localStorage.setItem('wc_todo_v1', JSON.stringify(tasks));
      render();
    });
    listEl.appendChild(btn);
  });
  statusEl.textContent = `Задачи · ${'$'}{doneCount}/${'$'}{tasks.length}`;
}

applyTone(localStorage.getItem('wc_todo_tone') || 'secondary');
document.querySelectorAll('.dot').forEach(dot => {
  dot.addEventListener('click', () => applyTone(dot.dataset.tone));
});
render();
            """.trimIndent()
        ),
        WidgetTemplate(
            id = "tpl_calculator",
            title = "Калькулятор",
            description = "Аккуратный калькулятор Material You 4×4 с ровной сеткой и быстрым подсчётом.",
            category = "Инструменты",
            sizePreset = WidgetSizePreset.FOUR_BY_FOUR,
            htmlCode = """
<div class="calc">
  <div class="screen">
    <div class="expr" id="exprText">0</div>
    <div class="res" id="resText">0</div>
  </div>
  <div class="grid" id="keysGrid"></div>
</div>
            """.trimIndent(),
            cssCode = """
.calc {
  width: 100%;
  height: 100%;
  background: var(--md-surface-container);
  color: var(--md-on-surface);
  border-radius: 26px;
  padding: 3.5vmin;
  display: flex;
  flex-direction: column;
  gap: 2.5vmin;
}
.screen {
  background: var(--md-surface-container-highest);
  border-radius: 4.5vmin;
  padding: 2.2vmin 3.5vmin;
  text-align: right;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.expr {
  font-size: 3.6vmin;
  line-height: 1.2;
  color: var(--md-on-surface-variant);
  min-height: 4.4vmin;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.res {
  font-size: 8.2vmin;
  font-weight: 800;
  line-height: 1.15;
  font-variant-numeric: tabular-nums;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.grid {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  grid-template-rows: repeat(5, minmax(0, 1fr));
  gap: 2vmin;
}
.k {
  border: none;
  border-radius: 3.6vmin;
  padding: 0;
  margin: 0;
  font-size: 4.8vmin;
  line-height: 1;
  font-weight: 700;
  background: var(--md-surface-container-lowest);
  color: var(--md-on-surface);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  touch-action: manipulation;
  user-select: none;
}
.k.op { background: var(--md-secondary-container); color: var(--md-on-secondary-container); }
.k.eq { background: var(--md-primary); color: var(--md-on-primary); }
.k.clr { background: var(--md-tertiary-container); color: var(--md-on-tertiary-container); }
            """.trimIndent(),
            jsCode = """
const keys = [
  'C', '(', ')', '/',
  '7', '8', '9', '*',
  '4', '5', '6', '-',
  '1', '2', '3', '+',
  '0', '.', '⌫', '='
];
const ops = ['/', '*', '-', '+'];
let saved = {};
try { saved = JSON.parse(localStorage.getItem('wc_calc_v2') || '{}'); } catch (e) {}
let expr = typeof saved.expr === 'string' ? saved.expr : '';
let res = typeof saved.res === 'string' ? saved.res : '0';
let justEvaluated = !!saved.justEvaluated;

const exprEl = document.getElementById('exprText');
const resEl = document.getElementById('resText');
const grid = document.getElementById('keysGrid');

function saveState() {
  try {
    localStorage.setItem('wc_calc_v2', JSON.stringify({ expr, res, justEvaluated }));
  } catch (e) {}
}

function tokenize(str) {
  const tokens = [];
  let i = 0;
  while (i < str.length) {
    const ch = str[i];
    if (ch === ' ') { i++; continue; }
    if ((ch >= '0' && ch <= '9') || ch === '.') {
      let num = '';
      let dots = 0;
      while (i < str.length && ((str[i] >= '0' && str[i] <= '9') || str[i] === '.')) {
        if (str[i] === '.') dots++;
        if (dots > 1) return null;
        num += str[i++];
      }
      const val = parseFloat(num);
      if (Number.isNaN(val)) return null;
      tokens.push({ type: 'num', val });
    } else if ('+-*/()'.indexOf(ch) >= 0) {
      tokens.push({ type: 'op', val: ch });
      i++;
    } else {
      return null;
    }
  }
  return tokens;
}

function evalExpression(str) {
  const tokens = tokenize(str);
  if (!tokens || tokens.length === 0) return 'Ошибка';
  let pos = 0;
  function peek() { return tokens[pos]; }
  function consume() { return tokens[pos++]; }

  function parseExpr() {
    let left = parseTerm();
    while (peek() && peek().type === 'op' && (peek().val === '+' || peek().val === '-')) {
      const op = consume().val;
      const right = parseTerm();
      left = op === '+' ? left + right : left - right;
    }
    return left;
  }

  function parseTerm() {
    let left = parseFactor();
    while (peek() && peek().type === 'op' && (peek().val === '*' || peek().val === '/')) {
      const op = consume().val;
      const right = parseFactor();
      if (op === '/') {
        if (right === 0) throw new Error('div0');
        left = left / right;
      } else {
        left = left * right;
      }
    }
    return left;
  }

  function parseFactor() {
    const tok = peek();
    if (!tok) throw new Error('eof');
    if (tok.type === 'op' && (tok.val === '+' || tok.val === '-')) {
      consume();
      const v = parseFactor();
      return tok.val === '-' ? -v : v;
    }
    if (tok.type === 'op' && tok.val === '(') {
      consume();
      const v = parseExpr();
      const close = consume();
      if (!close || close.val !== ')') throw new Error('paren');
      return v;
    }
    if (tok.type === 'num') {
      consume();
      return tok.val;
    }
    throw new Error('unexpected');
  }

  try {
    const out = parseExpr();
    if (pos !== tokens.length || !Number.isFinite(out)) return 'Ошибка';
    const rounded = Math.round(out * 1e8) / 1e8;
    return Object.is(rounded, -0) ? '0' : String(rounded);
  } catch (e) {
    return 'Ошибка';
  }
}

function updateDisplay() {
  exprEl.textContent = expr || '0';
  resEl.textContent = res || '0';
  saveState();
}

function pressKey(k) {
  if (k === 'C') {
    expr = '';
    res = '0';
    justEvaluated = false;
  } else if (k === '⌫') {
    if (justEvaluated) {
      expr = '';
      res = '0';
      justEvaluated = false;
    } else {
      expr = expr.slice(0, -1);
    }
  } else if (k === '=') {
    const out = evalExpression(expr || '0');
    res = out;
    if (out !== 'Ошибка') {
      expr = out;
      justEvaluated = true;
    } else {
      justEvaluated = false;
    }
  } else {
    if (justEvaluated) {
      if (ops.indexOf(k) >= 0) {
        justEvaluated = false;
      } else {
        expr = '';
        justEvaluated = false;
      }
    }
    const last = expr.slice(-1);
    if (ops.indexOf(k) >= 0 && ops.indexOf(last) >= 0) {
      expr = expr.slice(0, -1) + k;
    } else {
      expr += k;
    }
  }
  updateDisplay();
}

keys.forEach(k => {
  const btn = document.createElement('button');
  btn.type = 'button';
  btn.textContent = k;
  btn.className = 'k' + (k === '=' ? ' eq' : k === 'C' ? ' clr' : ['/', '*', '-', '+', '(', ')'].includes(k) ? ' op' : '');
  btn.addEventListener('click', () => pressKey(k));
  grid.appendChild(btn);
});

updateDisplay();
            """.trimIndent()
        ),
        WidgetTemplate(
            id = "tpl_php_day_progress",
            title = "PHP Сводка дня",
            description = "Виджет на PHP: рассчитывает прогресс дня, недели и обратный отсчёт с помощью date() и <?= ?>.",
            category = "PHP",
            sizePreset = WidgetSizePreset.FOUR_BY_TWO,
            refreshInterval = WidgetRefreshInterval.EVERY_MINUTE,
            phpCode = """
<?php
${'$'}hour = (int) date('G');
${'$'}minute = (int) date('i');
${'$'}dayPct = (int) round(((${'$'}hour * 60 + ${'$'}minute) / 1440) * 100);
${'$'}daysLeft = (int) date('t') - (int) date('j');

${'$'}greeting = matchLabel(${'$'}hour);
function matchLabel(${'$'}h) {
    if (${'$'}h < 6) return 'Ночной режим';
    if (${'$'}h < 12) return 'Доброе утро';
    if (${'$'}h < 18) return 'Добрый день';
    return 'Добрый вечер';
}

${'$'}stats = [
    ['label' => 'День', 'val' => ${'$'}dayPct . '%'],
    ['label' => 'Неделя', 'val' => '#' . date('W')],
    ['label' => 'До конца мес.', 'val' => ${'$'}daysLeft . ' дн.']
];
            """.trimIndent(),
            htmlCode = """
<div class="php-card">
  <div class="php-top">
    <div>
      <div class="php-greet"><?= htmlspecialchars(${'$'}greeting) ?></div>
      <div class="php-date"><?= date('l, j M') ?></div>
    </div>
    <span class="php-pill">PHP <?= date('H:i') ?></span>
  </div>
  <div class="php-bar"><div class="php-fill" style="width: <?= ${'$'}dayPct ?>%"></div></div>
  <div class="php-grid">
    <?php foreach (${'$'}stats as ${'$'}item): ?>
      <div class="php-stat">
        <span class="s-val"><?= htmlspecialchars(${'$'}item['val']) ?></span>
        <span class="s-lbl"><?= htmlspecialchars(${'$'}item['label']) ?></span>
      </div>
    <?php endforeach; ?>
  </div>
</div>
            """.trimIndent(),
            cssCode = """
.php-card {
  width: 100%;
  height: 100%;
  background: var(--md-primary-container);
  color: var(--md-on-primary-container);
  border-radius: 26px;
  padding: clamp(10px, 6vmin, 14px) clamp(12px, 7vmin, 16px);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: clamp(6px, 3vmin, 10px);
}
.php-top { display: flex; justify-content: space-between; align-items: flex-start; gap: 8px; }
.php-greet { font-size: clamp(13px, 7.5vmin, 16px); font-weight: 800; line-height: 1.15; }
.php-date { font-size: clamp(10px, 5.5vmin, 12px); opacity: 0.8; margin-top: 2px; }
.php-pill {
  flex-shrink: 0;
  background: var(--md-primary);
  color: var(--md-on-primary);
  border-radius: 999px;
  padding: 4px 10px;
  font-size: clamp(10px, 5.5vmin, 12px);
  font-weight: 800;
  font-variant-numeric: tabular-nums;
}
.php-bar {
  width: 100%;
  height: 7px;
  border-radius: 999px;
  background: rgba(0, 0, 0, 0.12);
  overflow: hidden;
}
.php-fill {
  height: 100%;
  background: var(--md-primary);
  border-radius: 999px;
}
.php-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}
.php-stat {
  background: var(--md-surface);
  color: var(--md-on-surface);
  border-radius: 14px;
  padding: 6px 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}
.s-val { font-size: clamp(12px, 6.8vmin, 15px); font-weight: 800; color: var(--md-primary); }
.s-lbl { font-size: clamp(9px, 4.8vmin, 10px); color: var(--md-on-surface-variant); margin-top: 1px; }
            """.trimIndent(),
            jsCode = ""
        )
    )
}
