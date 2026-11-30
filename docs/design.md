# Schematic Browser design

Schematic Browser is a client mod for Minecraft 1.21.1 (NeoForge). It is an in-game browser of building schematics. The player searches and filters the schematics of public sources, downloads a schematic, and uses it with Litematica (Forgematica on NeoForge).

## State

The project has the build, the CI and the conventions. The mod has the download logic and the source client, with no screen and no enabled source yet. Each rule that is not in the code yet has the mark **planned** and the number of its issue.

## Side

- The mod is client only. On a dedicated server, the game loads the mod file but runs no code of the mod.
- A server with or without the mod accepts a client with or without the mod (`displayTest = "IGNORE_ALL_VERSION"`).
- A GameTest starts a dedicated server with the mod file. This test shows that the mod does not stop a dedicated server.

## Languages

The game texts are in English (`en_us`) and in French (`fr_fr`). The build fails when a key is missing in one file.

## Sources

The source logic is in the package `source`.

- A source is a site with schematics. It searches, filters (text, category, game version, order) and gives pages of results. It also gives the details of one schematic: name, author, size, materials, pictures, license and the URI of the file.
- The mod enables a source only when the terms of the site allow a third-party client. The list of enabled sources is empty (**planned**, #2 and #4: the owner selects the first source).
- The requests of a source run on a worker thread, never on the render thread.
- A source has a minimum time between two requests. The client waits for this time before each request.
- The client keeps each result for 5 minutes, with 64 results at most for each type. It keeps no failure.
- A JSON request uses HTTPS and an allowed host. It has a time limit of 15 seconds to the headers and a size limit of 2 MiB. It does not follow the redirects.
- Each cause of a failure has a text for the player in English and in French.
- The tests use recorded answers in `src/test/resources/fixtures`. No test uses the network.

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

- **Planned (#5)**: the browser screen.
- **Planned (#7)**: a placement in Forgematica from a downloaded schematic.
- **Planned (#8)**: more sources and a view of the local files.
