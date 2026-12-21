import { spawn, type ChildProcess } from "node:child_process";
import { closeSync, existsSync, openSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { basename, dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { CACHE_DIR, remoteJars } from "./plugins.js";
import { connection, installMissing, missingPlugins, startCommand, type Connection } from "./config.js";

export const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

/** The project folders with the built jars: this plugin (bridge/dist/ is two levels below) and its sibling FlipsHttp. */
const PROJECTS = (() => {
  const mcp = resolve(dirname(fileURLToPath(import.meta.url)), "..", "..");
  return { FlipsMcp: mcp, FlipsHttp: join(mcp, "..", "FlipsHttp") };
})();

export function tail(file: string, lines = 30): string {
  try {
    return readFileSync(file, "utf8").split(/\r?\n/).slice(-lines).join("\n");
  } catch {
    return "";
  }
}

/** One server folder and the process this bridge started there, if any. */
export class ManagedServer {
  private child: ChildProcess | undefined;
  private exit: { code: number | null; signal: string | null } | undefined;
  readonly launchLogFile: string;

  constructor(readonly dir: string, private readonly env: NodeJS.ProcessEnv) {
    this.launchLogFile = join(tmpdir(), `flipsmcp-server-${basename(dir).replace(/[^A-Za-z0-9_.-]/g, "_")}.log`);
  }

  connection(): Connection | undefined {
    return connection(this.dir, this.env);
  }

  /** Whether the MCP endpoint answers. 401 counts, it means the plugin is there and wants a token. */
  async reachable(): Promise<boolean> {
    const conn = this.connection();
    if (!conn) return false;
    try {
      const res = await fetch(conn.url, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${conn.token}` },
        body: JSON.stringify({ jsonrpc: "2.0", id: 0, method: "ping" }),
        signal: AbortSignal.timeout(3000),
      });
      return res.ok || res.status === 401;
    } catch {
      return false;
    }
  }

  /** Sends one JSON-RPC request to the plugin and returns its `result`. */
  async rpc(method: string, params: unknown, timeoutMs = 300_000): Promise<any> {
    const conn = this.connection();
    if (!conn || !(await this.reachable())) {
      throw new Error(`The server in ${this.dir} is not running. Call start_server first.`);
    }
    const res = await fetch(conn.url, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${conn.token}` },
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method, params }),
      signal: AbortSignal.timeout(timeoutMs),
    });
    if (res.status === 401) throw new Error("The plugin refused the token, check plugins/FlipsMcp/config.yml or FLIPSMCP_TOKEN.");
    const json: any = await res.json();
    if (json.error) throw new Error(json.error.message ?? JSON.stringify(json.error));
    return json.result;
  }

  private exited() {
    return this.exit;
  }

  childAlive(): boolean {
    return !!this.child && !this.exit;
  }

  async status() {
    const processRunning = this.childAlive();
    return {
      dir: this.dir,
      url: this.connection()?.url,
      reachable: await this.reachable(),
      launchedByBridge: !!this.child,
      processRunning,
      exit: this.exit,
      ...(this.child && !processRunning ? { log: tail(this.launchLogFile, 25) } : {}),
    };
  }

  /** Starts the server and returns once the endpoint answers. */
  async start(timeoutSeconds: number, install: boolean): Promise<Record<string, unknown>> {
    if (await this.reachable()) return { alreadyRunning: true, dir: this.dir };
    const installed = install ? await installMissing(this.dir, PROJECTS, this.env, remoteJars(), CACHE_DIR) : [];
    const missing = missingPlugins(this.dir);
    if (missing.length) {
      throw new Error(`Not installed in ${join(this.dir, "plugins")}: ${missing.join(", ")}. Pass install: true to copy the built jars. The server was not started.`);
    }
    const fd = openSync(this.launchLogFile, "w");
    this.exit = undefined;
    const command = startCommand(this.dir, this.env);
    const child = spawn(command, { cwd: this.dir, shell: true, stdio: ["ignore", fd, fd], windowsHide: true });
    closeSync(fd);
    child.on("exit", (code, signal) => {
      this.exit = { code, signal };
    });
    child.unref();
    this.child = child;

    const deadline = Date.now() + timeoutSeconds * 1000;
    while (Date.now() < deadline) {
      await sleep(2000);
      const exited = this.exited();
      if (exited) {
        throw new Error(`The server exited during start (code ${exited.code}). Log:\n${tail(this.launchLogFile)}`);
      }
      if (await this.reachable()) return { started: true, dir: this.dir, command, pid: child.pid, ...(installed.length ? { installed } : {}) };
    }
    throw new Error(`Timed out waiting for the server. If another server uses the same FlipsHttp port, give this one its own. Log:\n${tail(this.launchLogFile)}`);
  }

  /** Waits for the endpoint to go away, then kills the process tree if this bridge started it and it still runs. */
  async awaitStopped(timeoutSeconds: number): Promise<{ stopped: boolean; killed: boolean }> {
    const deadline = Date.now() + timeoutSeconds * 1000;
    while (Date.now() < deadline && ((await this.reachable()) || this.childAlive())) await sleep(1000);
    const answering = await this.reachable();
    let killed = false;
    if (this.child && !this.exit) {
      if (process.platform === "win32") {
        spawn("taskkill", ["/PID", String(this.child.pid), "/T", "/F"], { stdio: "ignore" });
      } else {
        this.child.kill("SIGKILL");
      }
      killed = true;
    }
    return { stopped: !answering, killed };
  }

  serverLog(lines: number): string {
    return tail(join(this.dir, "logs", "latest.log"), lines);
  }
}

/** The servers of this bridge (one per Claude connection) and the one the tools talk to. */
export class ServerSession {
  private readonly servers = new Map<string, ManagedServer>();
  private activeDir: string | undefined;

  constructor(private readonly env: NodeJS.ProcessEnv) {}

  get active(): ManagedServer | undefined {
    return this.activeDir ? this.servers.get(this.activeDir) : undefined;
  }

  /** The server of a folder, or the active one without an argument. */
  find(dir?: string): ManagedServer {
    const server = dir ? this.servers.get(resolve(dir)) : this.active;
    if (!server) {
      throw new Error(dir ? `No server of this session in ${resolve(dir)}, use start_server.` : "No active server. Ask the user which server folder to use and call start_server with `dir`.");
    }
    return server;
  }

  /** Makes the server of a folder the active one, remembering it if it is new. */
  select(arg: string): ManagedServer {
    const dir = resolve(arg);
    if (!existsSync(dir)) throw new Error(`No such folder: ${dir}`);
    let server = this.servers.get(dir);
    if (!server) {
      server = new ManagedServer(dir, this.env);
      this.servers.set(dir, server);
    }
    this.activeDir = dir;
    return server;
  }

  /** Throws if another server of this session already listens on the address of this one. */
  checkPort(server: ManagedServer): void {
    const url = server.connection()?.url;
    for (const other of this.servers.values()) {
      if (other !== server && other.connection()?.url === url) {
        throw new Error(`${other.dir} already uses ${url}. Give this server its own port in plugins/FlipsHttp/config.yml.`);
      }
    }
  }

  async statusOfAll() {
    return { active: this.activeDir, servers: await Promise.all([...this.servers.values()].map((s) => s.status())) };
  }
}
