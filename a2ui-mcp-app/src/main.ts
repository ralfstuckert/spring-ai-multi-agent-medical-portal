import "./zod-jitless";
import { App, applyDocumentTheme } from "@modelcontextprotocol/ext-apps";
import { MessageProcessor } from "@a2ui/web_core";
import { basicCatalog, setMarkdownRenderer } from "@a2ui/web_core/catalogs/basic/v1";
// Registers the version-agnostic <a2ui-surface> element
import "@a2ui/lit";
import { accentHue } from "./accent";
import { renderMarkdown } from "./markdown";

/** Key of the A2UI messages in `_meta` of a tool result, as the A2UI extension for MCP names it. */
const A2UI_META_KEY = "org.a2ui/ui";

/** Tool of the portal that takes a click of the patient; only the app may call it. */
const ACTION_TOOL = "conversation_action";

/** Tool of the portal that returns the current state of a conversation with its surface; only the app may call it. */
const VIEW_TOOL = "conversation_view";

/** After this time without an answer of the portal the view shows what the host passed. */
const RESTORE_TIMEOUT_MS = 2000;

type ToolResult = {
  structuredContent?: Record<string, unknown>;
  isError?: boolean;
  _meta?: Record<string, unknown>;
};
type A2uiMessage = { createSurface?: { surfaceId: string; metadata?: unknown }; [key: string]: unknown };

const surfaceElement = document.getElementById("surface")!;
const statusElement = document.getElementById("status")!;
let conversationId: string | undefined;

setMarkdownRenderer(async (text: string) => renderMarkdown(text));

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
    })) as ToolResult & { content?: { type: string; text?: string }[] };
    // A failed click comes as tool error, not as exception: show it, the surface stays as it is
    if (result.isError) {
      const text = result.content?.find((block) => block.type === "text")?.text;
      statusElement.textContent = `Der Klick ist nicht angekommen: ${text ?? "unbekannter Fehler"}. Bitte noch einmal versuchen.`;
      return;
    }
    applyToolResult(result);
    statusElement.textContent = "";
    void tellModel(result);
  } catch (error) {
    statusElement.textContent = `Fehler: ${String(error)}`;
  } finally {
    surfaceElement.inert = false;
  }
});

/**
 * Tells the model of the host what the agent answered to a click: the click went to the
 * portal past the model, which would otherwise still see the state before it. The host adds
 * the text to the next turn of the model; a newer text replaces the older one.
 */
async function tellModel(result: ToolResult) {
  const reply = result.structuredContent?.["assistantMessage"];
  if (typeof reply !== "string" || !app.getHostCapabilities()?.updateModelContext) {
    return;
  }
  try {
    await app.updateModelContext({
      content: [{ type: "text", text: `Stand der Terminbuchung nach einem Klick des Patienten in der Ansicht: ${reply}` }],
    });
  } catch (error) {
    // The surface stays usable; only the model misses the latest state
    console.warn("Model context not updated", error);
  }
}

/** The A2UI messages of a tool result, in `_meta`, which hosts pass to the app but not to the model. */
function a2uiMessages(result: ToolResult): A2uiMessage[] {
  const meta = result._meta?.[A2UI_META_KEY] as { messages?: unknown } | undefined;
  return Array.isArray(meta?.messages) ? (meta.messages as A2uiMessage[]) : [];
}

/** Shows the A2UI surface of a tool result; each new surface replaces the shown one. */
function applyToolResult(result: ToolResult) {
  const id = result.structuredContent?.["conversationId"];
  if (typeof id === "string") {
    conversationId = id;
  }
  for (const message of a2uiMessages(result)) {
    const surfaceId = message.createSurface?.surfaceId;
    // A surface may be sent again, for example after a click: start it afresh
    if (surfaceId && processor.model.getSurface(surfaceId)) {
      processor.processMessages([{ version: "1.0", deleteSurface: { surfaceId } }] as never);
    }
    processor.processMessages([message] as never);
    if (surfaceId) {
      useAccent(accentHue(message.createSurface));
      show(surfaceId);
    }
  }
}

/** Set at the root, where the color scheme derives its colors; without a hue its default applies. */
function useAccent(hue: number | undefined) {
  const style = document.documentElement.style;
  if (hue === undefined) {
    style.removeProperty("--portal-accent-hue");
  } else {
    style.setProperty("--portal-accent-hue", String(hue));
  }
}

function show(surfaceId: string) {
  const element = document.createElement("a2ui-surface") as HTMLElement & { surface: unknown };
  element.surface = processor.model.getSurface(surfaceId);
  surfaceElement.replaceChildren(element);
}

/**
 * The current state of the conversation, if the portal has one with a surface. A host may load
 * the app again, for example after a change of the chat, and then passes the first result once
 * more, whatever the patient has chosen since. The app cannot tell this from the first load.
 */
async function currentState(result: ToolResult): Promise<ToolResult | undefined> {
  const id = result.structuredContent?.["conversationId"];
  if (typeof id !== "string") {
    return undefined;
  }
  try {
    const current = (await app.callServerTool(
      { name: VIEW_TOOL, arguments: { conversationId: id } },
      { timeout: RESTORE_TIMEOUT_MS },
    )) as ToolResult;
    return !current.isError && a2uiMessages(current).length > 0 ? current : undefined;
  } catch (error) {
    console.warn("Current state not available", error);
    return undefined;
  }
}

// Shows nothing before the state is known: outdated times could be clicked
app.ontoolresult = async (params) => {
  const result = params as ToolResult;
  applyToolResult((await currentState(result)) ?? result);
};

/** Light or dark like the host; one that names neither leaves it to the operating system. */
function followTheme(theme: "light" | "dark" | undefined) {
  if (theme) {
    applyDocumentTheme(theme);
  }
}
app.onhostcontextchanged = (context) => followTheme(context.theme);
await app.connect();
followTheme(app.getHostContext()?.theme);
