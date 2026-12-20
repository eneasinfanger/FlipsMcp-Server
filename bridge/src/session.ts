import { spawn, type ChildProcess } from "node:child_process";
import { closeSync, existsSync, openSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { connection, installMissing, missingPlugins, startCommand, type Connection } from "./config.js";

export const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));
/** The project folders with the built jars: this plugin (bridge/dist/ is two levels below) and its sibling FlipsHttp. */
const PROJECTS = (() => {
  const mcp = resolve(dirname(fileURLToPath(import.meta.url)), "..", "..");
  return { FlipsMcp: mcp, FlipsHttp: join(mcp, "..", "FlipsHttp") };
})();
const LAUNCH_LOG = join(tmpdir(), "flipsmcp-server.log");

export function tail(file: string, lines = 30): string {
  try {
    return readFileSync(file, "utf8").split(/\r?\n/).slice(-lines).join("\n");
  } catch {
    return "";
  }
}

/** The server folder this bridge works with and the process it started there, if any. */
export class ServerSession {
  dir: string | undefined;
  private child: ChildProcess | undefined;
  private exit: { code: number | null; signal: string | null } | undefined;

  constructor(private readonly env: NodeJS.ProcessEnv) {}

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
      throw new Error("The server is not running. Call start_server with the server folder first.");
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

  status() {
    return {
      dir: this.dir,
      launchedByBridge: !!this.child,
      processRunning: this.childAlive(),
      exit: this.exit,
    };
  }

  /** Switches to another server folder. Only allowed if nothing answers or runs for the current one. */
  async useDir(arg: string): Promise<void> {
    const dir = resolve(arg);
    if (!existsSync(dir)) throw new Error(`No such folder: ${dir}`);
    if (this.dir && this.dir !== dir && (this.childAlive() || (await this.reachable()))) {
      throw new Error(`The server in ${this.dir} is still running, call stop_server first.`);
    }
    if (this.dir !== dir) {
      this.child = undefined;
      this.exit = undefined;
    }
    this.dir = dir;
  }

  /** Starts the server in the current folder and returns once the endpoint answers. */
  async start(timeoutSeconds: number, install: boolean): Promise<Record<string, unknown>> {
    const dir = this.dir!;
    if (await this.reachable()) return { alreadyRunning: true, dir };
    let installed: string[] = [];
    if (install) {
      installed = installMissing(dir, PROJECTS, this.env);
    }
    const missing = missingPlugins(dir);
    if (missing.length) {
      throw new Error(`Not installed in ${join(dir, "plugins")}: ${missing.join(", ")}. Pass install: true to copy the built jars. The server was not started.`);
    }
    const fd = openSync(LAUNCH_LOG, "w");
    this.exit = undefined;
    const command = startCommand(dir, this.env);
    const child = spawn(command, { cwd: dir, shell: true, stdio: ["ignore", fd, fd], windowsHide: true });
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
        throw new Error(`The server exited during start (code ${exited.code}). Log:\n${tail(LAUNCH_LOG)}`);
      }
      if (await this.reachable()) return { started: true, dir, command, pid: child.pid, ...(installed.length ? { installed } : {}) };
    }
    throw new Error(`Timed out waiting for the server. Log:\n${tail(LAUNCH_LOG)}`);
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
    return this.dir ? tail(join(this.dir, "logs", "latest.log"), lines) : "";
  }

  launchLog(lines: number): string {
    return tail(LAUNCH_LOG, lines);
  }
}
