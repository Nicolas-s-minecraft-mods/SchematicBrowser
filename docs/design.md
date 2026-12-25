# Schematic Browser design

Schematic Browser is a client mod for Minecraft 26.1.2 (NeoForge). It is an in-game browser of building schematics. The player searches and filters the schematics of public sources, downloads a schematic, and uses it with Litematica (Forgematica on NeoForge).

## State

The mod has the browser screen, the download logic, the source client, the source MineMev and the link to Forgematica. Each rule that is not in the code yet has the mark **planned** and the number of its issue.

## Side

- The mod is client only. On a dedicated server, the game loads the mod file but runs no code of the mod.
- A server with or without the mod accepts a client with or without the mod (`displayTest = "IGNORE_ALL_VERSION"`).
- A GameTest starts a dedicated server with the mod file. This test shows that the mod does not stop a dedicated server.

## Languages

The game texts are in English (`en_us`) and in French (`fr_fr`). The build fails when a key is missing in one file.

## Screen

The browser screen is in the package `client`.

- The key B opens the screen. The player can change the key in the controls (category "Schematic Browser"). The button "Config" of the mod in the mod list also opens the screen.
- The top row has the search field, the button "Search", the order and the filter. The key Enter in the search field starts the search.
- The list at the left shows the results of one page: the picture, the name, the author and the site. The buttons "< Page" and "Page >" change the page.
- A click on a result shows its details at the right: pictures, name, author, site, tags, size, Minecraft version, downloads, license and description.
- The button "Filter" opens a screen with the sites and the tags. The list shows the tags of the selected site. A text field finds a tag. A click on a tag shows the results. The button "Done" shows the results of the site. A new site removes the selected tag.
- A click on a tag in the details shows the results with this tag, in the selected site.
- The button "Website" opens the page of the schematic in the web browser. The game shows the address and asks the player first.
- The button "Download" downloads the file of the selected schematic. The status line shows the progress in percent, or in KiB when the server does not give the length.
- When the file exists, the screen asks the player: "Keep both" or "Replace".
- The button "Load in Forgematica" loads the downloaded file as a placement at the player. The button is active only in a world.
- The status line shows the errors in red.
- With no enabled source, the screen shows the message "No source of schematics is enabled in this version."
- The requests and the downloads run on worker threads. The screen gets their results on the client thread.
- The details show one picture above the text. With more than one picture, a click on the picture shows the next picture, and its number is at the bottom right. When the space is too small, the screen shows no picture in the details.
- The class `BrowserLayout` gives the positions of the widgets and of the text areas for each screen size, from 320x240 scaled. Each button gets the width of its text, with a minimum width.
- The action buttons are at the bottom right. "Done" is at the right of the bottom row, with "Website" when the space is sufficient. "Download" and "Load in Forgematica" are on the same row or above it. "Keep both" and "Replace" take their places while the screen asks the question. When the buttons of a row do not fit in the column, they go on more rows.
- On a narrow screen, the order and the filter go on two rows. The details text uses the space between the filters and the action buttons.

## Sources

The source logic is in the package `source`.

- A source is a site with schematics. It searches, filters (text, site, tag, game version, order) and gives pages of results. It also gives the details of one schematic: name, author, site, tags, web page, size, materials, pictures, license and the URI of the file.
- The mod enables a source only when the site gives a documented public API, or states that it allows automated access. The comment on issue #2 gives the status of each site.
- The requests of a source run on a worker thread, never on the render thread.
- A source has a minimum time between two requests. The client waits for this time before each request.
- The client keeps each result for 5 minutes, with 64 results at most for each type. It keeps no failure.
- A JSON request uses HTTPS and an allowed host. It has a time limit of 15 seconds to the headers and a size limit of 2 MiB. It does not follow the redirects.
- Each cause of a failure has a text for the player in English and in French.
- The tests use recorded answers in `src/test/resources/fixtures`. No test uses the network.
- The requests send the User-Agent `SchematicBrowser/<version> (+https://github.com/Nicolas-s-minecraft-mods/SchematicBrowser)`.

### Combined results

The class `CombinedSource` puts the enabled sources in one list. The screen uses this source only.

- A page contains the page of each source, with one result of each source in turn. Thus a page can have more than 20 results.
- With a site in the filter, only the source of this site gives results.
- When a source fails, the page contains the results of the other sources. The screen shows an error when each source fails.
- The list of the tags has the tags of each source. The sources use the same id for the same tag, thus one tag filters all the sources.
- The id of a result is `<source id>:<id in the source>`.

### MineMev

