// Converts Phosphor SVGs into Android VectorDrawables.
// Usage: node tools/phosphor-to-vd.js <phosphor-core/assets dir> <out res/drawable dir>
// Icon list: tools/phosphor-icons.txt. Phosphor Icons are MIT licensed.
const fs = require("fs");
const path = require("path");
const [src, out] = process.argv.slice(2);
const lines = fs.readFileSync(path.join(__dirname, "phosphor-icons.txt"), "utf8")
  .split("\n").map(l => l.trim()).filter(l => l && !l.startsWith("#"));
let ok = 0;
const missing = [];
for (const line of lines) {
  const [style, ...names] = line.split(/\s+/);
  for (const name of names) {
    const file = path.join(src, style, style === "regular" ? `${name}.svg` : `${name}-${style}.svg`);
    if (!fs.existsSync(file)) { missing.push(`${style}/${name}`); continue; }
    const svg = fs.readFileSync(file, "utf8");
    const paths = [...svg.matchAll(/<path([^>]*?)d="([^"]+)"([^>]*)\/>/g)].map(m => {
      const attrs = m[1] + m[3];
      const op = /opacity="([\d.]+)"/.exec(attrs);
      return `    <path android:fillColor="#FF000000"${op ? ` android:fillAlpha="${op[1]}"` : ""} android:pathData="${m[2]}" />`;
    });
    if (paths.length === 0) { missing.push(`${style}/${name} (no paths)`); continue; }
    const xml = `<?xml version="1.0" encoding="utf-8"?>
<!-- Phosphor Icons (MIT) ${style}/${name} -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="256" android:viewportHeight="256">
${paths.join("\n")}
</vector>
`;
    fs.writeFileSync(path.join(out, `ph_${name.replace(/-/g, "_")}_${style}.xml`), xml);
    ok++;
  }
}
console.log(`wrote ${ok} icons`);
if (missing.length) console.log("missing: " + missing.join(", "));
