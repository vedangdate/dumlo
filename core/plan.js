// Workout plans: the data format, the checks on it, and the built-in planner.
// No page code in here, so any app can use it. Needs moves.js first.
const clamp = (n, a, b) => Math.min(b, Math.max(a, n));
const sum = a => a.reduce((x, y) => x + y, 0);
const uid = p => p + "-" + Date.now().toString(36) + Math.random().toString(36).slice(2, 6);
const move = n => LIB[String(n).toLowerCase()];

/* plan  = {id, title, note, blocks:[{name, lead, rounds, gap, items:[{n, s, r, tip}]}]}
 lead  = break before the block, gap = break between rounds, s = work seconds, r = rest after it */
const I = (n, s, r = 0) => ({n, s, r});
// Turns a plan into the flat list of timed periods that the timer walks through.
function periods(plan) {
  const out = [];
  plan.blocks.forEach((b, bi) => {
    for (let k = 0; k < b.rounds; k++) {
      const brk = k ? b.gap : b.lead;
      if (brk) out.push({k:"rest", s:brk, b:bi, brk:k ? "round" : "block", round:k});
      b.items.forEach((it, i) => {
        out.push({k:"work", s:it.s, n:it.n, tip:it.tip || move(it.n)?.tip || "", b:bi, round:k});
        if (it.r && i < b.items.length - 1) out.push({k:"rest", s:it.r, b:bi, round:k});
      });
    }
  });
  return out;
}
const total = plan => sum(periods(plan).map(p => p.s));
// Checks and tidies anything that came from Claude or from storage.
function tidy(raw) {
  const num = (v, a, b, d) => clamp(Math.round((Number.isFinite(+v) ? +v : d) / 5) * 5, a, b), str = (v, n) => String(v ?? "").trim().slice(0, n);
  const blocks = (Array.isArray(raw?.blocks) ? raw.blocks : []).slice(0, 8).map(b => ({
    name: str(b?.name, 30) || "Block", lead: num(b?.lead, 0, 180, 30), gap: num(b?.gap, 0, 180, 45), rounds: clamp(Math.round(+b?.rounds) || 1, 1, 8),
    items: (Array.isArray(b?.items) ? b.items : []).slice(0, 14).map(i => ({n: move(str(i?.n, 40))?.n || str(i?.n, 40), s: num(i?.s, 10, 300, 40), r: num(i?.r, 0, 120, 15), ...(i?.tip && !move(i.n) ? {tip: str(i.tip, 180)} : {})})).filter(i => i.n),
  })).filter(b => b.items.length);
  if (!blocks.length) throw {code: "bad_plan"};
  blocks[0].lead = 0;
  const plan = {id: str(raw.id, 40) || uid("plan"), kind: "plan", title: str(raw.title, 50) || "Workout", note: str(raw.note, 220), blocks};
  while (total(plan) > 120 * 60 && blocks.some(b => b.rounds > 1)) blocks.forEach(b => b.rounds > 1 && b.rounds--);
  return plan;
}
const longest = b => b.rounds > 1 && b.name !== "Stretch" ? 60 : 120; // longest work period worth stretching to
// Nudges the work periods until the whole plan lasts the minutes asked for.
function fit(plan, minutes) {
  const want = minutes * 60;
  for (let n = 0, i = 0; n < 600; n++, i++) {
    const diff = want - total(plan);
    const all = plan.blocks.flatMap(b => b.items.map(it => ({b, it}))), {b, it} = all[i % all.length], step = diff > 0 ? 5 : -5;
    if (Math.abs(diff) < 5) break;
    if (Math.abs(diff) < 5 * b.rounds) { if (all.every(x => Math.abs(diff) < 5 * x.b.rounds)) break; continue; }
    const max = longest(b), next = it.s + step;
    if (next >= 20 && next <= max) it.s = next;
    else if (all.every(x => (step > 0 ? x.it.s >= longest(x.b) : x.it.s <= 20))) {
      const big = [...plan.blocks].sort((x, y) => y.rounds * y.items.length - x.rounds * x.items.length)[0];
      if (step > 0 && big.rounds < 8) big.rounds++; else if (step < 0 && big.rounds > 1) big.rounds--; else break;
    }
  }
  return plan;
}
// The built-in planner. It needs no connection, so the app always has a workout to offer.
const PICK = {
  Shoulders:["Knee push-ups","Shoulder taps","Y raises","Glute bridges","Wall slides","Dead bugs"],
  Core:["Dead bugs","Bird dogs","Knee plank","Glute bridges","Shoulder taps","Slow squats"],
  Legs:["Chair squats","Glute bridges","Reverse lunges","Calf raises","Bird dogs","Side leg lifts"],
  "Whole body":["Chair squats","Knee push-ups","Glute bridges","Y raises","Dead bugs","Reverse lunges"],
};
function build(minutes, focus, effort) {
  const easy = effort !== "Moderate", blocks = [], stretchOnly = focus === "Stretch only";
  const st = ["Cat and cow","Child's pose","Lying twist","Figure four stretch","Seated forward fold","Cross-body shoulder stretch","Overhead triceps stretch","Chest opener","Standing quad stretch","Neck stretch","Calf stretch"];
  const w = clamp(Math.round(minutes * .15), 2, 7), s = stretchOnly ? minutes - 2 : clamp(Math.round(minutes * .2), 2, 10), c = !stretchOnly && minutes >= 25 ? Math.round(minutes * .17) : 0;
  blocks.push({name:"Warm-up", lead:0, rounds:1, gap:0, items:(stretchOnly ? ["March on the spot","Shoulder rolls"] : ["March on the spot","Arm circles","Shoulder rolls","Slow squats","Hip circles"].slice(0, clamp(w, 2, 5))).map(n => I(n, 60))});
  if (!stretchOnly) {
    const list = PICK[focus] || PICK.Shoulders, room = (minutes - w - s - c) * 60, n = room < 500 ? 4 : room < 900 ? 5 : 6;
    blocks.push({name:"Strength", lead:30, gap:60, rounds:clamp(Math.round(room / (n * (easy ? 60 : 55) + 40)), 1, 8), items:list.slice(0, n).map(x => I(x, 40, easy ? 20 : 15))});
    if (c) blocks.push({name:"Conditioning", lead:45, gap:20, rounds:Math.max(1, Math.round(c * 60 / 220)), items:["Step jacks","Standing punches","Side steps","Heel digs"].map(x => I(x, 35, easy ? 20 : 15))});
  }
  blocks.push({name:"Stretch", lead:20, gap:stretchOnly ? 20 : 0, rounds:stretchOnly ? Math.max(1, Math.round(minutes / 15)) : 1, items:st.slice(0, clamp(Math.round(s * .95), 2, st.length)).map(n => I(n, 50, 10))});
  return fit({id:uid("plan"), kind:"plan", title:(stretchOnly ? "Stretch" : focus) + ", " + minutes + " min", note:"", blocks}, minutes);
}
