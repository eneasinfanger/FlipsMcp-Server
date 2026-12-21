# Bridge

A stdio MCP server in front of the plugin, so Claude Code can start and stop the Minecraft server and still use the
plugin's tools. It lists all tools from `tools.json` even while the server is down; they only work once it runs.

```sh
cd bridge && npm install && npm run build
claude mcp add --scope user flipsmcp-server -- node C:/Users/Eneas/Projects/minecraft/plugins/FlipsMcp/bridge/dist/index.js
```

There is no default server folder. Tell Claude which server to use, it passes the folder to `start_server`.

Tools of the bridge: `start_server`, `use_server`, `server_status`, `stop_server`, `get_server_log`. One bridge (one Claude connection) can run several servers at once, each with its own FlipsHttp port, and talks to one active server: `start_server` and `use_server` make a server active, `stop_server` and `get_server_log` take an optional `dir`. `start_server` checks that the
FlipsMcp and FlipsHttp jars are in `plugins/` (with `install: true` it copies the built jars from `target/` that are
missing, and never overwrites or deletes), then runs the `FlipsDev*.jar` of `plugins/` if there is one, else
`java -jar server.jar nogui`. A server it started keeps running when the bridge exits, `stop_server` stops it.

Optional environment (`claude mcp add -e KEY=value`): `FLIPSMCP_PLUGIN_JAR` and `FLIPSMCP_HTTP_JAR` (jars to install instead of the newest in `target/`), `FLIPSMCP_START_COMMAND` (replaces the start command),
`FLIPSMCP_SERVER_JAR`, `FLIPSMCP_JVM_ARGS`, and `FLIPSMCP_URL`, `FLIPSMCP_TOKEN`, `FLIPSMCP_PORT` to override what is
read from `plugins/FlipsMcp/config.yml` and `plugins/FlipsHttp/config.yml` of the server folder.

`tools.json` is written by `ToolCatalogTest`. After adding or changing a tool run
`mvn test -Dtest=ToolCatalogTest -Dflips.updateTools=true` and commit the file. `npm test` runs the bridge's own tests.
