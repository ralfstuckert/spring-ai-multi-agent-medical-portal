import { defineConfig } from "vite";
import { viteSingleFile } from "vite-plugin-singlefile";

// The host shows the app in a sandboxed iframe without a base URL, so everything has to
// be inlined into one HTML file.
export default defineConfig({
  plugins: [viteSingleFile()],
  build: {
    outDir: "target/classes/mcp-app",
    emptyOutDir: true,
  },
});
