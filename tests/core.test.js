const test = require("node:test"), assert = require("node:assert/strict");
const {core, sample} = require("./load"), C = core();
const plan = C.tidy(sample().plan);
// a clock that only moves when told to
const rig = (p = plan) => { let t = 1e6; const log = []; const w = new C.WorkoutTimer(p, (e, d) => log.push([e, d?.n ?? d?.k ?? d]), () => t); return {w, log, go(s, step = .2) { for (let n = Math.round(s / step); n--;) { t += step * 1000; w.tick(); } }, sleep(s) { t += s * 1000; w.tick(); }}; };

test("built-in planner hits the minutes asked for, with known moves", () => {
  for (const m of [10, 20, 30, 45, 60]) for (const f of ["Shoulders", "Core", "Legs", "Whole body", "Stretch only"]) for (const e of ["Gentle", "Moderate"]) {
    const p = C.build(m, f, e); assert.ok(Math.abs(C.total(p) - m * 60) <= 30, `${m} ${f} ${e}: ${C.total(p) / 60}`);
    p.blocks.forEach(b => b.items.forEach(i => assert.ok(C.LIB[i.n.toLowerCase()], i.n)));
  }
});
test("every move has a drawing with real numbers, and its swaps exist", () => {
  for (const m of Object.values(C.LIB)) { assert.ok(!/NaN|undefined/.test(C.figure(m)), m.n); (m.alt || []).forEach(a => assert.ok(C.LIB[a.toLowerCase()], a)); }
});
test("a whole workout ends exactly on time, and calls every move once", () => {
  const r = rig(), secs = C.total(plan) + 10; r.go(secs - .4); assert.ok(!r.w.over); r.go(.6); assert.ok(r.w.over);
  assert.equal(r.log.filter(x => x[0] === "enter").length, r.w.ps.length - 1);
  assert.equal(r.log.filter(x => x[0] === "count").length, r.w.ps.length * 3);
  assert.equal(r.log.filter(x => x[0] === "sides").length, 2);
});
test("stays right after a long sleep, and announces only where it is now", () => {
  const a = rig(), b = rig(); a.go(200); b.go(20); b.log.length = 0; b.sleep(180);
  assert.equal(a.w.i, b.w.i); assert.equal(a.w.secs(), b.w.secs()); assert.equal(b.log.length, 1); assert.equal(b.log[0][0], "late");
});
test("sleeping past the end finishes the workout", () => { const r = rig(); r.sleep(99999); assert.ok(r.w.over); assert.deepEqual(r.log, [["done", undefined]]); });
test("pause holds the count for as long as it lasts", () => {
  const r = rig(); r.go(30); const s = r.w.secs(), i = r.w.i; r.w.pause(); r.go(500, 1); assert.equal(r.w.secs(), s); r.w.resume(); assert.equal(r.w.i, i); assert.equal(r.w.secs(), s); r.go(5); assert.equal(r.w.secs(), s - 5);
});
test("skip, back, add time and swap", () => {
  const r = rig(); r.w.skip(); assert.equal(r.w.now.n, "March on the spot"); r.go(10); r.w.back(); assert.equal(r.w.now.n, "March on the spot"); assert.equal(r.w.secs(), 60);
  r.w.skip(); assert.equal(r.w.now.n, "Hip circles"); assert.ok(r.w.skipped["March on the spot"]); r.go(1); r.w.back(); assert.equal(r.w.now.n, "March on the spot");
  r.w.add(15); assert.equal(r.w.secs(), 75); r.go(5); assert.equal(r.w.secs(), 70);
  while (r.w.now.n !== "Chair squats") r.w.skip(); r.w.swap("Glute bridges"); assert.equal(r.w.ps.filter(p => p.n === "Chair squats").length, 0); assert.equal(r.w.ps.filter(p => p.n === "Glute bridges").length, 2);
});
test("saved and restored at the same second", () => { const r = rig(); r.go(77); const s = JSON.parse(JSON.stringify(r.w.save())), w = C.WorkoutTimer.restore(s, () => {}, () => 5e9); assert.equal(w.secs(), r.w.secs()); assert.equal(w.now.n, r.w.now.n); });
test("skipping the last move finishes", () => { const r = rig(); while (!r.w.over) r.w.skip(); assert.equal(r.log.at(-1)[0], "done"); });
test("no shared name clashes with one the browser won't give up", () => {
  const all = ["moves", "plan", "timer"].map(f => require("fs").readFileSync(`core/${f}.js`, "utf8")).join("\n"), names = [...all.matchAll(/^(?:const|let|class) (\w+)/gm)].map(m => m[1]);
  for (const n of ["top", "window", "document", "location"]) assert.ok(!names.includes(n), n + " stops the page from starting");
});
test("spoken lines are short", () => {
  assert.equal(C.spoken(90), "a minute and a half"); assert.equal(C.spoken(75), "1 minute 15"); assert.equal(C.spoken(1), "1 second");
  const r = rig(); do { assert.ok(r.w.line().split(" ").length <= 18, r.w.line()); r.w.skip(); } while (!r.w.over);
});
test("odd plans from outside are tidied or refused", () => {
  assert.throws(() => C.tidy({})); assert.throws(() => C.tidy(null)); assert.throws(() => C.tidy({blocks: [{items: []}]}));
  const p = C.tidy({title: "x".repeat(99), blocks: [{name: "A", rounds: 99, items: [{n: "knee PUSH-UPS", s: "9999", r: -4}, {n: "", s: 5}, {n: "<img>", s: "abc"}]}]});
  assert.equal(p.title.length, 50); assert.equal(p.blocks[0].items.length, 2); assert.equal(p.blocks[0].items[0].n, "Knee push-ups"); assert.equal(p.blocks[0].items[0].s, 300); assert.ok(C.total(p) <= 7200);
});
