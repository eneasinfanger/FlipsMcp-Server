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

const bridgeTools: ToolDef[] = [
  {
    name: "start_server",
    description:
      "Start the Minecraft server in a folder and wait until the MCP endpoint answers. The folder is the server directory (with plugins/); ask the user which one to use, there is no default. " +
      "Checks that the FlipsMcp and FlipsHttp jars are in plugins/; with install: true it copies the built jars that are missing (it never overwrites or deletes). Starts the FlipsDev*.jar of plugins/ if present (it builds and deploys the plugins first), else java -jar server.jar nogui. " +
      "Does nothing if the server already answers. All other tools only work while the server runs.",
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
    name: "server_status",
    description: "Whether the server answers, the folder in use and whether the process started by start_server is alive (with the end of its start log if it died).",
    inputSchema: { type: "object", properties: {} },
  },
  {
    name: "stop_server",
    description:
      "Save and stop the server through the plugin and wait up to 60 seconds. A process started by start_server that is still alive afterwards is killed; a server started by someone else is only asked to stop.",
    inputSchema: { type: "object", properties: {} },
  },
  {
    name: "get_server_log",
    description: "The end of logs/latest.log of the server folder, for errors while starting or running.",
    inputSchema: { type: "object", properties: { lines: { type: "integer", minimum: 1, maximum: 500 } } },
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
      if (args.dir) await session.useDir(args.dir);
      if (!session.dir) throw new Error("No server folder yet. Ask the user which server to use and pass it as `dir`.");
      return text(await session.start(args.timeoutSeconds ?? 240, args.install === true));
    }
    case "server_status": {
      const running = await session.reachable();
      const status = session.status();
      return text({
        reachable: running,
        ...status,
        ...(status.launchedByBridge && !status.processRunning ? { log: session.launchLog(25) } : {}),
      });
    }
    case "stop_server": {
      if (!(await session.reachable())) return text({ stopped: true, note: "The server was not running." });
      try {
        await session.rpc("tools/call", { name: SHUTDOWN, arguments: {} }, 10_000);
      } catch (e) {
        return text(`Could not ask the server to stop: ${(e as Error).message}`, true);
      }
      return text(await session.awaitStopped(60));
    }
    case "get_server_log":
      return text(session.serverLog(args.lines ?? 60) || "No log found. Has a server folder been set with start_server?");
    default:
      return undefined;
  }
}

const server = new Server({ name: "flipsmcp-server", version: "0.1.0" }, { capabilities: { tools: {} } });

server.setRequestHandler(ListToolsRequestSchema, async () => ({
  tools: [...bridgeTools, ...pluginTools.filter((t) => t.name !== SHUTDOWN)],
}));

server.setRequestHandler(CallToolRequestSchema, async (request) => {
  const { name, arguments: args = {} } = request.params;
  try {
    if (bridgeTools.some((t) => t.name === name)) return (await callBridgeTool(name, args))!;
    if (!pluginTools.some((t) => t.name === name) || name === SHUTDOWN) return text(`Unknown tool: ${name}`, true);
    return await session.rpc("tools/call", { name, arguments: args });
  } catch (e) {
    return text((e as Error).message, true);
  }
});

await server.connect(new StdioServerTransport());
