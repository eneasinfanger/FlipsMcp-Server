import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";
import { existsSync } from "node:fs";
import { connection, installMissing, missingPlugins, startCommand, yamlScalar } from "./config.js";

function serverDir(files: Record<string, string>): string {
  const dir = mkdtempSync(join(tmpdir(), "flipsmcp-bridge-test-"));
  for (const [name, content] of Object.entries(files)) {
    mkdirSync(join(dir, name, ".."), { recursive: true });
    writeFileSync(join(dir, name), content);
  }
  return dir;
}

test("yamlScalar reads quoted, plain and commented values", () => {
  const text = "token: 'abc'\nport: 8080 # comment\n  nested: 1\nname: \"x y\"\n";
  assert.equal(yamlScalar(text, "token"), "abc");
  assert.equal(yamlScalar(text, "port"), "8080");
  assert.equal(yamlScalar(text, "name"), "x y");
  assert.equal(yamlScalar(text, "nested"), undefined);
});

test("connection takes port and token from the server folder", () => {
  const dir = serverDir({
    "plugins/FlipsHttp/config.yml": "bind-address: 127.0.0.1\nport: 9090\n",
    "plugins/FlipsMcp/config.yml": "token: 'secret'\n",
  });
  assert.deepEqual(connection(dir, {}), { url: "http://127.0.0.1:9090/mcp", token: "secret" });
});

test("connection lets the environment win and needs a folder or a URL", () => {
  const dir = serverDir({ "plugins/FlipsHttp/config.yml": "port: 9090\n" });
  assert.deepEqual(connection(dir, { FLIPSMCP_PORT: "1234" }), { url: "http://127.0.0.1:1234/mcp", token: "" });
  assert.deepEqual(connection(undefined, { FLIPSMCP_URL: "http://h/mcp", FLIPSMCP_TOKEN: "t" }), { url: "http://h/mcp", token: "t" });
  assert.equal(connection(undefined, {}), undefined);
});

test("missingPlugins names the plugins without a jar", () => {
  const dir = serverDir({ "plugins/FlipsHttp-1.0-SNAPSHOT.jar": "" });
  assert.deepEqual(missingPlugins(dir), ["FlipsMcp"]);
});

test("startCommand prefers the FlipsDev launcher, then the server jar", () => {
  const withLauncher = serverDir({ "plugins/FlipsDev-v0.3.0.jar": "" });
  assert.equal(startCommand(withLauncher, {}), "java -jar plugins/FlipsDev-v0.3.0.jar");
  assert.equal(startCommand(serverDir({}), { FLIPSMCP_JVM_ARGS: "-Xmx2G" }), "java -Xmx2G -jar server.jar nogui");
  assert.equal(startCommand(serverDir({}), { FLIPSMCP_START_COMMAND: "run.bat" }), "run.bat");
});

test("installMissing copies only the jars that are missing and ignores original- jars", async () => {
  const dir = serverDir({ "plugins/FlipsHttp-1.0-SNAPSHOT.jar": "old" });
  const mcp = serverDir({ "target/FlipsMcp-1.0-SNAPSHOT.jar": "new", "target/original-FlipsMcp-1.0-SNAPSHOT.jar": "x" });
  const http = serverDir({ "target/FlipsHttp-1.0-SNAPSHOT.jar": "new" });
  const installed = await installMissing(dir, { FlipsMcp: mcp, FlipsHttp: http }, {}, {}, serverDir({}));
  assert.deepEqual(installed, ["FlipsMcp-1.0-SNAPSHOT.jar"]);
  assert.ok(existsSync(join(dir, "plugins", "FlipsMcp-1.0-SNAPSHOT.jar")));
});

test("installMissing fails with the expected folder if there is no build and no download", async () => {
  await assert.rejects(installMissing(serverDir({}), { FlipsMcp: serverDir({}), FlipsHttp: serverDir({}) }, {}, {}, serverDir({})), /No built FlipsMcp jar/);
});
