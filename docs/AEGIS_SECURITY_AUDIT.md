# AEGIS security audit — initial checkpoint

Baseline: `4048d337484010bfc19787d9d3f7071b09613006`. Scope: targeted static source inspection, not a complete malware analysis or independent supply-chain attestation.

## Confirmed findings and changes

| ID | Severity | Evidence | Disposition |
| --- | --- | --- | --- |
| AEGIS-01 | Medium | Webhook destination and Telegram token are passed via chat commands. ChatComponentMixin recognizes client commands in addRecentChat but does not exclude credential-bearing input. CommandRegistry displays Brigadier syntax diagnostics, which can include user input context. | Exclude webhook set/telegram from recent chat; use a fixed diagnostic for their syntax errors. Other commands unaffected. Existing history is not cleaned. |
| AEGIS-02 | Medium | WebhookManager defaults to HttpRequests.sendAsync using an unbounded string body handler. An opted-in destination can return arbitrarily large responses. | Bound actual received bytes to 64 KiB, cancel on overflow before buffering the offending batch. Ordinary UTF-8 responses and empty bodies preserved. Existing retry behavior unchanged. |
| AEGIS-03 | Medium | Generic webhook URLs are persisted verbatim in webhook.json; path/query can contain bearer secrets. Telegram token is runtime-only. Generic HTTP URLs are accepted, allowing plaintext transit if explicitly configured. | VAULT coordination required for persistence and migration; consider explicit warning or HTTPS-only policy with documented compatibility exceptions. No storage format change in this PR. |
| AEGIS-04 | Medium (supply-chain hardening gap) | Gradle wrapper ZIP and Baritone JAR have SHA-256 pins, but no Gradle verification-metadata/lockfiles in baseline tree; GitHub Actions use moving major-version tags. Baritone download uses a third-party raw GitHub branch. | FORGE coordination requested: verify upstream provenance, pin trusted action revisions, generate and independently review dependency verification and resolved graph. No dependency or workflow changes in this PR. |
| AEGIS-05 | Low / further review | HttpRequests async timeout completes its future but does not explicitly cancel underlying exchange; other string response consumers remain unbounded. | Follow-up with network owners; not fixed by this targeted patch. |

## Other inspected controls

- ConfigFileReader bounds reads and rejects final-component symlinks; ConfigPathGuard checks normalized containment and directory components. These are positive controls, not proof against concurrent path swaps or Windows junctions. VAULT owns filesystem implementation.
- ModulePresetCodec bounds decoded bytes and validates UTF-8 and JSON object shape; whitespace normalization occurs before length check. Further review of import depth, raw input limits and semantic validation needed.
- Discord IPC frame codec validates payload length (16 MiB ceiling); Discord presence server disclosure is an optional setting defaulting off.
- NamehistoryCommand explicitly calls Minecraft services and Laby.net on user request. Webhook delivery is configurable and existing privacy/destination checks guard subsequent sends. No conclusion about all other network paths.
- Fabric metadata is client-only; mod execution is not OS-sandboxed. Build workflow declares contents: read. DevAuth is local development runtime according to build configuration; final artifact verification is still required.

## Verification and release

New unit tests cover sensitive command recognition (custom prefix, malformed input, ordinary commands), bounded byte accumulation, split UTF-8, cancellation and empty response. CI and real client mixin activation must be verified on the exact new revision. Baseline push build failed on Maven Central HTTP 429; baseline PR build and runtime gates passed. No claim of a clean full-repository security scan, no dependencies changed, no GUI style changes, no storage writes changed.

FORGE and VAULT: review the items explicitly assigned above before integrating any follow-up changes. Coordination is recorded here; no acknowledgement is assumed.
