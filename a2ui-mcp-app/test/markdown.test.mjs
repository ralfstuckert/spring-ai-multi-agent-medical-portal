import assert from "node:assert/strict";
import { test } from "node:test";
import { renderMarkdown } from "../src/markdown.ts";

test("turns a leading # into a heading", () => {
  assert.equal(renderMarkdown("### Passt dieser Termin?"), "<h3>Passt dieser Termin?</h3>");
  assert.equal(renderMarkdown("#### Praxis Mitte Berlin"), "<h4>Praxis Mitte Berlin</h4>");
});

test("keeps other text as it is", () => {
  for (const text of ["09:10", "#1 in Berlin", "Praxis *Mitte* _Nord_", "Zeile\n### keine Überschrift"]) {
    assert.equal(renderMarkdown(text), text);
  }
});

test("shows markup of a provider as text", () => {
  assert.equal(
    renderMarkdown(`#### <img src=x onerror="alert('x')"> & Co`),
    "<h4>&lt;img src=x onerror=&quot;alert(&#39;x&#39;)&quot;&gt; &amp; Co</h4>",
  );
  assert.equal(renderMarkdown("<b>fett</b>"), "&lt;b&gt;fett&lt;/b&gt;");
});
