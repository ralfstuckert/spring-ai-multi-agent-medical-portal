import "./zod-jitless";
import { App } from "@modelcontextprotocol/ext-apps";
import { MessageProcessor } from "@a2ui/web_core";
import { basicCatalog } from "@a2ui/web_core/catalogs/basic/v1";
// Registers the version-agnostic <a2ui-surface> element
import "@a2ui/lit";

/** Media type of A2UI messages in a tool result. */
const A2UI_MIME_TYPE = "application/a2ui+json";

/** Tool of the portal that takes a click of the patient; only the app may call it. */
const ACTION_TOOL = "conversation_action";

type Content = { type: string; resource?: { mimeType?: string; text?: string } };
type ToolResult = { content?: Content[]; structuredContent?: Record<string, unknown>; isError?: boolean };
type A2uiMessage = { createSurface?: { surfaceId: string }; [key: string]: unknown };

const surfaceElement = document.getElementById("surface")!;
const statusElement = document.getElementById("status")!;
let conversationId: string | undefined;

const app = new App({ name: "medical-portal-appointment", version: "0.1.0" });

const processor = new MessageProcessor([basicCatalog], async (action) => {
  if (!conversationId) {
    return;
  }
  // One click at a time: the surface waits for the reply of the agent
  surfaceElement.inert = true;
  statusElement.textContent = "…";
  try {
    const result = (await app.callServerTool({
      name: ACTION_TOOL,
      arguments: { conversationId, action: action.name, context: action.context ?? {}, surfaceId: action.surfaceId },
    })) as ToolResult;
    applyToolResult(result);
    statusElement.textContent = "";
  } catch (error) {
    statusElement.textContent = `Fehler: ${String(error)}`;
  } finally {
    surfaceElement.inert = false;
  }
});

/** Shows the A2UI surface of a tool result; each new surface replaces the shown one. */
function applyToolResult(result: ToolResult) {
  const id = result.structuredContent?.["conversationId"];
  if (typeof id === "string") {
    conversationId = id;
  }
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
}

app.ontoolresult = (params) => applyToolResult(params as ToolResult);
await app.connect();
