import { copyFileSync, existsSync, mkdirSync, readdirSync, readFileSync, statSync } from "node:fs";
import { basename, join } from "node:path";
import { cachedDownload, type RemoteJar } from "./download.js";

export interface Connection {
  url: string;
  token: string;
}

/** The value of a top-level `key: value` line of a YAML file, without quotes. Enough for the plain scalars of our configs. */
export function yamlScalar(text: string, key: string): string | undefined {
  for (const line of text.split(/\r?\n/)) {
    const match = line.match(/^([A-Za-z0-9_-]+):\s*(.*?)\s*$/);
    if (match?.[1] !== key) continue;
    const value = match[2].replace(/\s+#.*$/, "");
    return value.replace(/^(['"])(.*)\1$/, "$2");
  }
  return undefined;
}

function readIfExists(file: string): string {
  return existsSync(file) ? readFileSync(file, "utf8") : "";
}

/**
 * Where the plugin listens and which token it wants. The environment overrides the files of the server folder,
 * which are read on every call because the token only exists after the first start.
 */
export function connection(dir: string | undefined, env: NodeJS.ProcessEnv): Connection | undefined {
  const url = env.FLIPSMCP_URL ?? (dir ? urlFromFiles(dir, env) : undefined);
  if (!url) return undefined;
  const token = env.FLIPSMCP_TOKEN
    ?? (dir ? yamlScalar(readIfExists(join(dir, "plugins", "FlipsMcp", "config.yml")), "token") : undefined)
    ?? "";
  return { url, token };
}

function urlFromFiles(dir: string, env: NodeJS.ProcessEnv): string {
  const http = readIfExists(join(dir, "plugins", "FlipsHttp", "config.yml"));
  const port = env.FLIPSMCP_PORT ?? yamlScalar(http, "port") ?? "8080";
  const bind = yamlScalar(http, "bind-address");
  const host = !bind || bind === "0.0.0.0" || bind === "::" ? "127.0.0.1" : bind;
  return `http://${host}:${port}/mcp`;
}

function pluginJars(dir: string): string[] {
  return existsSync(join(dir, "plugins")) ? readdirSync(join(dir, "plugins")).filter((f) => f.toLowerCase().endsWith(".jar")) : [];
}

/** The plugins the bridge needs that have no jar in the plugins folder of the server. */
export function missingPlugins(dir: string): string[] {
  const jars = pluginJars(dir).map((f) => f.toLowerCase());
  return ["FlipsMcp", "FlipsHttp"].filter((name) => !jars.some((jar) => jar.startsWith(name.toLowerCase())));
}

/** FlipsDev's launcher if it is installed, since it builds and deploys the plugins first, else the server jar. */
export function startCommand(dir: string, env: NodeJS.ProcessEnv): string {
  if (env.FLIPSMCP_START_COMMAND) return env.FLIPSMCP_START_COMMAND;
  const launcher = pluginJars(dir).find((f) => /^flipsdev.*\.jar$/i.test(f));
  if (launcher) return `java -jar plugins/${launcher}`;
  const jar = env.FLIPSMCP_SERVER_JAR ?? "server.jar";
  return `java ${env.FLIPSMCP_JVM_ARGS ?? ""} -jar ${jar} nogui`.replace(/\s+/g, " ");
}

/**
 * The built jar of a plugin: the environment variable (FLIPSMCP_PLUGIN_JAR / FLIPSMCP_HTTP_JAR) if set, else the
 * newest `<name>-*.jar` of `target/` in the given project folder, ignoring `original-` jars.
 */
export function builtJar(name: string, projectDir: string, env: NodeJS.ProcessEnv): string | undefined {
  const fromEnv = env[name === "FlipsMcp" ? "FLIPSMCP_PLUGIN_JAR" : "FLIPSMCP_HTTP_JAR"];
  if (fromEnv) return existsSync(fromEnv) ? fromEnv : undefined;
  const target = join(projectDir, "target");
  if (!existsSync(target)) return undefined;
  const prefix = `${name.toLowerCase()}-`;
  return readdirSync(target)
    .filter((f) => f.toLowerCase().startsWith(prefix) && f.toLowerCase().endsWith(".jar"))
    .map((f) => join(target, f))
    .sort((a, b) => statSync(b).mtimeMs - statSync(a).mtimeMs)[0];
}

/**
 * Copies the jars of the missing plugins into the plugins folder: the local build if there is one, else the release
 * from the cache or from GitHub. Never overwrites or deletes anything.
 */
export async function installMissing(
  dir: string,
  projects: Record<string, string>,
  env: NodeJS.ProcessEnv,
  remote: Record<string, RemoteJar | undefined>,
  cacheDir: string,
): Promise<string[]> {
  const installed: string[] = [];
  for (const name of missingPlugins(dir)) {
    const fromEnv = env[name === "FlipsMcp" ? "FLIPSMCP_PLUGIN_JAR" : "FLIPSMCP_HTTP_JAR"];
    if (fromEnv && !existsSync(fromEnv)) throw new Error(`The jar from the environment does not exist: ${fromEnv}`);
    let jar = builtJar(name, projects[name], env);
    if (!jar) {
      const source = remote[name];
      if (!source) throw new Error(`No built ${name} jar found in ${join(projects[name], "target")}. Build it or set the path in the environment.`);
      jar = await cachedDownload(source, cacheDir);
    }
    mkdirSync(join(dir, "plugins"), { recursive: true });
    copyFileSync(jar, join(dir, "plugins", basename(jar)));
    installed.push(basename(jar));
  }
  return installed;
}
