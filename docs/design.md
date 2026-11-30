# Schematic Browser design

Schematic Browser is a client mod for Minecraft 1.21.1 (NeoForge). It is an in-game browser of building schematics. The player searches and filters the schematics of public sources, downloads a schematic, and uses it with Litematica (Forgematica on NeoForge).

## State

The project has the build, the CI and the conventions. The mod has no feature yet. Each rule that is not in the code yet has the mark **planned** and the number of its issue.

## Side

- The mod is client only. On a dedicated server, the game loads the mod file but runs no code of the mod.
- A server with or without the mod accepts a client with or without the mod (`displayTest = "IGNORE_ALL_VERSION"`).
- A GameTest starts a dedicated server with the mod file. This test shows that the mod does not stop a dedicated server.

## Languages

The game texts are in English (`en_us`) and in French (`fr_fr`). The build fails when a key is missing in one file.

## Features

- **Planned (#4)**: a client for a source of schematics. It searches, filters and gives the details of a schematic.
- **Planned (#5)**: the browser screen.
- **Planned (#6)**: the download to the schematics folder of Forgematica.
- **Planned (#7)**: a placement in Forgematica from a downloaded schematic.
- **Planned (#8)**: more sources and a view of the local files.
