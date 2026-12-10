# AlphaWipe

AlphaGrief wipe manager for Paper 1.21.11 / Java 21.

## Build
```bash
mvn clean package
```
Output: `target/alphawipe-1.0.0.jar`.

GitHub Actions builds the JAR on every push. Download the `AlphaWipe` artifact from the Actions run.

## Commands
- `/wipe status` — show countdown
- `/wipe start <minutes>` — start wipe countdown
- `/wipe cancel` — cancel countdown before wipe begins
- `/wipe detect` — show detected Vault and WorldGuard integrations
- `/wipe reload` — reload config
- `/cleareco` — reset all known player coin accounts using Vault API, or configured console commands
- `/clearrubles` — run configured ruble reset commands for all known online/offline player accounts

## Included
- Persistent countdown saved across server restarts.
- Whitelist turns on when the countdown reaches configured `wipe.whitelist-before-minutes`.
- Custom login denial text with live remaining time.
- Offline and online account iteration for configured economy commands.
- Vault economy API reset for all known offline accounts when Vault + an economy provider are installed.
- WorldGuard region removal for each world listed under `wipe.worlds`.
- ZIP backup of configured world folders before destructive operations.
- Configured world unload, folder removal and fresh world generation with a random seed.
- Optional console command lists for clan plugin cleanup and extra maintenance actions.
- Whitelist is only turned off after successful completion if it was originally off.

## Important configuration
Edit `plugins/AlphaWipe/config.yml` after the first start.

- Coins: Vault is preferred. If Vault is unavailable, the default fallback is `eco set %player% 0` (EssentialsX-style command).
- Rubles: default is `rubles set %player% 0`. Change it to the actual reset syntax supported by your ruble plugin.
- Clans: put the clan plugin's documented global reset/delete command(s) in `clans.commands`. There is no universal Bukkit API for unrelated clan plugins.
- Worlds: list only the world folders that should be wiped in `wipe.worlds`.
- Backups are stored in `plugins/AlphaWipe/backups`.

Do not configure a command that has not been tested on your server. Make an external server backup before the first production wipe. The wipe keeps whitelist enabled if backup or world reset fails.

## Dependencies
- Paper 1.21.11
- Java 21
- Optional: Vault + an economy provider
- Optional: WorldGuard 7.x (region reset)
