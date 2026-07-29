# mrnhu-tpa

[![License: MIT](https://img.shields.io/badge/license-MIT-green.svg)](LICENSE)
[![Minecraft](https://img.shields.io/badge/minecraft-1.21.1-brightgreen.svg)](https://www.minecraft.net/)
[![Fabric](https://img.shields.io/badge/loader-Fabric-dbb0f7.svg)](https://fabricmc.net/)
[![Requires Fabric API](https://img.shields.io/badge/requires-Fabric%20API-blue.svg)](https://modrinth.com/mod/fabric-api)

A tiny Fabric mod that adds the classic `/tpa`, `/tpaccept`, and `/tpdeny` teleport-request commands to your Minecraft server — nothing else.

No config files, no required permission setup, no client mod required, no bloat. Install it, restart, done.

## Why

Most "tpa" plugins/mods come bundled into a huge permissions/economy/homes suite, or require a plugin loader (Bukkit/Spigot/Paper) instead of Fabric. **mrnhu-tpa** is the opposite: a single-purpose Fabric mod for vanilla-style servers that just want players to be able to ask to teleport to each other, safely and without a warmup timer breaking the flow.

- **Server-side only.** Players on unmodified vanilla clients can join and play normally — nothing to install client-side.
- **Zero configuration.** No YAML, no database, no setup step. Drop the jar in and it works.
- **Zero extra dependencies** beyond [Fabric API](https://modrinth.com/mod/fabric-api), which most servers already run.
- **Small and auditable.** Three files, no telemetry, no external network calls — read the whole thing in a few minutes if you want to.

## Commands

| Command | Description |
|---|---|
| `/tpa <player>` | Request permission to teleport to `<player>`. |
| `/tpaccept` | Accept your most recent pending request and teleport its sender to you. |
| `/tpdeny` | Reject your most recent pending request. |

When a request arrives, the target receives a chat message with clickable **[Accept]** / **[Deny]** buttons — typing the command works too.

## Permissions

mrnhu-tpa works out of the box, but also exposes permission nodes for Fabric-compatible permission managers such as LuckPerms.

| Permission node | Default | Description |
|---|---|---|
| `mrnhu_tpa.command.tpa` | Allowed | Allows `/tpa <player>`. |
| `mrnhu_tpa.command.tpaccept` | Allowed | Allows `/tpaccept`. |
| `mrnhu_tpa.command.tpdeny` | Allowed | Allows `/tpdeny`. |

The default is allowed so existing servers keep the same behavior until you explicitly deny or override these nodes in your permission manager.

## Behavior

- **Only the newest request counts.** If two players `/tpa` you before you respond, accepting or denying always resolves the most recent one; the earlier sender is notified that their request was replaced.
- **Requests expire after 60 seconds**, so a stale request can't suddenly resolve minutes or days later.
- **Disconnects clean up automatically.** If either player logs off before the request is answered, it's dropped — no orphaned state.
- **Teleportation is instant** — same-dimension or cross-dimension, no cooldown or warmup. This mod intentionally does nothing fancier than the three commands above.
- **Permission manager friendly.** `/tpa`, `/tpaccept`, and `/tpdeny` each have a permission node while remaining allowed by default.

## Installing

1. Grab the jar from [Releases](../../releases) (or [build it yourself](#building-from-source)).
2. Drop it in your server's `mods/` folder.
3. Make sure [Fabric API](https://modrinth.com/mod/fabric-api) is installed on the server too.
4. Restart the server. Nothing to install on the client — players can join with a vanilla launcher.

**Compatibility**

| | |
|---|---|
| Minecraft | 1.21.1 |
| Mod loader | Fabric Loader 0.16.0+ |
| Dependencies | Fabric API |
| Side | Server only |

## FAQ

**Do players need to install anything?**
No. This is a server-side mod — vanilla clients connect and play normally.

**Does it need a permissions plugin?**
No, it works out of the box. If you want to restrict who can use the commands, deny or override the command permission nodes in your permission manager.

**Does it conflict with other tpa plugins/mods?**
It shouldn't, but running two teleport-request systems side by side is redundant — pick one.

**Can I change the 60-second timeout or add a warmup/cooldown?**
Not via config today; it's intentionally fixed to keep the mod dependency-free and simple. Feel free to fork it, or open an issue if there's real demand for options.

## Building from source

Requires JDK 21.

```sh
git clone https://github.com/chulnwza/mrnhu-tpa.git
cd mrnhu-tpa
./gradlew build
```

The built jar lands in `build/libs/`.

## Contributing

Bug reports and small, focused pull requests are welcome — open an issue at [GitHub Issues](https://github.com/chulnwza/mrnhu-tpa/issues). This mod deliberately stays minimal, so feature requests that add scope (configs, cooldowns, homes, warps, etc.) may be declined in favor of keeping it a single-purpose tool.

## License

MIT — see [LICENSE](LICENSE). Do whatever you want with it.
