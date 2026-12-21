import { homedir } from "node:os";
import { join } from "node:path";
import type { RemoteJar } from "./download.js";
import { bridgeVersion, pluginSha256 } from "./version.js";

/** The FlipsHttp release the plugin is built against. A test compares the version with pom.xml. */
export const FLIPSHTTP_VERSION = "1.0.2";
export const FLIPSHTTP_SHA256 = "82543d4e7545acd355abfd87ef986c5cf328c5a76445b2eded7d0e220695b482";

export const CACHE_DIR = join(homedir(), ".flipsmcp", "cache");

/** Where the jars of the plugins come from if no local build exists. FlipsMcp has none for a development bridge. */
export function remoteJars(version: string = bridgeVersion, sha256: string | undefined = pluginSha256): Record<string, RemoteJar | undefined> {
  return {
    FlipsMcp: version === "dev" ? undefined : {
      url: `https://github.com/eneasinfanger/FlipsMcp-Server/releases/download/${version}/FlipsMcp-${version}.jar`,
      fileName: `FlipsMcp-${version}.jar`,
      sha256,
    },
    FlipsHttp: {
      url: `https://github.com/eneasinfanger/FlipsHttp/releases/download/${FLIPSHTTP_VERSION}/FlipsHttp-${FLIPSHTTP_VERSION}.jar`,
      fileName: `FlipsHttp-${FLIPSHTTP_VERSION}.jar`,
      sha256: FLIPSHTTP_SHA256,
    },
  };
}
