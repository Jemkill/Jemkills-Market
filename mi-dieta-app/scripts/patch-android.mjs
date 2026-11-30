// Ajustes del proyecto Android generado por `cap add android`:
//  - descarga automática del modelo OCR de ML Kit al instalar la app
//  - nombre visible "Mi dieta"
import { readFileSync, writeFileSync, existsSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const manifest = join(root, "android/app/src/main/AndroidManifest.xml");
const strings = join(root, "android/app/src/main/res/values/strings.xml");

if (!existsSync(manifest)) {
  console.error("No existe android/. Ejecuta antes: npx cap add android");
  process.exit(1);
}

let m = readFileSync(manifest, "utf8");
if (!m.includes("com.google.mlkit.vision.DEPENDENCIES")) {
  m = m.replace(
    /(<application[^>]*>)/,
    `$1\n        <meta-data android:name="com.google.mlkit.vision.DEPENDENCIES" android:value="ocr" />`
  );
  writeFileSync(manifest, m);
  console.log("AndroidManifest: añadido modelo OCR de ML Kit");
}

if (existsSync(strings)) {
  let s = readFileSync(strings, "utf8");
  s = s.replace(/(<string name="app_name">)[^<]*(<\/string>)/, "$1Mi dieta$2")
       .replace(/(<string name="title_activity_main">)[^<]*(<\/string>)/, "$1Mi dieta$2");
  writeFileSync(strings, s);
}
console.log("Proyecto Android ajustado");
