# FlipsMcp

A Paper plugin that lets an AI client such as Claude build in your Minecraft world. It runs an MCP server on the HTTP
server of FlipsHttp and offers tools to place and read blocks, shape terrain, build roofs and domes, work with
datapacks, create worlds and more.

## Setup

You need a Paper server with Java 25. Optional: [FastAsyncWorldEdit](https://intellectualsites.gitbook.io/fastasyncworldedit)
gives you large edits, clipboards, terrain smoothing and similar tools.

### With Claude Code and the bridge

The [bridge](bridge/README.md) is a small program for Claude Code. It installs FlipsMcp and FlipsHttp into a server for
you, starts and stops the server and keeps the tool list available while the server is down. You need Node.js 22 or
newer.

1. Download `FlipsMcp-bridge-<version>.zip` from the [releases](https://github.com/eneasinfanger/FlipsMcp-Server/releases),
   unpack it somewhere permanent and add it to Claude Code:

   ```sh
   claude mcp add --scope user flipsmcp-server -- node <folder>/dist/bridge.js
   ```

2. Tell Claude which server folder to use, for example "start the server in C:/servers/test and install the plugins".
   With `install: true` the bridge downloads FlipsMcp and FlipsHttp into the `plugins` folder if they are missing. It
   never overwrites or deletes a jar.

The token, the port and the connection are read from the server folder, so there is nothing to configure.

### By hand

You can also install everything yourself, for any client that speaks MCP over HTTP.

1. Download `FlipsMcp-<version>.jar` and `FlipsHttp-<version>.jar` from the releases pages
   ([FlipsMcp](https://github.com/eneasinfanger/FlipsMcp-Server/releases),
   [FlipsHttp](https://github.com/eneasinfanger/FlipsHttp/releases)) and put both into the `plugins` folder.
2. Start the server. FlipsMcp writes a token into `plugins/FlipsMcp/config.yml` on the first start.
3. Connect your client. The endpoint is `http://127.0.0.1:8080/mcp` and every request needs the header
   `Authorization: Bearer <token>`. With Claude Code:

   ```sh
   claude mcp add --transport http flipsmcp http://127.0.0.1:8080/mcp --header "Authorization: Bearer <token>"
   ```

Then ask the client to build something, for example "build a small medieval tower at 100 64 100". Many tools take
coordinates, so it helps to stand on the spot and tell it where you are or let it call `list_players`.

If the client runs on another machine, do not open port 8080 to the internet. Put a reverse proxy with HTTPS in front,
see the README of FlipsHttp.

## What it can do

- Blocks: `set_blocks`, `fill`, `replace_blocks`, `build_shape`, `make_roof`, `connect_blocks`, read tools like
  `get_region` and `find_blocks`, and `undo` with checkpoints.
- Terrain: `smooth_terrain`, `feather_terrain`, `naturalize_terrain`, `paint_path`, `clear_trees` and the clipboard
  tools (these need FastAsyncWorldEdit).
- Checking: `lint_region`, `find_dark_spots`, `validate_blocks` and renders as images (`render_top_down`,
  `render_section`, `render_biomes`).
- Worlds and structures: `create_world`, `teleport_player`, `place_structure`, `locate_structure`, `set_jigsaw`.
- Datapacks: `datapack_put` and related tools. Files are checked before they are written, because a faulty datapack can
  stop the server from starting.
- Commands: `run_command` runs a console command, limited by a whitelist and a blacklist in the config.

The full list with descriptions is in `bridge/tools.json` and is what the client sees.

## Configuration

`plugins/FlipsMcp/config.yml` has comments for every setting. The important ones:

| Key | Meaning |
|---|---|
| `token` | Bearer token. Leave it empty to generate a new one on the next start. |
| `max-blocks-per-call` | How many blocks a single call may change. |
| `undo-history` | How many edits `undo` can revert. They are kept in memory only. |
| `commands.whitelist` / `commands.blacklist` | Which commands `run_command` may run. The blacklist wins. |
| `commands.blocked-content` | Ids and NBT keys that may not appear in any command or datapack, such as command blocks. |

Edits stay in memory until the server saves, so call `save_world` before you stop the server by other means.

## Security

Anyone with the token can change the world and run every command that is whitelisted. Keep the token secret and keep
the whitelist short. FlipsHttp listens on `127.0.0.1` by default.

## Technical notes

The code is in `ch.eneas.flips.mcp.internal`. `McpProtocol` speaks plain JSON-RPC over `POST /mcp`. FlipsHttp cannot
stream, so there is no SSE, no batching and no sessions. Tools are `McpTool` objects (name, JSON schema, handler) in
classes like `BlockTools` and `FaweTools`. They validate on the HTTP thread and touch Bukkit in one main thread call.
`CLAUDE.md` describes the details and gotchas.

After a tool changes, update the bridge's tool list and commit it:

```sh
mvn test -Dtest=ToolCatalogTest -Dflips.updateTools=true
```

Releases are built by the workflow in `.github/workflows/release.yml` when a tag like `1.0.0` is pushed. Set the version
in `pom.xml` to the tag first.
