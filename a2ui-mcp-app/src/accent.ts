/** Extension of the portal in the metadata of a surface, as A2UI 1.0 has no field for colors. */
const ACCENT_HUE_KEY = "portalAccentHue";

/** The hue of the agent that sent the surface, if it names a valid one from 0 to 359. */
export function accentHue(createSurface: unknown): number | undefined {
  const surface = createSurface as { metadata?: { extensions?: Record<string, unknown> } } | undefined;
  const hue = surface?.metadata?.extensions?.[ACCENT_HUE_KEY];
  return typeof hue === "number" && Number.isInteger(hue) && hue >= 0 && hue < 360 ? hue : undefined;
}
