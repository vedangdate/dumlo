// The workout clock. It knows nothing about pages, sound or storage: give it a plan, call tick()
// a few times a second, and it reports what happened through on(event, detail).
// Needs moves.js and plan.js first.
//
// Events: "enter" a period began, "late" a period began while nobody was looking (background, sleep),
//         "count" 3, 2, 1, "sides" change sides now, "half" halfway, "ten" ten seconds left, "done" the plan is over.
const spoken = s => { // a length of time, as a person would say it
  const m = Math.floor(s / 60), r = s % 60;
  if (!m) return s === 1 ? "1 second" : s + " seconds";
  if (r === 30) return m === 1 ? "a minute and a half" : m + " and a half minutes";
  return m + (m === 1 ? " minute" : " minutes") + (r ? " " + r : "");
};
class WorkoutTimer {
  constructor(plan, on = () => {}, clock = () => Date.now()) {
    Object.assign(this, {plan: JSON.parse(JSON.stringify(plan)), on, clock, i: 0, paused: false, left: 0, skipped: {}, last: 99});
    this.ps = [{k: "ready", s: 10, b: 0, round: 0}, ...periods(plan)];
    // "end" is the moment this period ends. The count is always worked out from it, so it stays
    // right however rarely the app gets to run.
    this.end = clock() + 10000; this.mark();
  }
  static restore(saved, on, clock) {
    const t = new WorkoutTimer(saved.plan, on, clock);
    t.ps = saved.ps; t.i = clamp(saved.i, 0, t.ps.length - 1); t.skipped = saved.skipped || {}; t.end = t.clock() + saved.left; t.mark(); return t;
  }
  save() { return {plan: this.plan, ps: this.ps, i: this.i, left: this.ms(), skipped: this.skipped, at: this.clock()}; }
  mark() { this.last = this.secs() + 1; }
  ms() { return Math.max(0, this.paused ? this.left : this.end - this.clock()); }
  secs() { return Math.ceil(this.ms() / 1000); }
  get now() { return this.ps[this.i]; }
  next(from = this.i) { return this.ps.slice(from).find(p => p.k === "work"); }   // the move now, or the one after this rest
  totalLeft() { return this.secs() + sum(this.ps.slice(this.i + 1).map(p => p.s)); }
  done() { return sum(this.ps.slice(1, this.i).map(p => p.s)) + (this.i ? this.now.s - this.secs() : 0); } // seconds of the plan behind us
  tick() { // returns true when the screen needs drawing again
    if (this.paused || this.over) return false;
    const now = this.clock(); let late = -1;
    while (now >= this.end) {
      if (this.i >= this.ps.length - 1) { this.over = true; this.on("done"); return true; }
      late = now - this.end; this.i++; this.end += this.now.s * 1000;
    }
    const left = this.secs(), p = this.now, moved = late >= 0;
    if (moved) this.on(late > 2500 ? "late" : "enter", p);
    else if (left !== this.last) {
      const hit = t => left <= t && this.last > t && this.last - left < 3, half = Math.floor(p.s / 2);
      if (left <= 3 && left > 0) this.on("count", left);
      if (p.k === "work" && move(p.n)?.sides && hit(half)) this.on("sides", p);
      else if (p.k === "work" && p.s >= 60 && hit(half)) this.on("half", p);
      else if (p.s >= 30 && hit(10)) this.on("ten", p);
    }
    const draw = moved || left !== this.last; this.last = left; return draw;
  }
  pause() { if (this.paused) return; this.left = this.ms(); this.paused = true; }
  resume() { if (!this.paused) return; this.end = this.clock() + this.left; this.paused = false; this.mark(); }
  jump(i) {
    if (i >= this.ps.length) { this.i = this.ps.length - 1; this.end = this.clock(); this.paused = false; this.over = true; return this.on("done"); }
    this.i = Math.max(0, i); this.paused = false; this.end = this.clock() + this.now.s * 1000; this.mark(); this.on("enter", this.now);
  }
  skip() { const p = this.now; if (p.k === "work" && this.secs() > p.s / 2) this.skipped[p.n] = 1; this.jump(this.i + 1); }
  back() { // start this move again, or go to the one before if this has only just begun
    const p = this.now; if (p.k === "work" && p.s - this.secs() > 3) return this.jump(this.i);
    for (let i = this.i - 1; i >= 0; i--) if (this.ps[i].k === "work") return this.jump(i);
    this.jump(0);
  }
  add(s) { if (this.paused) this.left += s * 1000; else this.end += s * 1000; this.now.s += s; this.mark(); }
  swap(name) { const old = this.next()?.n; this.ps.forEach((p, i) => { if (i >= this.i && p.k === "work" && p.n === old) { p.n = name; p.tip = move(name)?.tip || ""; } }); }
  // What to say when a period begins, and when someone asks "what was that again?"
  line() {
    const p = this.now, n = this.next(), prev = this.ps[this.i - 1], b = this.plan.blocks[p.b];
    if (p.k === "ready") return `Get ready. First, ${n.n}.`;
    if (p.k === "work") return `${prev?.k === "work" ? "Switch." : "Go."} ${p.n}, ${spoken(p.s)}.`;
    if (p.brk === "block") return `${this.plan.blocks[p.b - 1] ? this.plan.blocks[p.b - 1].name + " done. " : ""}Break, ${spoken(p.s)}. Next, ${n.n}.`;
    if (p.brk === "round") return `Round ${p.round} of ${b.rounds} done. Break, ${spoken(p.s)}. Next, ${n.n}.`;
    return p.s <= 12 ? `Next, ${n.n}.` : `Rest, ${spoken(p.s)}. Next, ${n.n}.`;
  }
  again() {
    const p = this.now, n = this.next(), t = spoken(this.secs());
    return p.k === "work" ? `${p.n}. ${t} left.` : `${p.k === "ready" ? "Get ready" : "Rest"}. ${n.n} in ${t}.`;
  }
  tenLine() { const p = this.now, nx = this.ps[this.i + 1]; return p.k !== "work" ? "10 seconds. Get ready." : nx?.k === "work" ? `10 seconds. Next, ${nx.n}.` : "10 seconds."; }
}
