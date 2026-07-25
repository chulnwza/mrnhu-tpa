# mrnhu-tpa

A tiny Fabric mod that adds `/tpa`, `/tpaccept`, and `/tpdeny` — nothing else.

No items, no blocks, no client-side assets. Drop the jar on the server only and
players who haven't installed it can still join and play normally.

## Commands

| Command | What it does |
|---|---|
| `/tpa <player>` | Ask `<player>` for permission to teleport to them. |
| `/tpaccept` | Accept your most recent pending request and teleport its sender to you. |
| `/tpdeny` | Reject your most recent pending request. |

When a request arrives, the target gets a chat message with clickable
`[Accept]` / `[Deny]` buttons — typing the command works too.

## Behavior

- **Only the newest request counts.** If two players `/tpa` you before you
  answer, accepting or denying always resolves the most recent one; the
  older sender is notified that their request got replaced.
- **Requests expire after 60 seconds** so a stale request can't suddenly
  fire days later.
- **Disconnects clean up automatically.** If either player logs off before
  the request is answered, it's dropped.
- Teleportation is instant, same-dimension or cross-dimension, no cooldown
  or warmup — this mod intentionally does nothing fancier than the three
  commands above.

## Installing

1. Grab the jar from [Releases](../../releases) (or build it yourself, see below).
2. Drop it in your server's `mods/` folder.
3. Requires [Fabric API](https://modrinth.com/mod/fabric-api) on the server.
4. Restart the server. Nothing to install on the client.

**Compatibility:** Minecraft 1.21.1, Fabric Loader 0.16.0+, Fabric API.

## Building from source

Requires JDK 21.

```sh
git clone https://github.com/chulnwza/mrnhu-tpa.git
cd mrnhu-tpa
./gradlew build
```

The built jar lands in `build/libs/`.

## License

MIT — see [LICENSE](LICENSE). Do whatever you want with it.
