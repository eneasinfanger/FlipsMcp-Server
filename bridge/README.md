# Bridge

A stdio MCP server in front of the plugin, so Claude Code can start and stop the Minecraft server and still use the
plugin's tools. It lists all tools from `tools.json` even while the server is down; they only work once it runs.

From a release: download `FlipsMcp-bridge-<version>.zip` from the
[releases](https://github.com/eneasinfanger/FlipsMcp-Server/releases), unpack it somewhere permanent and register
`dist/bridge.js`. You need Node.js 22 or newer.

```sh
claude mcp add --scope user flipsmcp-server -- node <folder>/dist/bridge.js
```

From a checkout (development):

```sh
cd bridge && npm install && npm run build
claude mcp add --scope user flipsmcp-server -- node C:/Users/Eneas/Projects/minecraft/plugins/FlipsMcp/bridge/dist/index.js
```

There is no default server folder. Tell Claude which server to use, it passes the folder to `start_server`.

Tools of the bridge: `start_server`, `use_server`, `server_status`, `stop_server`, `get_server_log`. One bridge (one Claude connection) can run several servers at once, each with its own FlipsHttp port, and talks to one active server: `start_server` and `use_server` make a server active, `stop_server` and `get_server_log` take an optional `dir`. `start_server` checks that the
FlipsMcp and FlipsHttp jars are in `plugins/` (with `install: true` it copies the missing ones and never overwrites or deletes: a build in
`target/` of the checkout if there is one, else the release from GitHub, which is kept in `~/.flipsmcp/cache`. FlipsMcp comes in
the version of the bridge and is checked against the hash the release build wrote into the bridge, FlipsHttp is pinned in
`src/plugins.ts`; a test compares that version with `pom.xml`, so change both together), then runs the `FlipsDev*.jar` of `plugins/` if there is one, else
`java -jar server.jar nogui`. A server it started keeps running when the bridge exits, `stop_server` stops it.

Optional environment (`claude mcp add -e KEY=value`): `FLIPSMCP_PLUGIN_JAR` and `FLIPSMCP_HTTP_JAR` (jars to install instead of a build or a download), `FLIPSMCP_START_COMMAND` (replaces the start command),
`FLIPSMCP_SERVER_JAR`, `FLIPSMCP_JVM_ARGS`, and `FLIPSMCP_URL`, `FLIPSMCP_TOKEN`, `FLIPSMCP_PORT` to override what is
read from `plugins/FlipsMcp/config.yml` and `plugins/FlipsHttp/config.yml` of the server folder.

`tools.json` is written by `ToolCatalogTest`. After adding or changing a tool run
`mvn test -Dtest=ToolCatalogTest -Dflips.updateTools=true` and commit the file. `npm test` runs the bridge's own tests.
