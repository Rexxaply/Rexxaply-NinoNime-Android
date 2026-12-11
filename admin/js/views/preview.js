// Pratinjau langsung item kosmetik: avatar + bingkai (ukuran = avatar × scale), nameplate, atau kartu profil dengan efek.
import { h } from "../ui.js";
import { frameSize } from "../rules.js";

const AV = 112; // px, ukuran avatar contoh

export function previewBox() {
  let mode = "anim"; // anim | static
  let tick = 0;
  let last = {};
  const stage = h("div", { class: "pv-stage" });
  const btnAnim = h("button", { type: "button", class: "btn sm", onclick: () => setMode("anim") }, "Animasi");
  const btnStatic = h("button", { type: "button", class: "btn sm ghost", onclick: () => setMode("static") }, "Statis");
  const btnIntro = h("button", { type: "button", class: "btn sm ghost", onclick: () => { tick++; draw(true); } }, "Putar intro");
  const el = h("div", { class: "pv" },
    h("div", { class: "row between" }, h("b", null, "Pratinjau"), h("div", { class: "row gap" }, btnAnim, btnStatic, btnIntro)),
    stage,
    h("p", { class: "fld-h" }, "Scale mengatur ukuran bingkai/efek terhadap avatar (nameplate tidak memakai scale)."));

  function setMode(m) {
    mode = m;
    btnAnim.className = "btn sm" + (m === "anim" ? "" : " ghost");
    btnStatic.className = "btn sm" + (m === "static" ? "" : " ghost");
    draw();
  }
  const bust = (u) => (tick ? u + (u.includes("?") ? "&" : "?") + "t=" + tick : u);
  const img = (src, cls) => {
    const i = h("img", { class: cls, alt: "", src, decoding: "async", referrerpolicy: "no-referrer" });
    i.addEventListener("error", () => i.classList.add("broken"));
    return i;
  };

  function draw(intro = false) {
    const f = last;
    btnIntro.hidden = !(f.type === "profile_effect" && f.intro_url);
    const url = intro && f.intro_url ? f.intro_url : (mode === "anim" ? f.animated_url : f.static_url);
    if (!f.type) { stage.replaceChildren(h("p", { class: "muted" }, "Pilih tipe item untuk melihat pratinjau.")); return; }
    if (!url || !/^https:\/\//.test(url)) { stage.replaceChildren(h("p", { class: "muted" }, "Isi/unggah gambar dulu.")); return; }
    const u = bust(url);
    if (f.type === "avatar_frame") {
      const size = frameSize(AV, f.scale);
      stage.replaceChildren(h("div", { class: "pv-av", style: { width: AV + "px", height: AV + "px" } },
        h("div", { class: "pv-face" }, "N"),
        img(u, "pv-frame"),
      ));
      stage.firstChild.lastChild.style.width = size + "px";
      stage.firstChild.lastChild.style.height = size + "px";
    } else if (f.type === "nameplate") {
      stage.replaceChildren(h("div", { class: "pv-plate" }, img(u, "pv-plate-img"), h("span", { class: "pv-plate-t" }, "Nama Pengguna")));
    } else {
      const eff = img(u, "pv-effect");
      eff.style.transform = `scale(${frameSize(1, f.scale)})`;
      stage.replaceChildren(h("div", { class: "pv-card" },
        h("div", { class: "pv-banner" }),
        h("div", { class: "pv-face sm" }, "N"),
        h("b", null, "Nama Pengguna"),
        h("span", { class: "muted" }, "@username"),
        eff));
    }
  }
  return { el, update(f) { last = f; draw(); } };
}
