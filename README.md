# FlipsMcp

A Paper plugin that lets an AI client such as Claude build in your Minecraft world. It runs an MCP server on the HTTP
server of FlipsHttp and offers tools to place and read blocks, shape terrain, build roofs and domes, work with
datapacks, create worlds and more.

## Setup

You need a Paper server with Java 25.

1. Download `FlipsMcp-<version>.jar` and `FlipsHttp-<version>.jar` from the releases pages
   ([FlipsMcp](https://github.com/eneasinfanger/FlipsMcp/releases),
   [FlipsHttp](https://github.com/eneasinfanger/FlipsHttp/releases)) and put both into the `plugins` folder.
2. Optional: install [FastAsyncWorldEdit](https://intellectualsites.gitbook.io/fastasyncworldedit). With it you get
   large edits, clipboards, terrain smoothing and similar tools.
3. Start the server. FlipsMcp writes a token into `plugins/FlipsMcp/config.yml` on the first start.
4. Connect your client. The endpoint is `http://127.0.0.1:8080/mcp` and every request needs the header
   `Authorization: Bearer <token>`. With Claude Code:

   ```sh
   claude mcp add --transport http flipsmcp http://127.0.0.1:8080/mcp --header "Authorization: Bearer <token>"
   ```

Then ask the client to build something, for example "build a small medieval tower at 100 64 100". Many tools take
coordinates, so it helps to stand on the spot and tell it where you are or let it call `list_players`.

If the client runs on another machine, do not open port 8080 to the internet. Put a reverse proxy with HTTPS in front,
see the README of FlipsHttp.

## Starting the server from the client

The [bridge](bridge/README.md) is a small program for Claude Code. It starts and stops the Minecraft server for you and
keeps the tool list available while the server is down. Use it if you want to say "start the server" instead of
starting it by hand. You need Node.js. Download `FlipsMcp-bridge-<version>.zip` from the releases page, unpack it and
run `node dist/bridge.js`, see the [bridge README](bridge/README.md) for adding it to Claude Code.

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
