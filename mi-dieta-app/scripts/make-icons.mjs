// Genera las imágenes fuente que usa @capacitor/assets a partir de assets/salad.svg.
//   assets/icon-only.png        icono completo (fondo + ensaladera), 1024 px
//   assets/icon-foreground.png  primer plano del icono adaptativo
//   assets/icon-background.png  fondo del icono adaptativo
//   assets/splash.png / splash-dark.png  pantalla de arranque
import sharp from "sharp";
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const dir = join(dirname(fileURLToPath(import.meta.url)), "..", "assets");
const svg = readFileSync(join(dir, "salad.svg"));
const VERDE = "#2E6A4F";

const solid = (size, color) => sharp({ create: { width: size, height: size, channels: 4, background: color } });
const art = (size) => sharp(svg, { density: 300 }).resize(size, size).png().toBuffer();

// Fondo con un degradado suave
const bgSvg = Buffer.from(`<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024">
  <defs><radialGradient id="g" cx="50%" cy="35%" r="75%"><stop offset="0" stop-color="#3F8A66"/><stop offset="1" stop-color="${VERDE}"/></radialGradient></defs>
  <rect width="1024" height="1024" fill="url(#g)"/></svg>`);

await sharp(bgSvg).png().toFile(join(dir, "icon-background.png"));
await sharp(svg, { density: 300 }).resize(1024, 1024).png().toFile(join(dir, "icon-foreground.png"));

// Icono clásico: la ensaladera algo más grande, sobre el fondo
const big = await art(1240);
const bigCrop = await sharp(big).extract({ left: 108, top: 108, width: 1024, height: 1024 }).toBuffer();
await sharp(bgSvg).composite([{ input: bigCrop }]).png().toFile(join(dir, "icon-only.png"));

for (const [name, color] of [["splash.png", "#EEF2EF"], ["splash-dark.png", "#111714"]]) {
  const logo = await sharp(await sharp(bgSvg).composite([{ input: bigCrop }]).png().toBuffer())
    .resize(640, 640)
    .composite([{ input: Buffer.from('<svg width="640" height="640"><rect width="640" height="640" rx="150" fill="#fff"/></svg>'), blend: "dest-in" }])
    .png().toBuffer();
  await solid(2732, color).composite([{ input: logo, gravity: "center" }]).png().toFile(join(dir, name));
}
console.log("Imágenes de icono y splash generadas en assets/");
