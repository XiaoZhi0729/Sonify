/* Sonify promo — v2 timeline.
   120 BPM, 1 bar = 2s, 1 beat = 0.5s. Every cut lands on a bar line. */
window.__timelines = window.__timelines || {};

/* ---- split every .msplit element into masked per-character spans (sync) ---- */
function maskSplit(node) {
  var kids = Array.prototype.slice.call(node.childNodes);
  for (var k = 0; k < kids.length; k++) {
    var kid = kids[k];
    if (kid.nodeType === 3) {
      var text = kid.textContent;
      if (!text) continue;
      var frag = document.createDocumentFragment();
      for (var i = 0; i < text.length; i++) {
        var m = document.createElement("span");
        m.className = "mask";
        var s = document.createElement("span");
        s.className = "ch";
        s.textContent = text[i] === " " ? "\u00a0" : text[i];
        m.appendChild(s);
        frag.appendChild(m);
      }
      node.replaceChild(frag, kid);
    } else if (kid.nodeType === 1) {
      maskSplit(kid);
    }
  }
}

var msplits = document.querySelectorAll(".msplit");
for (var i = 0; i < msplits.length; i++) maskSplit(msplits[i]);

/* ---- deterministic check-in calendar for scene 8 ---- */
var grid = document.getElementById("s8-grid");
var CELLS = [];
var SIGN = [];
for (var c = 0; c < 28; c++) {
  var cell = document.createElement("div");
  cell.className = "cell";
  if (c === 21) cell.id = "s8-today";
  grid.appendChild(cell);
  CELLS.push(cell);
  if (c < 21) SIGN.push(cell);
}

var tl = gsap.timeline({ paused: true });

/* ================= ambient drift (finite repeats) ================= */
tl.fromTo("#blob1", { x: -60, y: -30 }, { x: 90, y: 70, duration: 14, ease: "sine.inOut", repeat: 4, yoyo: true }, 0);
tl.fromTo("#blob2", { x: 70, y: 50 }, { x: -80, y: -40, duration: 18, ease: "sine.inOut", repeat: 3, yoyo: true }, 0);
tl.fromTo("#blob3", { x: -40, y: 30 }, { x: 60, y: -50, duration: 22, ease: "sine.inOut", repeat: 2, yoyo: true }, 0);

/* ================= scene 1 : the red field  0-6s ================= */
/* frame 0 is already the poster: full red field, wordmark fading up */
tl.fromTo("#s1-word", { scale: 0.92 }, { scale: 1, duration: 1.3, ease: "expo.out" }, 0);
tl.from("#s1-kicker", { x: -50, opacity: 0, duration: 0.8, ease: "power4.out" }, 0.4);
tl.from("#s1-meta", { x: 50, opacity: 0, duration: 0.8, ease: "power4.out" }, 0.6);
tl.from("#s1-rule", { scaleX: 0, duration: 1.0, ease: "expo.out" }, 1.0);
tl.to("#s1-word", { scale: 1.08, duration: 0.25, ease: "power3.out" }, 2.0);
tl.to("#s1-word", { scale: 1.04, duration: 0.6, ease: "power2.inOut" }, 2.25);
tl.to("#s1-word", { scale: 1.1, duration: 2.4, ease: "power1.inOut" }, 2.85);

/* ================= scene 2 : slogan  6-14s ================= */
/* the dot waits alone on the light canvas, breathing on the beat */
tl.to("#s2-dot", { scale: 1.55, duration: 0.18, ease: "power2.out", transformOrigin: "50% 50%" }, 4.5);
tl.to("#s2-dot", { scale: 1, duration: 0.3, ease: "power2.inOut" }, 4.68);
tl.to("#s2-dot", { scale: 1.55, duration: 0.18, ease: "power2.out" }, 5.0);
tl.to("#s2-dot", { scale: 1, duration: 0.3, ease: "power2.inOut" }, 5.18);
tl.to("#s2-dot", { scale: 1.55, duration: 0.18, ease: "power2.out" }, 5.5);
tl.to("#s2-dot", { scale: 1, duration: 0.3, ease: "power2.inOut" }, 5.68);
tl.from("#s2-l1 .ch", { yPercent: 118, duration: 0.95, ease: "expo.out", stagger: 0.06 }, 6.35);
tl.from("#s2-l2 .ch", { yPercent: 118, duration: 0.95, ease: "expo.out", stagger: 0.06 }, 8.0);
tl.from("#s2-hl", { scaleX: 0, duration: 0.8, ease: "power3.out" }, 8.7);
tl.from("#s2-sub", { y: 40, opacity: 0, duration: 0.85, ease: "power4.out" }, 9.2);
tl.to("#s2-dot", { scale: 1.55, duration: 0.18, ease: "power2.out", transformOrigin: "50% 50%" }, 10.0);
tl.to("#s2-dot", { scale: 1, duration: 0.4, ease: "power2.inOut" }, 10.18);
tl.to("#s2-dot", { scale: 1.55, duration: 0.18, ease: "power2.out" }, 12.0);
tl.to("#s2-dot", { scale: 1, duration: 0.4, ease: "power2.inOut" }, 12.18);
tl.fromTo("#cam2", { scale: 1 }, { scale: 1.035, duration: 8, ease: "power1.inOut" }, 6);

