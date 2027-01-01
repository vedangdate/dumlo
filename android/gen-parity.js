// Writes what the page's core does (plans, timer, spoken lines) for the app's tests to compare with.
// Run: node android/gen-parity.js   (add --check to only compare)
const fs = require("fs"), path = require("path"), root = path.join(__dirname, "..");
const C = new Function(["moves", "plan", "timer"].map(f => fs.readFileSync(path.join(root, `core/${f}.js`), "utf8")).join("\n") + ";return {build,total,tidy,periods,WorkoutTimer,LIB}")();
const out = path.join(__dirname, "app/src/test/resources/parity.txt"), lines = [];
const show = p => p.blocks.map(b => `${b.name}/${b.lead}/${b.rounds}/${b.gap}:` + b.items.map(i => `${i.n},${i.s},${i.r}`).join(";")).join("|");
for (const m of [10, 20, 30, 45, 60]) for (const f of ["Whole body", "Shoulders", "Core", "Legs", "Stretch only"]) for (const e of ["Gentle", "Moderate"]) { const p = C.build(m, f, e); lines.push(`plan ${m} ${f} ${e} = ${C.total(p)} ${p.title} ${show(p)}`); }
let t = 0; const p = C.build(30, "Whole body", "Moderate"), say = {enter: w => w.line(), late: w => w.again(), ten: w => w.tenLine()};
const w = new C.WorkoutTimer(p, e => lines.push(`${t} ${e} ${w.i} ${w.secs()} ${w.totalLeft()} ${say[e]?.(w) ?? ""}`.trim()), () => t);
const go = s => { for (let n = s * 4; n--;) { t += 250; w.tick(); } };
go(75); w.pause(); go(40); w.resume(); go(20); w.skip(); go(5); w.back(); w.add(15); go(100); t += 190000; w.tick(); w.swap("Wall slides"); w.back(); go(30); w.back(); go(2); w.skip(); go(6); w.skip(); go(3); w.skip(); lines.push("again " + w.again()); go(3000);
lines.push("skipped " + Object.keys(w.skipped).join(","));
const text = lines.join("\n") + "\n";
if (process.argv[2] === "--check") { if (fs.readFileSync(out, "utf8") !== text) { console.error("parity.txt is out of date: run node android/gen-parity.js"); process.exit(1); } console.log("parity file matches"); }
else { fs.writeFileSync(out, text); console.log(lines.length + " lines written"); }
