// Copies the shared core and the page into dist/, ready to publish. No bundling.
const fs = require("fs"), own = fs.existsSync("web/my-workout.js") ? "web/my-workout.js" : "web/my-workout.sample.js";
fs.mkdirSync("dist", {recursive: true});
for (const f of ["core/moves.js", "core/plan.js", "core/timer.js", "web/index.html", "web/style.css", "web/app.js"]) fs.copyFileSync(f, "dist/" + f.split("/")[1]);
fs.copyFileSync(own, "dist/my-workout.js");
console.log("dist/ is ready, with", own);
