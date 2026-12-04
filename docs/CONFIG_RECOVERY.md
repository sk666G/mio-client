# Configuration Backups and Recovery

Schizo automatically keeps a small rolling backup history for each top-level JSON configuration file.

Before an existing config is overwritten during a normal configuration save, the client stages and forces the replacement file, then compares the existing file with the newest backup. If the existing file changed, it creates a backup. Identical files do not create duplicate automatic backups. A failed stage or backup leaves the live configuration unchanged. Publication requires an atomic same-directory replacement; a filesystem that cannot provide it reports a save error rather than falling back to a potentially destructive replacement.

## Commands

| Command | Action |
| --- | --- |
| `;configbackup configs` | List valid configuration file names |
| `;configbackup health` | Check every registered config file and show its backup count |
| `;configbackup list` | List recent backups across all configuration files |
| `;configbackup list modules.json` | List backups for one config |
| `;configbackup create modules.json` | Manually create a backup of the current file |
| `;configbackup restore modules.json <backup-file>` | Restore a selected backup |
| `;configbackup clear modules.json` | Delete backups for one config |

Aliases are `;configbackups` and `;cfgbackup`.

After a restore, restart Minecraft to load the restored configuration. The current file is automatically backed up before it is replaced, so the restore can itself be undone by restoring that newer backup.

## Configuration health states

The `;configbackup health` report only prints filenames, status labels and backup counts:

- **VALID** — a regular file containing a JSON object
- **MISSING** — no current config file exists yet
- **CORRUPT** — the file is not a valid JSON object
- **TOO_LARGE** — the file exceeds the supported 8 MiB limit
- **UNSAFE** — invalid config name, symbolic link or non-regular file
- **UNREADABLE** — filesystem access failed while inspecting the file

For `modules.json`, the report also checks values rejected while modules loaded. A syntactically valid file may therefore show **PARTIAL_LOAD** with the affected module and setting names when one or more values failed to apply. Only the exception type is shown; configuration values, exception messages and secrets are never printed. At most 128 issue details are retained, with the total number reported.

## Safety and limits

- Backups are stored in `schizo/backups`.
- Normal successful retention keeps at most five backups, prioritizing the newest syntactically restorable JSON object if repeated corrupt snapshots would otherwise evict it. Corrupt raw bytes are also retained as recovery evidence. This is a syntax guarantee, not a guarantee that every setting is compatible with the current client. An I/O failure during retention leaves backups in place rather than guessing which are safe to remove.
- Config and backup files are limited to 8 MiB.
- Backup writes stage and force complete bytes before create-only publication. On filesystems without hard-link support, backup publication can use a create-only copy; the original live file is not replaced unless the backup completes. Normal configuration saves and restores require atomic replacement. Parent-directory fsync and multi-process file locking are not guaranteed.
- Restore and general configuration/preset loading reject non-object documents, duplicate JSON members, lenient malformed syntax, malformed Unicode and excessive nesting. Unsafe names and symbolic links are rejected by the storage path checks. Previously accepted nonstandard JSON may need manual repair; the client does not rewrite it with defaults.
- Only config files registered by Schizo can be listed, backed up, restored or cleared through the command.
- Backups may contain the same private settings as the source config. They remain local files and should not be shared publicly. In particular, protect your Schizo data directory as you would your original configuration files.

## Failed imports and migrations

Explicit module and category imports use detached snapshots and treat rejected values as failures, rather than reporting partial success. If an application fails, the client attempts rollback; if rollback itself fails, affected configuration files are protected from saves until restart. This cannot guarantee reversal of every external side effect of a module callback. The normal startup loader retains its existing tolerant per-module behavior and protects partial/rejected source files. A failed legacy friends migration preserves the original file and suspends socials saves for the session instead of silently publishing defaults. Migration validates the generated UTF-8 output against the 8 MiB read limit before staging, so an oversized result cannot replace the legacy input. Migration uses create-only staged publication; a filesystem without hard links may require manual migration. No palette migration rules are changed.
