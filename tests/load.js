const fs = require("fs"), path = require("path"), vm = require("vm");
const read = f => fs.readFileSync(path.join(__dirname, "..", f), "utf8");
exports.read = read;
exports.core = () => vm.runInNewContext(["core/moves.js", "core/plan.js", "core/timer.js"].map(read).join("\n") + "\n;({MOVES, LIB, figure, periods, total, tidy, fit, build, spoken, WorkoutTimer})", {console, Date, Math, JSON});
exports.sample = () => { const window = {}; vm.runInNewContext(read("web/my-workout.sample.js"), {window}); return window.WORKOUT_PLAN; };
