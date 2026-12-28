// Each move: [name, group, tip, two poses or one, options]
// Pose: [torso, armA upper, armA fore, armB upper, armB fore, thighA, shinA, thighB, shinB]
// Angles: 0 up, 90 right, 180 down, 270 left. A is the near side. f: seen from the front.
const MOVES = [
// warm-up
["March on the spot","warm","Lift one knee at a time to a comfortable height and swing your arms.",[[2,150,60,205,150,95,180,180,180],[2,205,150,150,60,180,180,95,180]]],
["Arm circles","warm","Arms out wide. Big slow circles, forwards first, then backwards.",[[0,75,60,285,300,176,180,184,180],[0,105,120,255,240,176,180,184,180]],{f:1}],
["Shoulder rolls","warm","Lift your shoulders to your ears, roll them back, then let them drop.",[[0,168,186,192,174,177,180,183,180],[0,150,196,210,164,177,180,183,180]],{f:1,shrug:1}],
["Slow squats","warm","Sit back only as far as feels comfortable. Keep your heels down.",[[3,150,120,150,120,178,180,178,180],[32,90,85,90,85,75,196,75,196]]],
["Hip circles","warm","Hands on hips. Draw slow circles with your hips, then change direction.",[[-9,125,250,235,110,165,180,190,184],[9,125,250,235,110,170,176,195,180]],{f:1}],
["Cat and cow","stretch","On hands and knees. Round your back up, then let it sink. Breathe slowly.",[[92,180,180,180,180,184,270,184,270],[92,180,180,180,180,184,270,184,270]],{bend:[-9,7],look:[125,60]}],
// strength
["Knee push-ups","strength","Hands under your shoulders, knees on the floor. One straight line from head to knees.",[[56,180,180,180,180,236,285,236,285],[74,232,140,232,140,254,290,254,290]],{alt:["Wall push-ups","Glute bridges"]}],
["Wall push-ups","strength","Stand an arm's length from the wall. Bend your elbows, then push away.",[[14,88,88,88,88,194,194,194,194],[24,130,40,130,40,204,204,204,204]],{wall:1,alt:["Knee push-ups","Wall slides"]}],
["Shoulder taps","strength","Plank on your knees. Lift one hand, tap the other shoulder, swap. Keep your hips still.",[[56,180,180,180,180,236,285,236,285],[56,120,320,180,180,236,285,236,285]],{alt:["Bird dogs","Wall push-ups"]}],
["Y raises","strength","Lie face down, arms in a Y, thumbs up. Lift your arms, squeeze your shoulder blades, lower slowly.",[[86,94,94,94,94,270,270,270,270],[80,66,66,70,70,270,270,270,270]],{look:[90,84],alt:["Wall slides","Bird dogs"]}],
["Wall slides","strength","Back against the wall. Slide your arms up and down, elbows and wrists close to the wall.",[[0,100,2,260,358,176,180,184,180],[0,40,8,320,352,176,180,184,180]],{f:1,alt:["Y raises","Wall push-ups"]}],
["Glute bridges","strength","On your back, feet flat, knees bent. Lift your hips, hold a second, lower slowly.",[[270,92,92,92,92,48,172,48,172],[250,110,92,110,92,78,180,78,180]],{alt:["Slow squats","Bird dogs"]}],
["Dead bugs","strength","On your back, knees and arms up. Lower the opposite arm and leg slowly, then swap.",[[270,0,0,0,0,0,90,0,90],[270,0,0,285,285,72,84,0,90]],{alt:["Bird dogs","Glute bridges"]}],
["Bird dogs","strength","On hands and knees. Reach the opposite arm and leg out, hold a moment, then swap.",[[88,180,180,180,180,182,270,182,270],[88,82,82,180,180,182,270,268,268]],{alt:["Dead bugs","Glute bridges"]}],
["Chair squats","strength","Sit back until you just touch the chair, then stand up. Knees over your toes.",[[4,120,100,120,100,178,180,178,180],[30,90,85,90,85,88,184,88,184]],{chair:1,alt:["Glute bridges","Slow squats"]}],
["Reverse lunges","strength","Step one foot back and dip gently. Hold a wall if you need balance. Swap legs.",[[2,160,120,160,120,178,180,178,180],[2,160,120,160,120,95,180,192,262]],{alt:["Chair squats","Glute bridges"]}],
["Calf raises","strength","Rise onto your toes, pause, lower slowly. Hold a wall if you need balance.",[[1,175,170,175,170,180,180,180,180],[1,175,170,175,170,180,180,180,180]],{toes:1,alt:["Slow squats","Glute bridges"]}],
["Knee plank","strength","Forearms and knees on the floor. Keep a straight line and keep breathing.",[[68,182,90,182,90,248,290,248,290]],{alt:["Dead bugs","Bird dogs"]}],
["Side leg lifts","strength","Hold a wall. Lift one leg out to the side, slow up and slow down.",[[0,165,190,195,170,178,180,182,180],[0,165,190,195,170,140,142,182,180]],{f:1,sides:1,alt:["Glute bridges","Calf raises"]}],
// conditioning
["Step jacks","cardio","Step one foot out as your arms go up, then swap sides. No jumping.",[[0,165,170,195,190,177,180,183,180],[0,40,20,320,340,152,158,184,180]],{f:1,alt:["March on the spot","Side steps"]}],
["Side steps","cardio","Step wide to one side, bring your feet together, then go back the other way.",[[0,140,40,220,320,176,180,184,180],[6,140,40,220,320,146,166,200,196]],{f:1,alt:["Step jacks","March on the spot"]}],
["Standing punches","cardio","Soft knees. Punch forward with one hand, then the other. Keep your shoulders relaxed.",[[4,92,90,150,30,160,196,192,200],[4,150,30,92,90,160,196,192,200]],{alt:["March on the spot","Step jacks"]}],
["Knee to elbow","cardio","Hands by your head. Bring one knee up towards the opposite elbow, then swap.",[[0,75,320,285,40,177,180,183,180],[8,100,330,285,40,176,180,236,170]],{f:1,alt:["March on the spot","Side steps"]}],
["Heel digs","cardio","Tap one heel out in front and pull your elbows back. Swap feet each time.",[[2,205,110,205,110,152,152,184,182],[2,140,60,140,60,180,180,184,182]],{alt:["Side steps","March on the spot"]}],
// stretch
["Child's pose","stretch","Sit back on your heels, reach your arms forward and rest your forehead down.",[[97,98,100,98,100,118,270,118,270]],{look:[94,94]}],
["Cross-body shoulder stretch","stretch","Bring one arm across your chest and hold it there with the other. Swap at the halfway call.",[[0,262,262,222,48,176,180,184,180]],{f:1,sides:1}],
["Overhead triceps stretch","stretch","Reach one hand down your back and press the elbow gently. Swap at the halfway call.",[[0,12,205,335,72,176,180,184,180]],{f:1,sides:1}],
["Chest opener","stretch","Clasp your hands behind you, draw your shoulders back and lift your chest.",[[355,212,205,212,205,180,180,180,180]],{look:[340,340]}],
["Standing quad stretch","stretch","Hold a wall. Pull one heel towards your seat, knees together. Swap at the halfway call.",[[2,196,176,88,88,186,318,180,180]],{sides:1,wall:1}],
["Figure four stretch","stretch","On your back, ankle over the other knee. Pull that leg in gently. Swap at the halfway call.",[[270,66,66,66,66,75,317,20,90]],{sides:1}],
["Seated forward fold","stretch","Legs out in front. Reach towards your toes and let your back relax.",[[52,100,96,100,96,90,90,90,90]],{look:[70,70]}],
["Lying twist","stretch","On your back, drop both knees to one side and look the other way. Swap at the halfway call.",[[270,300,280,60,80,60,150,48,140]],{sides:1}],
["Neck stretch","stretch","Tip one ear towards your shoulder and let the other arm hang. Swap at the halfway call.",[[0,170,178,190,182,177,180,183,180]],{f:1,sides:1,look:[28,28]}],
["Calf stretch","stretch","Hands on the wall, one leg back with the heel down. Swap at the halfway call.",[[16,86,86,86,86,150,190,206,206]],{sides:1,wall:1}],
];
const LIB = Object.fromEntries(MOVES.map(([n,g,tip,p,o={}]) => [n.toLowerCase(), {n,g,tip,p,...o}]));