The class `MinemevSource` uses the public API v2 of MineMev (`https://www.minemev.com/api/v2/`). The developer page of MineMev states that this API "is public and free to use" (https://www.minemev.com/developers/).

- The API also gives the posts of the sites that MineMev connects: RedenMC, Choculaterie and MCodex. The results of a search mix the posts of these sites.
- The id of a schematic is `<site>/<post id>`, for example `redenmc/4gt52k1071ksolotiters`.
- A search in one site uses the path `search/<site>/`.
- A search sends `search?page=&pagesize=&sort=&search=&tag=&versions=`. The order "Most downloaded" sends `sort=downloads`. MineMev has no order by name: the order "Name" sends `sort=newest`.
- The tags come from the tree `https://www.minemev.com/api/tags?tree=1`, with their French and English names. The tags with the most posts are first. The screen shows no alias.
- MineMev names the tag of the buildings "Decorations". The mod names it "Buildings" and puts it first.
- MineMev has no list of the tags of one site. For a site, the mod reads the 300 most downloaded posts at most, and adds the parents of their tags. Thus a rare tag can be missing.
- The page of a schematic is the field `url_redirect` when its host is allowed. Else, it is the page of the post on MineMev: `https://www.minemev.com/p/<site>/<post id>/`.
- The posts with the vendor `LitematicaGen` are in the site RedenMC.
- The details send two requests: `details/<site>/<id>/` and `files/<site>/<id>/`. The file is the first file with the type `litematic`, `schem` or `nbt`. With no such file, the screen shows an error.
- The author in the details is the field `creators`. MineMev gives no size, no materials and no license.
- The allowed hosts are `minemev.com`, `redenmc.com`, `choculaterie.com` and `mcodex.org`, with their subdomains. The files of the connected sites are on these hosts.
- The minimum time between two requests is 1 second.

### Modrinth

The class `ModrinthSource` gives the buildings in the mods and in the data packs of Modrinth (https://modrinth.com). These packs contain structures (`.nbt`) for the generation of the world.

- The mod contains an index of the buildings: `src/main/resources/assets/schematicbrowser/modrinth.json`. A search reads this index and sends no request.
- The script `python3 scripts/modrinth_index.py` makes the index from the public API of Modrinth (https://docs.modrinth.com). It reads only the packs with an open license from its list `LICENSES`. Run it again to add the new packs.
- The script keeps the complete buildings with only blocks of Minecraft. Its docstring gives the rules. The names of the files and of the folders give the name and the tag of a building. Thus a building can have a name that is not clear, or be a ruin.
- The search reads the name, the pack, the author, and the tag in English and in French. Each word must match. The buildings with the words in their name are first. Then the order takes one building of each pack in turn.
- The orders "Most downloaded" and "Newest" use the downloads and the date of the pack. The screen does not show the number of downloads, because it is not the number of the building.
- The details give the title of the pack and its license. The web page is the page of the pack.
- The index gives the position, the length and the hash of each structure in the file of its pack. The mod asks for these bytes only, with the HTTP header `Range`. The fragment of the URI contains these data (class `FilePart`).
- The limits of a structure are 4 MiB, with and without compression, and 128 blocks for a side. The mod refuses a structure with a different SHA-256 hash.
- The class `Building` makes the file for the player. It updates the structure to the version of the game, replaces the jigsaw blocks with their final blocks, and removes the entities, the technical blocks and the empty border.
- The allowed host is `modrinth.com`, with its subdomains.

## Pictures

The logic of the pictures is in the package `picture`. The class `PictureTextures` of the package `client` makes the textures of the game.

- The screen loads a picture when it draws it for the first time. Thus, it loads only the visible rows of the list.
- A request uses HTTPS and an allowed host of the source. It does not follow the redirects. The limits are 8 MiB, 40 million pixels, 15 seconds to the headers and 30 seconds for the full picture.
- Two worker threads get and decode the pictures. The formats are the formats that Java reads, for example PNG and JPEG. Java does not read WebP.
- The mod keeps each picture in two sizes: 640x360 at most for the details and 144x81 at most for the list. It keeps the proportions.
- The mod keeps 64 pictures at most, in memory only. It writes no picture on the disk. When the cache is full, it releases the picture that the screen used last a long time ago.
- A building of Modrinth has no picture: the mod draws it on a worker thread. The class `BuildingPainter` sends a ray through the blocks for each pixel, and finds the models and the textures of the game (`BlockSurfaces`). A block with no model, for example a chest, shows its shape with its particle texture.
- With no picture, the list shows an empty background and the details show the text "The picture is not available." A new search tries the failed pictures again.

## Download

The download logic is in the package `download`. The screen uses it.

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

## Forgematica

The link to Forgematica (Litematica for NeoForge) is in the package `litematica`. The screen uses it.

- Forgematica is optional. The mod has no compile dependency on it. The class `LitematicaBridge` finds the classes of Litematica (package `fi.dy.masa.litematica`) by reflection.
- With Forgematica, the downloads go to the schematics folder of Litematica. This folder can be a custom folder in the options of Litematica. With no Forgematica, the downloads go to the folder `schematics` of the game folder.
- The button "Load in Forgematica" reads the file and adds it to the loaded schematics of Litematica. It then makes a placement at the position of the player. The placement is enabled, visible and selected. Its name is the file name with no extension.
- Litematica reads a `.litematic` file directly. It converts a `.schem` file (Sponge) and a `.nbt` file (structure).
- With no Forgematica, the mod tells the player the name of the file in the schematics folder.
- When Forgematica has a different API, the mod tells the player that the version is not compatible. The file stays in the folder.
- The calls to Litematica run on the client thread.

## Features

- **Planned (#8)**: a view of the local files.
