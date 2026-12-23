const ESCAPES: Record<string, string> = { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" };

/**
 * The little Markdown the agents use: a text that starts with `#` is a heading, everything
 * else stays as it is. The renderer inserts the result as HTML and names come from the
 * providers, so the text is always escaped.
 */
export function renderMarkdown(text: string): string {
  const escaped = text.replace(/[&<>"']/g, (character) => ESCAPES[character]);
  const heading = /^(#{1,6}) (.+)$/.exec(escaped);
  return heading ? `<h${heading[1].length}>${heading[2]}</h${heading[1].length}>` : escaped;
}
