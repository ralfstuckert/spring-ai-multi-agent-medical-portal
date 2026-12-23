import { defineConfig } from "vite";
import { viteSingleFile } from "vite-plugin-singlefile";

// The host shows the app in a sandboxed iframe without a base URL, so everything has to
// be inlined into one HTML file.
export default defineConfig({
  plugins: [viteSingleFile()],
  build: {
    outDir: "target/classes/mcp-app",
    emptyOutDir: true,
    // The first browsers with light-dark(). For older ones the build would replace it by the
    // setting of the operating system, and the theme of the host would have no effect.
    cssTarget: ["chrome123", "firefox120", "safari17.5"],
  },
});
