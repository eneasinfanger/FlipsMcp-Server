import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { existsSync, mkdtempSync, readFileSync, readdirSync } from "node:fs";
import { createServer } from "node:http";
import type { AddressInfo } from "node:net";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";
import { cachedDownload } from "./download.js";
import { installMissing } from "./config.js";

const BODY = Buffer.from("jar bytes");
const HASH = createHash("sha256").update(BODY).digest("hex");

async function withServer<T>(run: (base: string, hits: () => number) => Promise<T>): Promise<T> {
  let hits = 0;
  const server = createServer((req, res) => {
    hits++;
    if (req.url === "/missing.jar") {
      res.statusCode = 404;
      res.end();
    } else {
      res.end(BODY);
    }
  });
  await new Promise<void>((r) => server.listen(0, "127.0.0.1", r));
  try {
    return await run(`http://127.0.0.1:${(server.address() as AddressInfo).port}`, () => hits);
  } finally {
    server.close();
  }
}

const tempDir = () => mkdtempSync(join(tmpdir(), "flipsmcp-download-test-"));

test("cachedDownload downloads once and then uses the cache", async () => {
  await withServer(async (base, hits) => {
    const cache = tempDir();
    const jar = { url: `${base}/a.jar`, fileName: "a.jar", sha256: HASH };
    const first = await cachedDownload(jar, cache);
    const second = await cachedDownload(jar, cache);
    assert.equal(first, second);
    assert.equal(readFileSync(first).toString(), "jar bytes");
    assert.equal(hits(), 1);
  });
});

test("cachedDownload refuses a wrong hash and leaves no file", async () => {
  await withServer(async (base) => {
    const cache = tempDir();
    await assert.rejects(cachedDownload({ url: `${base}/a.jar`, fileName: "a.jar", sha256: "0".repeat(64) }, cache), /expected 000/);
    assert.deepEqual(readdirSync(cache), []);
  });
});

test("cachedDownload names the url and the way out if the download fails", async () => {
  await withServer(async (base) => {
    await assert.rejects(cachedDownload({ url: `${base}/missing.jar`, fileName: "m.jar" }, tempDir()), /HTTP 404.*FLIPSMCP_PLUGIN_JAR/);
  });
});

test("installMissing downloads a jar that has no local build", async () => {
  await withServer(async (base) => {
    const dir = tempDir();
    const empty = tempDir();
    const remote = { FlipsMcp: { url: `${base}/m.jar`, fileName: "FlipsMcp-1.0.0.jar", sha256: HASH }, FlipsHttp: { url: `${base}/h.jar`, fileName: "FlipsHttp-1.0.2.jar", sha256: HASH } };
    const installed = await installMissing(dir, { FlipsMcp: empty, FlipsHttp: empty }, {}, remote, tempDir());
    assert.deepEqual(installed.sort(), ["FlipsHttp-1.0.2.jar", "FlipsMcp-1.0.0.jar"]);
    assert.ok(existsSync(join(dir, "plugins", "FlipsMcp-1.0.0.jar")));
  });
});
