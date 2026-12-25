# Schematic Browser

NeoForge client mod: an in-game browser of building schematics. Search, filter and download a schematic, then use it with Litematica (Forgematica).

[![Build](https://img.shields.io/github/actions/workflow/status/Nicolas-s-minecraft-mods/SchematicBrowser/build.yml?branch=develop&label=build)](https://github.com/Nicolas-s-minecraft-mods/SchematicBrowser/actions/workflows/build.yml)
![Minecraft 26.1.2](https://img.shields.io/badge/Minecraft-26.1.2-62B47A)
![NeoForge](https://img.shields.io/badge/NeoForge-26.1.2-E68C37)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

## State

The mod is in development. It has no release. It has the browser screen, the download, the link to Forgematica and one source: the public API of [MineMev](https://www.minemev.com), with the schematics of RedenMC, Choculaterie and MCodex. The features are in the issues of the epic [#1](https://github.com/Nicolas-s-minecraft-mods/SchematicBrowser/issues/1).

## Features

- A screen to search the schematics of public sources, with filters and the details of a schematic. The key B opens it.
- A download button that puts the file in the schematics folder of Forgematica.
- A button that loads the downloaded schematic in Forgematica as a placement.

The mod is client only. A dedicated server can have the mod file: the mod does nothing on the server. The game is in English and in French.

The rules are in [docs/design.md](docs/design.md).

## Contribute

Read [CONTRIBUTING.md](CONTRIBUTING.md) for the workflow, the build, the tests and the versions.

## License

[MIT](LICENSE)
