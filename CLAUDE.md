# FlipsMcp

A Java plugin that runs an MCP server (tools only) so an AI client can edit the world. It registers `POST /mcp` on the shared server of FlipsHttp (`depend: [FlipsHttp]`) and speaks plain JSON-RPC over request/response. FlipsHttp cannot stream, so there is no SSE, no batching and no sessions: `McpProtocol` rejects batches and `GET /mcp` answers `405`.

## Structure

- Everything is in `internal`. `McpProtocol`, `Authenticator`, `Args`, `Box`, `UndoHistory` and `McpConfig` are free of the world, so they are tested without a server.
- `BlockTools` holds the world tools. They validate on the HTTP thread, then do all Bukkit access in one `MainThread.call`. A tool signals a bad call with `IllegalArgumentException`, which reaches the client as a tool error. Any other exception is logged and hidden.
- To add a tool, add an `McpTool` (name, description, JSON schema, handler) to a tools class and pass it to `McpProtocol` in `McpService`.

- `FaweTools`, `TerrainTools` and `ClipboardTools` hold the tools backed by FastAsyncWorldEdit (`FAWE` is `softdepend`ed and `provided`). `FaweEdits` is their shared helper (edit sessions, world lookup, limits). `McpService` reaches them only through `FaweBundle`, and only if the plugin is enabled, so no other class may reference `com.sk89q` types. All tool classes implement `ToolProvider` and share one `UndoHistory`, whose entries revert themselves.
- Blocks set from code keep exactly the state they are given: the game works out the connections of panes, bars, fences and walls and the shape of stairs only when a player places them, and `setBlockData` does not update the block itself, only its neighbours. So `Connections` computes them (walls only get low connections), `StairShapes` follows the game's rule for stair shapes (the roof generator uses it), and `connect: true` on `set_blocks` and `fill` runs `Connections` on the placed blocks. `update_neighbors` is only physics (sand falls, water flows), it does not connect anything.
- Every tool that records an edit gives `UndoHistory` a label. `HistoryTools` has `undo` (with a count), `list_history` and the checkpoints (`checkpoint`, `undo_to`). The history size is the `undo-history` setting.
- `InspectTools` also has `lint_region` (uses Paper's `BlockData#isSupported` for anything the game would break, plus `FloatingBlocks`), `find_dark_spots` and `get_surface_map`.
- Geometry is Paper-free and tested: `Shapes` (ellipsoid, dome, frustum, torus, line, curve) behind `build_shape` in `ShapeTools`, `Roofs` behind `make_roof` in `BlockTools` (stairs at 45 degrees only), `RoofBlocks` finds the full block that matches a stair block.
- FAWE edits take `where` (a mask for the blocks that may change, through `EditSession#setMask`) and, where the edited area is known, `connect` (runs `Connections` on the area after the edit and records it in the history, see `FaweEdits.options`). There is no `update_neighbors` for FAWE: FAWE's `NEIGHBORS` and `UPDATE` side effects, even with `forceWNA`, did not make gravel fall, so only the plain tools have physics.
- Clipboards (`copy_region` and friends) live in memory only. `feather_terrain` is our own tool, FAWE has none: `FeatherBlend` computes the blended heights and FAWE's `HeightMap` applies them.

- `WorldTools` creates, loads, unloads and deletes worlds and teleports players. Bukkit does not load worlds with a plugin generator by itself, so every world made through `create_world` is stored in `worlds.json` (`WorldRegistry`) and created again in `McpService.startup`. Only registered worlds can be unloaded or deleted.
- `InspectTools` holds the read-only tools (`get_heights`, `get_region`, `validate_blocks`). Their formatting and the typo suggestions are in `HeightGrid`, `RegionDump` and `Suggestions`, which are free of Paper. Every tool bounds its output (columns, blocks), because the responses go to an AI client and large scans stress the server.
- A `parametric` world is described by a `TerrainSpec` (JSON from the client, stored as is). `ParametricGenerator`, `ParametricBiomes` and `FeaturePopulator` share one `Terrain` (the noise, cached per world seed). Chunks are generated on several threads, so nothing in them may be mutable.

## Gotchas

- Authentication is ours, FlipsHttp has none. `McpService.startup` generates a token into `config.yml` when it is blank, and requests need `Authorization: Bearer <token>`. A request with a foreign `Origin` header is refused.
- Edits are limited by `max-blocks-per-call` and run in a single tick. `undo` keeps the last `undo-history` edits in memory only.
- Handlers run on virtual threads, never call Bukkit directly from them.
