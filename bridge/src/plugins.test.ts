import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { FLIPSHTTP_VERSION, remoteJars } from "./plugins.js";

test("FLIPSHTTP_VERSION matches the FlipsHttp dependency of pom.xml", () => {
  const pom = readFileSync(join(dirname(fileURLToPath(import.meta.url)), "..", "..", "pom.xml"), "utf8");
  const version = pom.match(/<artifactId>FlipsHttp<\/artifactId>\s*<version>([^<]+)<\/version>/)?.[1];
  assert.equal(FLIPSHTTP_VERSION, version);
});

test("remoteJars has no FlipsMcp download for a development bridge", () => {
  assert.equal(remoteJars("dev").FlipsMcp, undefined);
  assert.equal(remoteJars("1.2.3", "abc").FlipsMcp?.url, "https://github.com/eneasinfanger/FlipsMcp-Server/releases/download/1.2.3/FlipsMcp-1.2.3.jar");
});
