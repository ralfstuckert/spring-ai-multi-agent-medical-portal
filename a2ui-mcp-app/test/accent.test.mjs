import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { accentHue } from "../src/accent.ts";

const surface = (portalAccentHue) => ({ surfaceId: "s", metadata: { extensions: { portalAccentHue } } });

test("reads the hue of the agent", () => {
  assert.equal(accentHue(surface(0)), 0);
  assert.equal(accentHue(surface(359)), 359);
});

test("ignores a missing or invalid hue", () => {
  for (const hue of [undefined, null, "295", "0; color: red", -1, 360, 12.5, NaN]) {
    assert.equal(accentHue(surface(hue)), undefined);
  }
  for (const other of [undefined, {}, { metadata: {} }, { metadata: { extensions: {} } }]) {
    assert.equal(accentHue(other), undefined);
  }
});

const html = readFileSync(new URL("../index.html", import.meta.url), "utf8");
const COLOR = String.raw`#[0-9a-f]{6}|oklch\([\d.]+ [\d.]+ var\(--portal-accent-hue\)\)`;

/** The light and the dark color of a variable in the color scheme. */
function pair(name) {
  const match = new RegExp(String.raw`--a2ui-${name}: light-dark\((${COLOR}), (${COLOR})\)`).exec(html);
  assert.ok(match, `${name} is not defined as a pair`);
  return match.slice(1);
}

const clamp = (value) => Math.min(1, Math.max(0, value));

function luminance(color, hue) {
  const oklch = /^oklch\(([\d.]+) ([\d.]+)/.exec(color);
  let rgb;
  if (oklch) {
    const [L, C] = oklch.slice(1).map(Number);
    const a = C * Math.cos((hue * Math.PI) / 180);
    const b = C * Math.sin((hue * Math.PI) / 180);
    const l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3;
    const m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3;
    const s = (L - 0.0894841775 * a - 1.291485548 * b) ** 3;
    rgb = [
      4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
      -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
      -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
    ].map(clamp);
  } else {
    rgb = [1, 3, 5]
      .map((start) => parseInt(color.slice(start, start + 2), 16) / 255)
      .map((value) => (value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4));
  }
  return 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2];
}

function contrast(first, second, hue) {
  const [dark, light] = [luminance(first, hue), luminance(second, hue)].sort((x, y) => x - y);
  return (light + 0.05) / (dark + 0.05);
}

test("keeps every hue readable in light and dark", () => {
  for (const [text, ground] of [
    ["color-on-primary", "color-primary"],
    ["color-on-primary", "color-primary-hover"],
    ["color-on-secondary", "button-background"],
    ["color-on-secondary", "color-secondary-hover"],
    ["color-primary", "color-surface"], // icons on a card
  ]) {
    const [texts, grounds] = [pair(text), pair(ground)];
    for (let hue = 0; hue < 360; hue++) {
      for (const [index, theme] of ["light", "dark"].entries()) {
        const value = contrast(texts[index], grounds[index], hue);
        assert.ok(value >= 4.5, `${text} on ${ground}, ${theme}, hue ${hue}: ${value.toFixed(2)}`);
      }
    }
  }
});
