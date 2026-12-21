/** Set by the release build (esbuild --define), undefined when run from tsc output. */
declare const BRIDGE_VERSION: string | undefined;
declare const PLUGIN_SHA256: string | undefined;

/** The release tag, which is also the version of the plugin jar that belongs to this bridge. `dev` when not bundled. */
export const bridgeVersion: string = typeof BRIDGE_VERSION === "undefined" ? "dev" : BRIDGE_VERSION;
/** SHA-256 of the plugin jar of the release, written by the release workflow. */
export const pluginSha256: string | undefined = typeof PLUGIN_SHA256 === "undefined" ? undefined : PLUGIN_SHA256;
