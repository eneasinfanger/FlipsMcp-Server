import { createHash } from "node:crypto";
import { existsSync, mkdirSync, readFileSync, renameSync, rmSync, writeFileSync } from "node:fs";
import { join } from "node:path";

export interface RemoteJar {
  url: string;
  fileName: string;
  /** Expected SHA-256 in hex. Without one the file is only checked to be a download that finished. */
  sha256?: string;
}

const sha256Of = (file: string) => createHash("sha256").update(readFileSync(file)).digest("hex");

/**
 * The jar in the cache folder, downloaded first if it is not there. The file is written under a temporary name and
 * only renamed once its hash is right, so the cache never holds a half-downloaded or wrong file.
 */
export async function cachedDownload(jar: RemoteJar, cacheDir: string): Promise<string> {
  const target = join(cacheDir, jar.fileName);
  if (existsSync(target) && (!jar.sha256 || sha256Of(target) === jar.sha256)) return target;
  mkdirSync(cacheDir, { recursive: true });
  let bytes: Buffer;
  try {
    const res = await fetch(jar.url, { signal: AbortSignal.timeout(120_000) });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    bytes = Buffer.from(await res.arrayBuffer());
  } catch (e) {
    throw new Error(`Could not download ${jar.url}: ${(e as Error).message}. Put the jar into plugins/ yourself or set FLIPSMCP_PLUGIN_JAR / FLIPSMCP_HTTP_JAR.`);
  }
  const hash = createHash("sha256").update(bytes).digest("hex");
  if (jar.sha256 && hash !== jar.sha256) {
    throw new Error(`The jar from ${jar.url} has the SHA-256 ${hash}, expected ${jar.sha256}. It was not installed.`);
  }
  const part = `${target}.part`;
  writeFileSync(part, bytes);
  try {
    renameSync(part, target);
  } catch (e) {
    rmSync(part, { force: true });
    throw e;
  }
  return target;
}
