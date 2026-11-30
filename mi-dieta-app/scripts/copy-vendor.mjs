// Copia el runtime de Capacitor (build IIFE, sin bundler) a www/vendor.
// La app es un único HTML sin empaquetador: los plugins nativos se usan con
// capacitorExports.registerPlugin("Nombre"), que habla directamente con Android.
import { mkdirSync, copyFileSync } from "node:fs";
import { createRequire } from "node:module";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const require = createRequire(join(root, "package.json"));
const coreDir = dirname(require.resolve("@capacitor/core/package.json"));

mkdirSync(join(root, "www", "vendor"), { recursive: true });
copyFileSync(join(coreDir, "dist", "capacitor.js"), join(root, "www", "vendor", "capacitor.js"));
console.log("www/vendor/capacitor.js listo");
