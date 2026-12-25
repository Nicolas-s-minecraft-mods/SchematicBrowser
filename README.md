# Schematic Browser

NeoForge client mod: an in-game browser of building schematics. Search, filter and download a schematic, then use it with Litematica (Forgematica).

[![Build](https://img.shields.io/github/actions/workflow/status/Nicolas-s-minecraft-mods/SchematicBrowser/build.yml?branch=develop&label=build)](https://github.com/Nicolas-s-minecraft-mods/SchematicBrowser/actions/workflows/build.yml)
![Minecraft 26.1.2](https://img.shields.io/badge/Minecraft-26.1.2-62B47A)
![NeoForge](https://img.shields.io/badge/NeoForge-26.1.2-E68C37)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

## Installation

1. Install Minecraft 26.1.2 with NeoForge 26.1.2.130 or later.
2. Put the jar of the [latest release](https://github.com/Nicolas-s-minecraft-mods/SchematicBrowser/releases/latest) in the `mods` folder of the client.
3. To see the schematics in the world, also install [Forgematica](https://modrinth.com/mod/forgematica) 0.5.1 and [MaFgLib](https://modrinth.com/mod/mafglib) 0.5.7. Forgematica is optional.

## Sources

The mod has two sources. The player needs no account.

- The public API of [MineMev](https://www.minemev.com), with the schematics of RedenMC, Choculaterie and MCodex.
- The buildings in the mods and in the data packs of [Modrinth](https://modrinth.com) that have an open license. The mod gives the pack, the author and the license of each building.

The planned features are in the issues of the epic [#1](https://github.com/Nicolas-s-minecraft-mods/SchematicBrowser/issues/1).

## Features

- A screen to search the schematics of public sources, with the details of a schematic. The key B opens it.
- A filter by site, and by the tags of the site.
- A button that opens the page of the schematic on the web.
- The pictures of the schematics, in the list and in the details. The mod draws the pictures of the buildings of Modrinth.
- A download button that puts the file in the schematics folder of Forgematica.
- A button that loads the downloaded schematic in Forgematica as a placement.

The mod is client only. A dedicated server can have the mod file: the mod does nothing on the server. The game is in English and in French.

The rules are in [docs/design.md](docs/design.md).

## Contribute

Read [CONTRIBUTING.md](CONTRIBUTING.md) for the workflow, the build, the tests and the versions.

## License

[MIT](LICENSE)
