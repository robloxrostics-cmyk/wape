# AlphaWipe

Paper 1.21.11 / Java 21 wipe-management plugin for AlphaGrief.

## Build
Requires JDK 21 and Maven 3.9+:

```bash
mvn clean package
```

The plugin JAR is created in `target/alphawipe-1.0.0.jar`.

## Commands
- `/wipe status`
- `/wipe detect`
- `/wipe integrations`
- `/wipe start` (intentionally guarded until real integrations and backup flow are configured)
- `/wipe cancel`
- `/cleareco`
- `/clearrubles`

## Economy safety
Economy reset commands are registered but intentionally do not modify any balances until a supported provider is implemented and configured. The plugin does not guess YAML/SQLite/MySQL schemas and never edits unknown plugin files. An integration must use the economy plugin's supported API and explicitly support offline accounts.

## Important
The pre-wipe join listener shows the configured message when the server whitelist is already enabled. This initial project does not yet schedule the 60-minute countdown, toggle whitelist, delete worlds, remove WorldGuard regions, or delete clan data. Those operations require explicit integrations, backups, and a tested shutdown/restart workflow before activation.
