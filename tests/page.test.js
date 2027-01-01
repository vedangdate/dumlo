// Drives the real page in jsdom with a fake clock, voice and Claude. It checks behaviour, not looks.
const test = require("node:test"), assert = require("node:assert/strict"), {JSDOM} = require("jsdom"), {read} = require("./load");
const wait = () => new Promise(r => setImmediate(r));
async function page({claude, voice = true, store = {}, own = read("web/my-workout.sample.js")} = {}) {
  const said = [], errors = [];
  const dom = new JSDOM(read("web/index.html").replace(/<script[\s\S]*<\/script>/, "").replace(/<link[^>]*>/g, ""), {runScripts: "outside-only", url: "https://timer.test/", pretendToBeVisual: true}), w = dom.window;
  let t = new Date(2027, 0, 5, 18).getTime(), beat; w.Date.now = () => t; w.setInterval = f => { beat = f; return 1; }; w.scrollTo = () => {}; w.Element.prototype.scrollIntoView = () => {};
  w.addEventListener("error", e => errors.push(e.message)); w.setTimeout = ((o) => (f, ms) => o(f, Math.min(ms, 5)))(w.setTimeout);
  Object.entries(store).forEach(([k, v]) => w.localStorage.setItem(k, v));
  if (voice) { w.SpeechSynthesisUtterance = function (x) { this.text = x; }; w.speechSynthesis = {getVoices: () => [{name: "Test", lang: "en-IN"}], speak(u) { said.push(u.text); u.onstart(); }, cancel() {}, resume() {}}; }
  if (claude) w.claude = claude;
  w.eval(["core/moves.js", "core/plan.js", "core/timer.js"].map(read).join("\n") + "\n" + own + "\n" + read("web/app.js")); await wait(); await wait();
  const $ = id => w.document.getElementById(id), text = id => $(id)?.textContent ?? "";
  return {w, $, text, said, errors, click: id => { assert.ok($(id), "no #" + id); $(id).click(); }, go(s) { for (let i = 0; i < s * 5; i++) { t += 200; beat(); } }, sleep(s) { t += s * 1000; beat(); }, wait};
}
test("opens on the first plan and lists every move", async () => { const p = await page(); assert.match(p.text("hero"), /Sample session/); assert.equal(p.w.document.querySelectorAll(".mv").length, 9); assert.deepEqual(p.errors, []); });
test("runs a whole workout by voice and logs it", async () => {
  const p = await page(); p.click("start"); assert.equal(p.said[0], "Get ready. First, March on the spot."); assert.equal(p.$("home").hidden, true);
  p.go(10.2); assert.equal(p.text("state"), "Work"); assert.equal(p.said.at(-1), "Go. March on the spot, 1 minute."); assert.equal(p.text("time"), "1:00");
  p.go(60); assert.equal(p.text("what"), "Hip circles"); assert.ok(p.said.includes("10 seconds. Next, Hip circles.")); assert.equal(p.said.at(-1), "Switch. Hip circles, 45 seconds.");
  p.go(900); assert.equal(p.$("done").hidden, false); assert.match(p.text("done"), /Done/); assert.equal(p.said.at(-1), "Done. Good work."); assert.ok(p.said.filter(s => s === "Switch sides.").length === 2);
  p.click("rate1"); p.click("toHome"); assert.match(p.text("log"), /just right/); assert.deepEqual(p.errors, []);
});
test("pause, resume, skip, back, say again, more time", async () => {
  const p = await page(); p.click("start"); p.go(20.2); const at = p.text("time"); p.click("pp"); assert.equal(p.text("state"), "Paused"); p.go(100); assert.equal(p.text("time"), at); p.click("pp"); assert.equal(p.text("state"), "Work");
  p.click("again"); assert.match(p.said.at(-1), /^March on the spot\. \d+ seconds left\.$/); p.click("skip"); assert.equal(p.text("what"), "Hip circles"); p.click("back"); assert.equal(p.text("what"), "March on the spot"); p.click("more"); assert.equal(p.text("time"), "1:15");
  p.click("how"); assert.match(p.text("sheet"), /Lift one knee/); p.click("close"); p.click("swap"); p.click("alt0"); assert.notEqual(p.text("what"), "March on the spot"); assert.deepEqual(p.errors, []);
});
test("catches up after the page has been in the background", async () => { const p = await page(); p.click("start"); p.go(12); p.said.length = 0; p.sleep(100); assert.equal(p.said.length, 1); assert.match(p.said[0], /left\.$| in /); });
test("carries on after the page was closed", async () => {
  const p = await page(); p.click("start"); p.go(40); const live = p.w.localStorage.getItem("wt.live"); const q = await page({store: {"wt.live": live}}); assert.match(q.text("hero"), /You stopped partway/); q.click("pickup"); assert.equal(q.text("what"), "March on the spot"); assert.deepEqual(q.errors, []);
});
test("ending early asks first and keeps the time", async () => { const p = await page(); p.click("start"); p.go(130); p.click("end"); assert.equal(p.text("state"), "Paused"); p.click("keepgoing"); assert.equal(p.text("state"), "Work"); p.click("end"); p.click("reallyend"); assert.match(p.text("done"), /Stopped/); assert.match(p.text("done"), /2\s*minutes\s*of/); });
test("editing, undo and reset", async () => {
  const p = await page(); p.click("o0-0"); p.click("work-p"); assert.equal(p.$("o0-0").querySelector(".t").textContent, "1:05"); p.click("undo"); assert.equal(p.$("o0-0").querySelector(".t").textContent, "1:00");
  p.click("o0-0"); p.click("cut"); assert.equal(p.w.document.querySelectorAll(".mv").length, 8); p.click("reset"); assert.equal(p.w.document.querySelectorAll(".mv").length, 9); p.click("undo"); assert.equal(p.w.document.querySelectorAll(".mv").length, 8);
  p.click("ob1"); p.click("rounds-p"); assert.match(p.text("moves"), /3 rounds/); p.$("addsel").value = "Dead bugs"; p.click("add"); assert.match(p.text("moves"), /Dead bugs/); assert.deepEqual(p.errors, []);
});
test("without Claude it plans by itself; without a voice it says so", async () => {
  const p = await page({voice: false}); assert.match(p.text("plan"), /Make a plan/); p.click("minutes1"); p.click("plan"); assert.match(p.text("hero"), /Whole body, 20 min/); p.click("start"); await wait(); await wait(); await wait(); p.go(1); assert.match(p.text("warn"), /beeps/); assert.equal(p.$("ask"), null);
});
const fake = reply => { const calls = [], docs = {}; const s = Object.assign(async q => { calls.push(q); return {text: "Go as low as feels easy.", truncated: false}; }, {json: async q => { calls.push(q); if (reply instanceof Error || reply.code) throw reply; return reply; }});
  return {calls, docs, use: async n => n === "sample" ? s : n === "user" ? {id: async () => "u1"} : n === "db" ? {collection: c => ({doc: id => ({set: async d => { docs[c + "/" + id] = d; }}), onSnapshot(f) { f({docs: [], metadata: {fromCache: false}}); }})} : null}; };