/* ================= scene 3 : library, three phones  14-24s ================= */
tl.from("#s3-bgword", { opacity: 0, duration: 0.9, ease: "power2.out" }, 14.3);
tl.fromTo("#s3-bgword", { x: -90 }, { x: 70, duration: 10, ease: "none" }, 14);
tl.from("#s3-title .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.05 }, 14.4);
tl.from("#s3-sub", { y: 36, opacity: 0, duration: 0.85, ease: "power4.out" }, 15.1);

tl.fromTo("#s3-p1", { y: 520, opacity: 0, rotationY: 42, z: -420 }, { y: 0, opacity: 1, rotationY: 26, z: -140, duration: 1.3, ease: "expo.out" }, 14.45);
tl.fromTo("#s3-p2", { y: 520, opacity: 0, z: -420 }, { y: 0, opacity: 1, z: 40, duration: 1.3, ease: "expo.out" }, 14.6);
tl.fromTo("#s3-p3", { y: 520, opacity: 0, rotationY: -42, z: -420 }, { y: 0, opacity: 1, rotationY: -26, z: -140, duration: 1.3, ease: "expo.out" }, 14.75);

tl.from("#s3-c1 i", { scale: 0, duration: 0.5, ease: "expo.out" }, 15.4);
tl.from("#s3-c1 b", { scaleX: 0, duration: 0.6, ease: "expo.out" }, 15.5);
tl.from("#s3-c1 span", { x: -24, opacity: 0, duration: 0.6, ease: "power4.out" }, 15.6);
tl.from("#s3-c2 i", { scale: 0, duration: 0.5, ease: "expo.out" }, 15.9);
tl.from("#s3-c2 b", { scaleX: 0, duration: 0.6, ease: "expo.out" }, 16.0);
tl.from("#s3-c2 span", { x: -24, opacity: 0, duration: 0.6, ease: "power4.out" }, 16.1);
tl.from("#s3-c3 i", { scale: 0, duration: 0.5, ease: "expo.out" }, 16.4);
tl.from("#s3-c3 b", { scaleX: 0, duration: 0.6, ease: "expo.out" }, 16.5);
tl.from("#s3-c3 span", { x: -24, opacity: 0, duration: 0.6, ease: "power4.out" }, 16.6);

/* the centre phone steps forward on the bar line, then the fan keeps drifting */
tl.to("#s3-p2", { z: 150, y: -34, duration: 0.8, ease: "power3.out" }, 18.0);
tl.to("#s3-p1", { rotationY: 20, duration: 5.6, ease: "sine.inOut" }, 18.2);
tl.to("#s3-p3", { rotationY: -20, duration: 5.6, ease: "sine.inOut" }, 18.2);
tl.fromTo("#cam3", { scale: 1 }, { scale: 1.04, duration: 10, ease: "power1.inOut" }, 14);

/* ================= scene 4 : eleven theme colours  24-34s ================= */
var BANDS = document.querySelectorAll("#s4-bands .band");
tl.fromTo(BANDS, { scaleY: 0 }, { scaleY: 1, duration: 0.8, ease: "expo.out", stagger: 0.05 }, 24.35);
tl.set(BANDS, { transformOrigin: "50% 0%" }, 27.0);
tl.to(
  BANDS,
  {
    x: function (idx) {
      return 102.73 - idx * 20.55;
    },
    y: 705,
    scaleX: 0.63,
    scaleY: 0.1018,
    borderRadius: "50%",
    duration: 0.95,
    ease: "expo.out",
    stagger: 0.04
  },
  27.0
);
tl.from("#s4-title .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.05 }, 28.0);
tl.from("#s4-title .rdot", { scale: 0, duration: 0.6, ease: "expo.out", transformOrigin: "50% 50%" }, 28.5);
tl.from("#s4-sub", { y: 36, opacity: 0, duration: 0.85, ease: "power4.out" }, 28.6);
tl.from("#s4-count", { opacity: 0, duration: 0.9, ease: "power2.out" }, 29.0);
tl.to(BANDS, { yPercent: -4.3, duration: 0.26, ease: "power2.out", stagger: { each: 0.06, repeat: 1, yoyo: true } }, 29.6);
tl.to(BANDS, { yPercent: -4.3, duration: 0.26, ease: "power2.out", stagger: { each: 0.06, repeat: 1, yoyo: true } }, 31.4);
tl.to("#s4-indigo", { scaleX: 0.82, scaleY: 0.132, duration: 0.35, ease: "power2.out" }, 33.4);
tl.fromTo("#cam4", { scale: 1 }, { scale: 1.035, duration: 10, ease: "power1.inOut" }, 24);

/* ================= scene 5 : lyrics as typography  34-44s ================= */
tl.from("#s5-kicker", { x: -40, opacity: 0, duration: 0.75, ease: "power4.out" }, 34.7);
tl.from("#s5-l1 .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.05 }, 34.85);
tl.from("#s5-l2 .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.05 }, 36.0);
tl.from("#s5-l3 .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.05 }, 38.0);
tl.from("#s5-sub", { y: 30, opacity: 0, duration: 0.85, ease: "power4.out" }, 39.0);
tl.fromTo("#s5-phone", { y: 320, opacity: 0, rotation: -22 }, { y: 0, opacity: 1, rotation: -8, duration: 1.25, ease: "expo.out" }, 35.0);

/* karaoke: characters light up from dim to white, one by one */
tl.fromTo("#s5-l1 .ch", { color: "#c0bff0" }, { color: "#ffffff", duration: 0.3, ease: "power1.out", stagger: 0.2 }, 35.6);
tl.fromTo("#s5-l2 .ch", { color: "#c0bff0" }, { color: "#ffffff", duration: 0.3, ease: "power1.out", stagger: 0.2 }, 37.0);
tl.fromTo("#s5-l3 .ch", { color: "#c0bff0" }, { color: "#ffffff", duration: 0.3, ease: "power1.out", stagger: 0.2 }, 39.2);

/* font size and blur are adjustable */
tl.to("#s5-l2", { scale: 1.12, duration: 0.7, ease: "power3.out", transformOrigin: "0% 50%" }, 41.4);
tl.to("#s5-l1, #s5-l3", { filter: "blur(9px)", duration: 0.55, ease: "power2.out" }, 42.3);
tl.fromTo("#cam5", { scale: 1 }, { scale: 1.04, duration: 10, ease: "power1.inOut" }, 34);

/* ================= scene 6 : tablet  44-52s ================= */
tl.from("#s6-l1 .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.05 }, 44.4);
tl.from("#s6-l2 .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.05 }, 44.9);
tl.from("#s6-sub", { y: 30, opacity: 0, duration: 0.85, ease: "power4.out" }, 45.5);
tl.from("#s6-kicker", { x: -40, opacity: 0, duration: 0.75, ease: "power4.out" }, 45.9);
tl.from("#s6-call i", { scale: 0, duration: 0.5, ease: "expo.out" }, 46.3);
tl.from("#s6-call b", { scaleX: 0, duration: 0.6, ease: "expo.out" }, 46.4);
tl.from("#s6-call span", { x: -24, opacity: 0, duration: 0.6, ease: "power4.out" }, 46.5);
tl.fromTo("#s6-tablet", { y: 280, opacity: 0, rotation: -15 }, { y: 0, opacity: 1, rotation: -5, duration: 1.35, ease: "expo.out" }, 44.28);
tl.to("#s6-tablet", { rotation: -2.5, x: -50, duration: 5, ease: "sine.inOut" }, 47.0);
tl.fromTo("#cam6", { scale: 1 }, { scale: 1.035, duration: 8, ease: "power1.inOut" }, 44);

/* ================= scene 7 : exploded glass layers  52-60s ================= */
tl.from("#s7-l1 .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.05 }, 52.9);
tl.from("#s7-l2 .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.05 }, 53.4);
tl.from("#s7-sub", { y: 30, opacity: 0, duration: 0.85, ease: "power4.out" }, 54.0);
tl.from("#s7-call i", { scale: 0, duration: 0.5, ease: "expo.out" }, 54.4);
tl.from("#s7-call b", { scaleX: 0, duration: 0.6, ease: "expo.out" }, 54.5);
tl.from("#s7-call span", { x: -24, opacity: 0, duration: 0.6, ease: "power4.out" }, 54.6);
tl.fromTo("#s7-rig", { opacity: 0, scale: 0.84, rotationY: 0, rotationX: 0 }, { opacity: 1, scale: 1, rotationY: -34, rotationX: 9, duration: 1.4, ease: "expo.out" }, 52.85);
tl.fromTo("#s7-glass", { z: 0 }, { z: 150, duration: 1.0, ease: "power3.out" }, 53.7);
tl.fromTo("#s7-card", { z: 0 }, { z: 300, duration: 1.0, ease: "power3.out" }, 53.9);
tl.to("#s7-rig", { rotationY: -22, duration: 5.2, ease: "sine.inOut" }, 54.5);
tl.fromTo("#cam7", { scale: 1 }, { scale: 1.035, duration: 8, ease: "power1.inOut" }, 52);

/* ================= scene 8 : auto check-in  60-66s ================= */
tl.from(CELLS, { scale: 0, duration: 0.5, ease: "expo.out", stagger: 0.018 }, 60.55);
tl.from("#s8-title .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.06 }, 60.5);
tl.from("#s8-title .rdot", { scale: 0, duration: 0.6, ease: "expo.out", transformOrigin: "50% 50%" }, 61.0);
tl.from("#s8-sub", { y: 30, opacity: 0, duration: 0.85, ease: "power4.out" }, 61.2);
tl.from("#s8-meta", { opacity: 0, duration: 0.9, ease: "power2.out" }, 61.6);
tl.to(SIGN, { backgroundColor: "#fa243c", duration: 0.3, ease: "power2.out", stagger: 0.075 }, 61.5);
tl.to("#s8-today", { backgroundColor: "#fa243c", duration: 0.22, ease: "power2.out" }, 63.3);
tl.to("#s8-today", { scale: 1.16, duration: 0.16, ease: "power2.out" }, 63.3);
tl.to("#s8-today", { scale: 1, duration: 0.4, ease: "power2.inOut" }, 63.46);
tl.fromTo("#cam8", { scale: 1 }, { scale: 1.03, duration: 6, ease: "power1.inOut" }, 60);

/* ================= scene 9 : outro  66-72s ================= */
tl.fromTo("#s9-badge", { scale: 0.18, opacity: 0, borderRadius: 100 }, { scale: 1, opacity: 1, borderRadius: 46, duration: 1.05, ease: "expo.out" }, 66.5);
tl.from("#s9-word .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.06 }, 66.85);
tl.from("#s9-word .rdot", { scale: 0, duration: 0.6, ease: "expo.out", transformOrigin: "50% 50%" }, 67.3);
tl.from("#s9-slogan .ch", { yPercent: 118, duration: 0.9, ease: "expo.out", stagger: 0.04 }, 67.45);
tl.from("#s9-dl", { y: 30, opacity: 0, duration: 0.85, ease: "power4.out" }, 68.2);
tl.from("#s9-note", { opacity: 0, duration: 0.9, ease: "power2.out" }, 66.6);
tl.fromTo("#cam9", { scale: 1 }, { scale: 1.035, duration: 7.6, ease: "power1.inOut" }, 66);

/* ================= transitions (bar-aligned) ================= */

/* 1 -> 2 : the red field collapses into the full stop of the slogan */
tl.set("#scene2", { opacity: 1 }, 4.0);
tl.to("#redov", { clipPath: "circle(27px at 1707px 759px)", duration: 0.62, ease: "power3.inOut" }, 4.0);
tl.set("#redov", { opacity: 0 }, 4.62);
tl.set("#scene1", { opacity: 0 }, 4.0);

/* 2 -> 3 : vertical push */
tl.to("#scene2", { y: -1080, duration: 0.62, ease: "power3.inOut" }, 13.94);
tl.fromTo("#scene3", { y: 1080, opacity: 1 }, { y: 0, opacity: 1, duration: 0.62, ease: "power3.inOut" }, 13.94);
tl.set("#scene2", { opacity: 0 }, 14.56);

/* 3 -> 4 : circle iris out of the centre phone */
tl.set("#scene4", { opacity: 1, zIndex: 3 }, 24.0);
tl.fromTo("#scene4", { clipPath: "circle(0px at 1380px 683px)" }, { clipPath: "circle(1500px at 1380px 683px)", duration: 0.62, ease: "power2.out" }, 24.0);
tl.set("#scene3", { opacity: 0 }, 24.62);
tl.set("#scene4", { clipPath: "none", zIndex: 2 }, 24.62);

/* 4 -> 5 : the indigo swatch swallows the frame */
tl.set("#indigoov", { opacity: 1 }, 33.95);
tl.fromTo("#indigoov", { clipPath: "circle(72px at 1576px 760px)" }, { clipPath: "circle(1800px at 1576px 760px)", duration: 0.6, ease: "power3.in" }, 34.0);
tl.set("#scene5", { opacity: 1 }, 34.56);
tl.set("#scene4", { opacity: 0 }, 34.56);
tl.set("#indigoov", { opacity: 0 }, 34.62);

/* 5 -> 6 : ripple */
tl.to("#scene5", { x: 34, scale: 1.02, duration: 0.045, ease: "none" }, 44.0);
tl.to("#scene5", { x: -28, scale: 0.98, filter: "blur(4px)", duration: 0.045, ease: "none" }, 44.045);
tl.to("#scene5", { x: 22, scale: 1.03, filter: "blur(9px)", duration: 0.045, ease: "none" }, 44.09);
tl.to("#scene5", { x: -16, scale: 0.97, filter: "blur(15px)", duration: 0.045, ease: "none" }, 44.135);
tl.to("#scene5", { x: 10, scale: 1.02, filter: "blur(22px)", opacity: 0, duration: 0.06, ease: "none" }, 44.18);
tl.set("#scene6", { opacity: 1 }, 44.24);
tl.fromTo("#scene6", { x: -14, scale: 0.98, filter: "blur(18px)" }, { x: 8, scale: 1.01, filter: "blur(6px)", duration: 0.05, ease: "none" }, 44.24);
tl.to("#scene6", { x: 0, scale: 1, filter: "blur(0px)", duration: 0.24, ease: "power2.out" }, 44.29);

/* 6 -> 7 : focus pull */
tl.to("#scene6", { filter: "blur(16px)", duration: 0.5, ease: "power1.in" }, 52.0);
tl.to("#scene6", { opacity: 0, duration: 0.3, ease: "power2.in" }, 52.25);
tl.fromTo("#scene7", { opacity: 0, filter: "blur(16px)" }, { opacity: 1, filter: "blur(16px)", duration: 0.3, ease: "power1.inOut" }, 52.45);
tl.to("#scene7", { filter: "blur(0px)", duration: 0.6, ease: "power1.out" }, 52.75);

/* 7 -> 8 : zoom out */
tl.set("#scene8", { opacity: 1, zIndex: 1 }, 60.0);
tl.set("#scene7", { zIndex: 10, transformOrigin: "50% 50%" }, 60.0);
tl.to("#scene7", { scale: 0.3, opacity: 0, duration: 0.5, ease: "power3.in" }, 60.0);
tl.set("#scene7", { opacity: 0, zIndex: 2 }, 60.5);
tl.set("#scene8", { zIndex: 2 }, 60.5);

/* 8 -> 9 : overexposure burn to white */
tl.to("#scene8", { filter: "brightness(1.5)", scale: 1.03, duration: 0.2, ease: "power1.in" }, 65.8);
tl.to("#scene8", { filter: "brightness(3)", scale: 1.06, duration: 0.2, ease: "power2.in" }, 66.0);
tl.to("#s8-flash", { opacity: 0.5, duration: 0.25, ease: "power1.in" }, 65.95);
tl.to("#s8-flash", { opacity: 1, duration: 0.15, ease: "power2.in" }, 66.2);
tl.set("#scene8", { opacity: 0, filter: "brightness(1)", scale: 1 }, 66.35);
tl.set("#scene9", { opacity: 1 }, 66.35);

window.__timelines["main"] = tl;

