import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";
import { ServerSession } from "./session.js";

function serverDir(port: number): string {
  const dir = mkdtempSync(join(tmpdir(), "flipsmcp-session-test-"));
  mkdirSync(join(dir, "plugins", "FlipsHttp"), { recursive: true });
  writeFileSync(join(dir, "plugins", "FlipsHttp", "config.yml"), `port: ${port}\n`);
  return dir;
}

test("select makes the newest server active and find reaches the others by folder", () => {
  const session = new ServerSession({});
  const a = serverDir(8081);
  const b = serverDir(8082);
  session.select(a);
  session.select(b);
  assert.equal(session.active?.dir, session.find(b).dir);
  assert.equal(session.find(a).dir, session.select(a).dir);
});

test("checkPort refuses a second server on the same address only", () => {
  const session = new ServerSession({});
  const first = session.select(serverDir(8081));
  const second = session.select(serverDir(8081));
  const third = session.select(serverDir(8083));
  assert.doesNotThrow(() => session.checkPort(third));
  assert.throws(() => session.checkPort(second), /already uses/);
  assert.throws(() => session.checkPort(first), /already uses/);
});

test("find without a server asks for a folder", () => {
  assert.throws(() => new ServerSession({}).find(), /No active server/);
});
