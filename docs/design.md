# Schematic Browser design

Schematic Browser is a client mod for Minecraft 1.21.1 (NeoForge). It is an in-game browser of building schematics. The player searches and filters the schematics of public sources, downloads a schematic, and uses it with Litematica (Forgematica on NeoForge).

## State

The project has the build, the CI and the conventions. The mod has the download logic, with no screen yet. Each rule that is not in the code yet has the mark **planned** and the number of its issue.

## Side

- The mod is client only. On a dedicated server, the game loads the mod file but runs no code of the mod.
- A server with or without the mod accepts a client with or without the mod (`displayTest = "IGNORE_ALL_VERSION"`).
- A GameTest starts a dedicated server with the mod file. This test shows that the mod does not stop a dedicated server.

## Languages

The game texts are in English (`en_us`) and in French (`fr_fr`). The build fails when a key is missing in one file.

## Download

The download logic is in the package `download`. The screen uses it (**planned**, #5).

- The file goes to `schematics/<source id>/<name>.<extension>` in the game folder. Litematica (Forgematica) reads its schematics in the folder `schematics`.
- The source id has 1 to 32 characters: lowercase letters, digits, `-` and `_`.
- The file name comes from the name of the schematic, never from a path of the server. It keeps only ASCII letters, digits, `-` and `_`, with 64 characters at most. The other characters become `_`. A name with no safe character becomes `schematic`.
- The formats are `.litematic`, `.schem` and `.nbt`. The file must be a GZIP stream that starts with an NBT compound tag.
- The URI must use HTTPS. Its host must be in the list of allowed hosts of the source, or a subdomain of it. The same check applies to each redirect. The limit is 3 redirects.
- The size limit is 16 MiB. The check uses the length that the server gives, and also counts the bytes.
- The time limits are 10 seconds to connect, 30 seconds to the headers of each answer, and 2 minutes for the full download.
- When the file exists, the download stops and the screen asks the player. The player can keep both files (suffix `_2`, `_3` and more) or replace the file.
- The download writes a temporary file, then moves it to its name. A failed download leaves no file.
- The download runs on a worker thread, never on the render thread.
- Each cause of a failure has a text for the player in English and in French.

## Features

- **Planned (#4)**: a client for a source of schematics. It searches, filters and gives the details of a schematic.
- **Planned (#5)**: the browser screen.
- **Planned (#7)**: a placement in Forgematica from a downloaded schematic.
- **Planned (#8)**: more sources and a view of the local files.
