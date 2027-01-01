// Copies the shared core and the page into dist/, ready to publish. No bundling.
// node build.js [workout file] [folder]
const fs = require("fs"), path = require("path"), mine = "web/my-workout.js";
const own = process.argv[2] || (fs.existsSync(mine) ? mine : "web/my-workout.sample.js"), to = process.argv[3] || "dist";
fs.mkdirSync(to, {recursive: true});
for (const f of ["core/moves.js", "core/plan.js", "core/timer.js", "web/index.html", "web/style.css", "web/app.js"]) fs.copyFileSync(f, path.join(to, path.basename(f)));
fs.copyFileSync(own, path.join(to, "my-workout.js"));
console.log(to + " is ready, with", own);
