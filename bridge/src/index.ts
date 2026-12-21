import { Server } from "@modelcontextprotocol/sdk/server/index.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { CallToolRequestSchema, ListToolsRequestSchema } from "@modelcontextprotocol/sdk/types.js";
import { readFileSync } from "node:fs";
import { ServerSession } from "./session.js";

interface ToolDef {
  name: string;
  description: string;
  inputSchema: unknown;
}

/** The tools of the plugin, written by its build. The bridge lists them even if the server is down. */
const pluginTools: ToolDef[] = JSON.parse(readFileSync(new URL("../tools.json", import.meta.url), "utf8"));
/** Called by stop_server, so it is not listed on its own. */
const SHUTDOWN = "shutdown_server";

/** Set by the release build (esbuild --define), undefined when run from tsc output. */
declare const BRIDGE_VERSION: string | undefined;

const bridgeTools: ToolDef[] = [
  {
    name: "start_server",
    description:
      "Start the Minecraft server in a folder and wait until the MCP endpoint answers. The folder is the server directory (with plugins/); ask the user which one to use, there is no default. " +
      "Checks that the FlipsMcp and FlipsHttp jars are in plugins/; with install: true it copies the built jars that are missing (it never overwrites or deletes). Starts the FlipsDev*.jar of plugins/ if present (it builds and deploys the plugins first), else java -jar server.jar nogui. " +
      "Makes this server the active one. Does nothing more if it already answers. Servers started earlier keep running, use_server switches back. All other tools only work while the active server runs.",
    inputSchema: {
      type: "object",
      properties: {
        dir: { type: "string", description: "Server folder. Optional once a server was started in this session." },
        install: { type: "boolean", description: "Copy the built FlipsMcp and FlipsHttp jars into plugins/ if they are missing." },
        timeoutSeconds: { type: "integer", minimum: 10, maximum: 900 },
      },
    },
  },
  {
    name: "use_server",
    description: "Make another server of this session the active one, the one all plugin tools talk to. The server must have been started with start_server in this session. Several servers can run at the same time, each needs its own FlipsHttp port.",
    inputSchema: { type: "object", properties: { dir: { type: "string" } }, required: ["dir"] },
  },
  {
    name: "server_status",
    description: "All servers of this session: folder, address, whether they answer, whether the process started by start_server is alive (with the end of its start log if it died), and which one is active.",
    inputSchema: { type: "object", properties: {} },
  },
  {
    name: "stop_server",
    description:
      "Save and stop a server through the plugin and wait up to 60 seconds. A process started by start_server that is still alive afterwards is killed; a server started by someone else is only asked to stop. Without dir it is the active server.",
    inputSchema: { type: "object", properties: { dir: { type: "string" } } },
  },
  {
    name: "get_server_log",
    description: "The end of logs/latest.log of a server folder (the active one without dir), for errors while starting or running.",
    inputSchema: { type: "object", properties: { dir: { type: "string" }, lines: { type: "integer", minimum: 1, maximum: 500 } } },
  },
];

const session = new ServerSession(process.env);

const text = (value: unknown, isError = false) => ({
  content: [{ type: "text" as const, text: typeof value === "string" ? value : JSON.stringify(value, null, 2) }],
  ...(isError ? { isError: true } : {}),
});

async function callBridgeTool(name: string, args: Record<string, any>) {
  switch (name) {
    case "start_server": {
      const dir = args.dir ?? session.active?.dir;
      if (!dir) throw new Error("No server folder yet. Ask the user which server to use and pass it as `dir`.");
      const target = session.select(dir);
      session.checkPort(target);
      return text(await target.start(args.timeoutSeconds ?? 240, args.install === true));
    }
    case "use_server":
      return text({ active: session.select(session.find(args.dir).dir).dir });
    case "server_status":
      return text(await session.statusOfAll());
    case "stop_server": {
      const target = session.find(args.dir);
      if (!(await target.reachable())) return text({ stopped: true, note: "The server was not running." });
      try {
        await target.rpc("tools/call", { name: SHUTDOWN, arguments: {} }, 10_000);
      } catch (e) {
        return text(`Could not ask the server to stop: ${(e as Error).message}`, true);
      }
      return text({ dir: target.dir, ...(await target.awaitStopped(60)) });
    }
    case "get_server_log":
      return text(session.find(args.dir).serverLog(args.lines ?? 60) || "No log found in logs/latest.log of the server folder.");
    default:
      return undefined;
  }
}

const server = new Server({ name: "flipsmcp-server", version: typeof BRIDGE_VERSION === "undefined" ? "dev" : BRIDGE_VERSION }, { capabilities: { tools: {} } });

server.setRequestHandler(ListToolsRequestSchema, async () => ({
  tools: [...bridgeTools, ...pluginTools.filter((t) => t.name !== SHUTDOWN)],
}));

server.setRequestHandler(CallToolRequestSchema, async (request) => {
  const { name, arguments: args = {} } = request.params;
  try {
    if (bridgeTools.some((t) => t.name === name)) return (await callBridgeTool(name, args))!;
    if (!pluginTools.some((t) => t.name === name) || name === SHUTDOWN) return text(`Unknown tool: ${name}`, true);
    return await session.find().rpc("tools/call", { name, arguments: args });
  } catch (e) {
    return text((e as Error).message, true);
  }
});

await server.connect(new StdioServerTransport());
