# Notes for Coding Agents

## Architecture

Before changing a subsystem, use the [project map](docs/project-overview.md#find-a-change) to locate its design notes, read the relevant source and callers, and preserve the documented invariants. For capture or rendering changes, check [snapshot and drawing invariants](docs/architecture.md#capture-and-drawing-invariants) and, when changing room visibility or wall proxies, the [rendering constraints](docs/architecture.md#room-visibility-and-wall-proxies). For an external hook, verify the target method signature and call timing against the actual game or Viewpoint dependency.

## Code Standards

Follow [code standards](docs/code-standards.md) for Java formatting, Lua localization, and ZombieBuddy advice.

## Sources of Truth

| Question | Source |
| --- | --- |
| OldPoint runtime behavior | [Java sources](java/src/oldpoint/viewpoint/) and [client Lua](42/media/lua/client/) |
| External hook contracts | The actual game, Viewpoint, and ZombieBuddy dependencies used by the build |
| Mod version and declared compatibility | [`42/mod.info`](42/mod.info) |
| Build and test behavior | [`scripts/build.ps1`](scripts/build.ps1), [`scripts/test.ps1`](scripts/test.ps1), and [test sources](java/tests/) |

## Verification

Test commands and dependency configuration are in [development commands](scripts/README.md); existing coverage and its limitations are in the [test coverage map](java/tests/README.md). The build compiles Java with `javac --release 17`; no separate lint or type-check command is configured.

## Documentation and Release

- Update the relevant design document in the same change when subsystem behavior, an interface, or an invariant changes. Update the development commands or coverage map if a test entry point changes.
- Keep local test builds local. Synchronize GitHub `master` for a release only after the owner has uploaded that release to Steam Workshop; follow [CONTRIBUTING.md](CONTRIBUTING.md) for pull requests.