// Draws a move as an SVG string. Everything in it comes from MOVES, never from saved or generated text.
function figure(m, frame) {
  const L = {t:27, h:12, u:14, f:14, th:21, s:21}, r = a => (a - 90) * Math.PI / 180;
  const go = (p, a, l) => [p[0] + Math.cos(r(a)) * l, p[1] + Math.sin(r(a)) * l];
  const build = (q, i) => {
    const P = [0,0], N = go(P, q[0], L.t), sw = m.f ? 7 : 0, hw = m.f ? 4 : 0, up = m.shrug && i ? -4 : 0;
    const H = go(N, m.look ? m.look[Math.min(i, 1)] : q[0], L.h);
    const S1 = [N[0]+sw, N[1]+2+up], S2 = [N[0]-sw, N[1]+2+up], P1 = [P[0]+hw, P[1]], P2 = [P[0]-hw, P[1]];
    const limb = (o,a,b,l1,l2) => { const j = go(o,a,l1); return [o,j,go(j,b,l2)]; };
    const d = {H,N,P,S1,S2,a:limb(S1,q[1],q[2],L.u,L.f),b:limb(S2,q[3],q[4],L.u,L.f),c:limb(P1,q[5],q[6],L.th,L.s),e:limb(P2,q[7],q[8],L.th,L.s)};
    d.mid = [(N[0]+P[0])/2, (N[1]+P[1])/2 + (m.bend ? m.bend[i]*2 : 0)];
    return d;
  };
  const ds = m.p.map(build), pts = d => [d.N,d.P,...d.a,...d.b,...d.c,...d.e];
  // stand every pose on the floor, keep the near foot (or the hips) still between poses
  ds.forEach((d,i) => {
    const low = Math.max(...pts(d).map(p => p[1])) , anchor = m.f ? d.P : d.c[2], a0 = m.f ? ds[0].P : ds[0].c[2];
    const dx = i ? a0[0]-anchor[0] : 0, dy = 92 - low - (m.toes && i ? 5 : 0), seen = new Set();
    const mv = p => { if (!seen.has(p)) { seen.add(p); p[0] += dx; p[1] += dy; } };
    [d.H,d.N,d.P,d.S1,d.S2,d.mid,...d.a,...d.b,...d.c,...d.e].forEach(mv);
  });
  const xs = ds.flatMap(d => [...pts(d), d.H].map(p => p[0])), cx = (Math.min(...xs)+Math.max(...xs))/2, ox = 70 - cx;
  const X = p => (p[0]+ox).toFixed(1)+" "+p[1].toFixed(1), line = (a,k) => `<path class="${k}" d="M${a.map(X).join("L")}"/>`;
  const draw = d => {
    const body = m.f
      ? `<path class="body" d="M${X(d.S1)}L${X(d.S2)}L${X([d.P[0]-4,d.P[1]])}L${X([d.P[0]+4,d.P[1]])}Z"/>`
      : `<path class="torso" d="M${X(d.N)}Q${X(d.mid)} ${X(d.P)}"/>`;
    const foot = (k) => { const [,j,a] = k, ang = Math.atan2(a[1]-j[1], a[0]-j[0]); return m.f ? "" : Math.sin(ang) > .5 ? `M${X(a)}L${X([a[0]+6,a[1]+(m.toes&&d!==ds[0]?5:0)])}` : ""; };
    const near = m.f ? "near" : "far";
    return line(d.e,near)+line(d.b,near)+(m.f?"":`<path class="far" d="${foot(d.e)}"/>`)+line(d.c,"near")+`<path class="near" d="${foot(d.c)}"/>`+body+line(d.a,"near arm")+`<circle class="head" cx="${(d.H[0]+ox).toFixed(1)}" cy="${d.H[1].toFixed(1)}" r="6.6"/>`;
  };
  let prop = "";
  if (m.wall) { const wx = Math.max(...ds.flatMap(d => [d.a[2][0], d.b[2][0]])) + ox + 5; prop = `<path class="prop" d="M${wx.toFixed(1)} 6V96"/>`; }
  if (m.chair) { const h = ds[1].P, x = h[0]+ox; prop = `<path class="prop" d="M${(x-13).toFixed(1)} ${(h[1]-20).toFixed(1)}V96M${(x-13).toFixed(1)} ${(h[1]+6).toFixed(1)}H${(x+7).toFixed(1)}V96"/>`; }
  const frames = frame == null ? ds.map((d,i) => `<g class="p${i}">${draw(d)}</g>`).join("") : draw(ds[Math.min(frame, ds.length-1)]);
  return `<svg class="fig${ds.length>1?" two":""}" viewBox="0 -12 140 112" aria-hidden="true"><path class="floor" d="M8 96H132"/>${prop}${frames}</svg>`;
}
