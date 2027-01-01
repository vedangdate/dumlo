// Writes the app's list of moves from core/moves.js, so the page and the app never drift apart.
// Run: node android/gen-moves.js   (add --check to only compare)
const fs = require("fs"), path = require("path"), root = path.join(__dirname, "..");
const MOVES = new Function(fs.readFileSync(path.join(root, "core/moves.js"), "utf8") + ";return MOVES")();
const s = JSON.stringify, out = path.join(__dirname, "app/src/main/kotlin/app/dumlo/MoveData.kt");
const row = ([n, g, tip, p, o = {}]) => {
  const x = [];
  if (o.f) x.push("front = true"); if (o.shrug) x.push("shrug = true"); if (o.sides) x.push("sides = true");
  if (o.wall) x.push("wall = true"); if (o.chair) x.push("chair = true"); if (o.toes) x.push("toes = true");
  if (o.bend) x.push(`bend = floatArrayOf(${o.bend.map(v => v + "f")})`); if (o.look) x.push(`look = floatArrayOf(${o.look.map(v => v + "f")})`);
  if (o.alt) x.push(`alt = listOf(${o.alt.map(s).join(", ")})`);
  return `    Move(${s(n)}, ${s(g)}, ${s(tip)},\n        listOf(${p.map(q => `floatArrayOf(${q.map(v => v + "f").join(", ")})`).join(", ")})${x.length ? ",\n        " + x.join(", ") : ""}),`;
};
const text = `// Made by android/gen-moves.js from core/moves.js. Change that file, not this one.\npackage app.dumlo\n\ninternal val MOVE_DATA = listOf(\n${MOVES.map(row).join("\n")}\n)\n`;
if (process.argv[2] === "--check") { if (fs.readFileSync(out, "utf8") !== text) { console.error("MoveData.kt is out of date: run node android/gen-moves.js"); process.exit(1); } console.log("moves match"); }
else { fs.writeFileSync(out, text); console.log(MOVES.length + " moves written"); }
