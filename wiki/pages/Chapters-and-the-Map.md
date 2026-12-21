# Chapters and the Map

## Chapters and groups

- **+ New chapter** at the bottom of the chapter list (edit mode).
- Right-click a chapter: **Rename / icon**, **Move up / down**, **Delete chapter**.
- **Group:** set it in the chapter editor. Groups are collapsible headings in the chapter list; type a new name to make a new group. Groups nobody uses any more are removed.
- **Progression** per chapter: see [[Book Settings|Book Settings#progression]].

## Pictures on the map

### Upload by dragging

In edit mode, **drag a picture file onto the map**. It's uploaded and placed where you dropped it, 3 squares wide. Its `{image:...}` code for [[descriptions|Text Formatting]] is copied to your clipboard too.

- PNG, JPEG, GIF and BMP work (others are turned into PNG). WebP doesn't.
- Big pictures are shrunk to fit 2048 x 2048 and 4 MB.
- Links dragged from a browser or Discord are downloaded first.
- Only ops can upload.

Uploads are stored in `config/succsquests/images/` (ship that folder with your pack) and sent to players when they first need one. In files and descriptions they're `succsquests:uploaded/<name>` (lowercase).

### Any texture

Right-click the map: **Add a picture here...** and type a texture id, e.g. from a resource pack (`mypack:textures/quests/logo.png`, or short forms like `minecraft:item/emerald`). Suggestions include uploaded pictures.

### Editing pictures

- **Drag** a picture to move it.
- **Right-click** it: Bigger, Smaller, Rotate 45°, Bring in front of / Send behind lines, Edit..., Delete picture.
- **Edit...** sets the picture, width, height, rotation, opacity, tint colour, a click action (a link), behind lines, and editors only (only visible in edit mode).

## Quest links

To show a quest in another chapter too (like FTB's quest links): right-click it, **Also show in <chapter>**. The copy is a link to the same quest; drag it to move it, right-click to open the real quest or remove the link.

## Autofocus and invisible chapters

Chapters imported from FTB can autofocus a quest when opened (`autofocus_id`) or be always invisible (`always_invisible`); both are kept and used.
