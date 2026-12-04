// Generates PWA PNG icons + Android launcher icons from the SVG sources
// (run: npm run icons).
import sharp from "sharp";
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const __dirname = dirname(fileURLToPath(import.meta.url));
const root = join(__dirname, "..");
const iconsDir = join(root, "public", "icons");

const icon = readFileSync(join(iconsDir, "icon.svg"));
const maskable = readFileSync(join(iconsDir, "maskable.svg"));
const fg = readFileSync(join(iconsDir, "adaptive-foreground.svg"));
const bg = readFileSync(join(iconsDir, "adaptive-background.svg"));

// ---- PWA icons ----
const outputs = [
  [icon, 192, "icon-192.png"],
  [icon, 512, "icon-512.png"],
  [icon, 180, "apple-touch-icon-180.png"],
  [icon, 32, "favicon-32.png"],
  [maskable, 192, "icon-maskable-192.png"],
  [maskable, 512, "icon-maskable-512.png"],
];

for (const [src, size, name] of outputs) {
  await sharp(src).resize(size, size).png().toFile(join(iconsDir, name));
  console.log("✓", name, `${size}x${size}`);
}

// ---- Android launcher icons ----
const mipmapRoot = join(root, "android", "app", "src", "main", "res");
// Legacy icon px per density bucket.
const legacySizes = { mdpi: 48, hdpi: 72, xhdpi: 96, xxhdpi: 144, xxxhdpi: 192 };
// Adaptive layer px per density bucket (the full 108dp canvas).
const adaptiveSizes = { mdpi: 108, hdpi: 162, xhdpi: 216, xxhdpi: 324, xxxhdpi: 432 };

for (const [density, px] of Object.entries(legacySizes)) {
  const dir = join(mipmapRoot, `mipmap-${density}`);
  mkdirSync(dir, { recursive: true });

  await sharp(icon).resize(px, px).png().toFile(join(dir, "ic_launcher.png"));

  // Circle mask must match the target size to composite.
  const circleMask = Buffer.from(
    `<svg width="${px}" height="${px}"><circle cx="${px / 2}" cy="${px / 2}" r="${px / 2}" fill="#000"/></svg>`,
  );

  await sharp(icon)
    .resize(px, px)
    .composite([{ input: circleMask, blend: "dest-in" }])
    .png()
    .toFile(join(dir, "ic_launcher_round.png"));

  console.log("✓", `mipmap-${density}/ic_launcher{.png,_round.png}`, `${px}x${px}`);
}

for (const [density, px] of Object.entries(adaptiveSizes)) {
  const dir = join(mipmapRoot, `mipmap-${density}`);
  mkdirSync(dir, { recursive: true });

  await sharp(fg).resize(px, px).png().toFile(join(dir, "ic_launcher_foreground.png"));
  await sharp(bg).resize(px, px).png().toFile(join(dir, "ic_launcher_background.png"));

  console.log("✓", `mipmap-${density}/ic_launcher_{foreground,background}.png`, `${px}x${px}`);
}

// ---- Adaptive icon XML (vector-capable devices, API 26+) ----
const anydpi = join(mipmapRoot, "mipmap-anydpi-v26");
mkdirSync(anydpi, { recursive: true });

const adaptiveXml = `<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@mipmap/ic_launcher_background"/>
    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>
</adaptive-icon>
`;

writeFileSync(join(anydpi, "ic_launcher.xml"), adaptiveXml);
writeFileSync(join(anydpi, "ic_launcher_round.xml"), adaptiveXml);

console.log("✓", "mipmap-anydpi-v26/ic_launcher.xml + ic_launcher_round.xml");
console.log("Done.");