test("Claude's plan is used, escaped, fitted and saved to the person's own space", async () => {
  const c = fake({title: "Easy <b>arms</b>", note: "Kept light.", blocks: [{name: "Warm-up", rounds: 1, items: [{n: "arm circles", s: 60, r: 0}]}, {name: "Main", lead: 30, rounds: 2, gap: 45, items: [{n: "Wall push-ups", s: 40, r: 20}, {n: "Air <i>swim</i>", s: 40, r: 20, tip: "Slow."}]}]});
  const p = await page({claude: c}); p.$("askbox").value = "no floor work"; p.$("askbox").dispatchEvent(new p.w.Event("input", {bubbles: true})); p.click("minutes0"); p.click("plan"); await wait(); await wait();
  assert.match(c.calls[0], /no floor work/); assert.match(c.calls[0], /10 minutes in all/); assert.match(p.text("hero"), /Easy <b>arms<\/b>/); assert.equal(p.w.document.querySelector("#hero b, .mv i"), null); assert.match(p.text("hero"), /10 minutes/);
  await new Promise(r => setTimeout(r, 40)); assert.ok(Object.keys(c.docs).some(k => k.startsWith("data/users/u1/plan-")));
  p.click("start"); p.click("ask"); assert.equal(p.text("state"), "Paused"); p.click("q2"); await wait(); await wait(); assert.equal(p.text("answer"), "Go as low as feels easy."); assert.equal(p.said.at(-1), "Go as low as feels easy."); p.click("close"); assert.equal(p.$("pp").getAttribute("aria-label"), "Pause"); assert.deepEqual(p.errors, []);
});
test("a refusal or a bad answer still leaves a workout", async () => {
  for (const bad of [{code: "rate_limited"}, {code: "not_granted"}, {blocks: "nope"}]) { const p = await page({claude: fake(bad)}); p.click("plan"); await wait(); await wait(); assert.match(p.text("hero"), /Whole body, 45 min/); assert.match(p.text("ai"), /built-in planner/); assert.deepEqual(p.errors, []); }
});
if (process.env.OWN) test("the private plan is 45 minutes and runs to the end", async () => {
  const p = await page({own: require("fs").readFileSync(process.env.OWN, "utf8")}); assert.match(p.text("hero"), /45 minutes/); p.click("start"); p.go(45 * 60 + 9); assert.equal(p.$("done").hidden, true); p.go(2); assert.equal(p.$("done").hidden, false); assert.match(p.text("done"), /45\s*minutes\s*of 45/); assert.deepEqual(p.errors, []);
  if (process.env.SHOW) console.log(p.said.slice(0, 60).join("\n"), "\n", p.said.length);
});
