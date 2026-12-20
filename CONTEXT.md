# Photo Gallery

An Android app that displays the device's photos, organised into albums like the native gallery, with a Favourites feature as its centrepiece.

## Language

**Album**:
A device folder that contains Media Items (e.g. Camera, Screenshots, WhatsApp Images). Albums map 1:1 to folders on the device and are never nested inside other albums.
_Avoid_: Collection, folder (in UI copy), date bucket

**Photo**:
An image file on the device, belonging to exactly one Album (the folder it lives in). GIFs count as Photos.
_Avoid_: Picture, image (in domain discussion)

**Video**:
A video file on the device, shown as a tile alongside Photos (with a duration badge) and playable in the viewer. Videos can be Favourites like Photos.

**Media Item**:
A Photo or a Video — the umbrella term when a rule applies to both (tiles, Date Groups, favouriting, deletion). Folders hidden via `.nomedia` are excluded entirely.
_Avoid_: File, asset

**Media Access**:
Which media the app may read right now: None, PhotosOnly, SelectedPhotos or Full. Resolved from granted permissions and the Android version.
_Avoid_: permission state, access level

**Ignore List**:
An app-private list of device folders the user has chosen to hide. An ignored folder does not appear as an Album and its Media Items appear nowhere in the app (including the Favourites Section). Distinct from `.nomedia`, which is a device-wide convention; the Ignore List only affects this app.
_Avoid_: Blacklist, hidden albums

**Date Group**:
A section within an Album's grid, headed by a date label, containing the Media Items added to the device on that date. Grouping is by date added (file date), not the date the photo was taken (EXIF).
_Avoid_: Date bucket, section (in domain discussion)

**Favourite**:
A Media Item the user has marked with the heart icon. Favouriting does not move or copy the item out of its Album.
_Avoid_: Liked, starred, bookmarked

**Favourites Section**:
The dedicated view listing all Favourites across every Album, presented exactly like an Album's grid (tiles with Date Groups). It is not an Album — it has no backing device folder, and a Favourite still belongs to its original Album.
_Avoid_: Favourites album, favourites folder

**Trash**:
Media Items marked as trashed through Android's MediaStore trash request. They remain on the device temporarily and are scheduled for permanent removal by Android after 30 days.
_Avoid_: Deleted (when an item is only trashed)

**Media Details**:
Read-only facts about a Media Item shown in the viewer Info sheet: name, Album, path, size, dimensions, dates, camera and (for Videos) duration where available.
_Avoid_: metadata (in UI copy), properties

**Slideshow**:
Hands-free playback through the Photos in a grid, skipping Videos, until the user stops it.
_Avoid_: auto-play, presentation

**Column Count**:
The remembered number of tiles across a grid, from 2 to 6, defaulting to 3.
_Avoid_: zoom level, grid size

**Date Scrubber**:
The draggable track beside a long grid that maps position to Date Groups so the user can jump by date.
_Avoid_: scrollbar, fast scroll

**Search Result**:
The Albums whose names match a query, plus the Media Items whose file names or dates match.
_Avoid_: hits, matches (in domain discussion)

**Media Analysis**:
An app-private, on-device record per Media Item — byte size, optional content hash and optional perceptual hash — used to build Cleanup suggestions. Never transmitted.
_Avoid_: index, AI, ML, scanning

**Duplicate Group**:
Two or more Media Items with byte-identical content.
_Avoid_: dupes, twins

**Similar Group**:
A run of Photos added within seconds of each other whose perceptual hashes are very close, as in burst shooting.
_Avoid_: burst, near-duplicates

**Clutter**:
Media Items worth reviewing that are not duplicates: large videos and screenshots.
_Avoid_: junk, mess

**Cleanup**:
The screen that presents Duplicate Groups, Similar Groups and Clutter for review. It only suggests; deletion always goes through the system dialog.
_Avoid_: cleaner, storage saver
