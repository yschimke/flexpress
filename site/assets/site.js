// Plays each .demo on the page with the TypeScript Remote Compose player (player.js, `RC`).

const still = matchMedia("(prefers-reduced-motion: reduce)");
const players = new Set();
let paused = still.matches;

async function play(demo) {
  const stage = demo.querySelector(".stage");
  const width = Number(demo.dataset.width);
  const height = Number(demo.dataset.height);
  const response = await fetch(demo.dataset.src);
  if (!response.ok) throw new Error(`${demo.dataset.src}: ${response.status}`);
  const bytes = await response.arrayBuffer();

  const { player, canvas, loadFromArrayBuffer } = RC.createPlayer(stage, {});
  // Sizes in the documents are in dp. The density that makes `width` dp fill the stage, in
  // physical pixels, is what scales them.
  const fit = () => {
    const density = (stage.clientWidth * devicePixelRatio) / width;
    if (!density || density === player.getDensity()) return;
    player.setDensity(density);
    player.resize(Math.round(width * density), Math.round(height * density));
  };
  const release = player.holdFrames();
  fit();
  await loadFromArrayBuffer(bytes);
  // Again now that there is a document to lay out.
  player.resize(canvas.width, canvas.height);
  release();

  const host = RC.createHostApi(player);
  for (const input of demo.querySelectorAll("input")) {
    const output = input.parentElement.querySelector("output");
    const set = () => {
      let value = input.value;
      if (input.type === "range") {
        value = Number(value);
        output.value = input.value;
      } else {
        const known = input.dataset.characters;
        value = [...value.toUpperCase()].filter((c) => known.includes(c)).join("");
      }
      host.set(`USER:${input.dataset.name}`, value);
    };
    input.addEventListener("input", set);
    set();
  }
  new ResizeObserver(fit).observe(stage);

  // A demo with nothing to set moves by itself, unless it waits for a tap.
  if (demo.dataset.moves !== undefined) {
    players.add(player);
    if (paused) player.pause();
  }
  demo.classList.add("playing");
}

// Each starts as it comes near the screen. The player stops drawing one that has scrolled away.
const near = new IntersectionObserver(
  (entries) => {
    for (const { isIntersecting, target } of entries) {
      if (!isIntersecting) continue;
      near.unobserve(target);
      play(target).catch((error) => {
        console.error(error);
        target.classList.add("failed");
        target.querySelector(".stage").textContent = "This demo could not be played.";
      });
    }
  },
  { rootMargin: "300px" },
);
document.querySelectorAll(".demo").forEach((demo) => near.observe(demo));

const button = document.querySelector(".pause");
if (button) {
  const show = () => (button.textContent = paused ? "Play animations" : "Pause animations");
  button.hidden = false;
  button.addEventListener("click", () => {
    paused = !paused;
    players.forEach((player) => (paused ? player.pause() : player.play()));
    show();
  });
  show();
}

// Moving across the hero sets its axes: left to right for width, bottom to top for weight.
const hero = document.querySelector("#demo-hero");
if (hero) {
  const stage = hero.querySelector(".stage");
  const [weight, width] = ["wght", "wdth"].map((n) => hero.querySelector(`[data-name=${n}]`));
  const set = (input, part) => {
    const [min, max] = [Number(input.min), Number(input.max)];
    input.value = min + (max - min) * Math.min(1, Math.max(0, part));
    input.dispatchEvent(new Event("input"));
  };
  let touched = false;
  hero.addEventListener("pointerdown", () => (touched = true));
  hero.addEventListener("keydown", () => (touched = true));
  stage.addEventListener("pointermove", (event) => {
    touched = true;
    const box = stage.getBoundingClientRect();
    set(width, (event.clientX - box.left) / box.width);
    set(weight, 1 - (event.clientY - box.top) / box.height);
  });
  // Once, on arrival: from thin and narrow to where the sliders start.
  if (!still.matches) {
    const ends = [weight, width].map((i) => (i.value - i.min) / (i.max - i.min));
    const start = performance.now();
    const step = (now) => {
      if (touched) return;
      const t = Math.min(1, Math.max(0, now - start) / 1400);
      const eased = 1 - (1 - t) ** 4;
      set(weight, ends[0] * eased);
      set(width, ends[1] * eased);
      if (t < 1) requestAnimationFrame(step);
    };
    requestAnimationFrame(step);
  }
}
