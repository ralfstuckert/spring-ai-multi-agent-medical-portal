import "./zod-jitless";
import { App } from "@modelcontextprotocol/ext-apps";
import { MessageProcessor } from "@a2ui/web_core";
import { basicCatalog } from "@a2ui/web_core/catalogs/basic/v1";
// Registers the version-agnostic <a2ui-surface> element
import "@a2ui/lit";

/** Media type of A2UI messages in a tool result. */
const A2UI_MIME_TYPE = "application/a2ui+json";

/** Field in the context of an action with the message a click sends as the patient. */
const MESSAGE_FIELD = "message";

type Content = { type: string; resource?: { mimeType?: string; text?: string } };
type ToolResult = { content?: Content[]; structuredContent?: Record<string, unknown>; isError?: boolean };
type A2uiMessage = { createSurface?: { surfaceId: string }; [key: string]: unknown };

const surfaceElement = document.getElementById("surface")!;
const statusElement = document.getElementById("status")!;
const app = new App({ name: "medical-portal-appointment", version: "0.1.0" });

/**
 * A click sends the message the agent put on the button as the patient through the host:
 * the model of the host then continues the dialog with `conversation_step` and knows
 * every step. A view takes one click; the reply comes as a new view.
 */
const processor = new MessageProcessor([basicCatalog], async (action) => {
  const text = (action.context as Record<string, unknown> | undefined)?.[MESSAGE_FIELD];
  if (typeof text !== "string") {
    return;
  }
  surfaceElement.inert = true;
  statusElement.textContent = `Gesendet: ${text}`;
  try {
    const result = app.getHostCapabilities()?.message
      ? await app.sendMessage({ role: "user", content: [{ type: "text", text }] })
      : { isError: true };
    if (!result.isError) {
      return;
    }
  } catch (error) {
    console.warn("Message not sent", error);
  }
  // Without messages of the app the patient types the answer
  statusElement.textContent = `Bitte im Chat schreiben: „${text}“`;
  surfaceElement.inert = false;
});

/** Shows the A2UI surface of a tool result; each new surface replaces the shown one. */
function applyToolResult(result: ToolResult) {
  for (const block of result.content ?? []) {
    if (block.type !== "resource" || block.resource?.mimeType !== A2UI_MIME_TYPE || !block.resource.text) {
      continue;
    }
    const messages = JSON.parse(block.resource.text) as A2uiMessage[];
    for (const message of messages) {
      const surfaceId = message.createSurface?.surfaceId;
      // A surface may be sent again, for example after a click: start it afresh
      if (surfaceId && processor.model.getSurface(surfaceId)) {
        processor.processMessages([{ version: "1.0", deleteSurface: { surfaceId } }] as never);
      }
      processor.processMessages([message] as never);
      if (surfaceId) {
        show(surfaceId);
      }
    }
  }
}

function show(surfaceId: string) {
  const element = document.createElement("a2ui-surface") as HTMLElement & { surface: unknown };
  element.surface = processor.model.getSurface(surfaceId);
  surfaceElement.replaceChildren(element);
  // A host that reuses the view for the reply makes it clickable again
  surfaceElement.inert = false;
  statusElement.textContent = "";
}

app.ontoolresult = (params) => applyToolResult(params as ToolResult);
await app.connect();
