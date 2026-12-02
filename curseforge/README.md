# CurseForge page material

The CurseForge upload API only takes files (that is how 1.1.0 was uploaded). The project description and the Images
tab can only be edited on the website, so everything for them is here.

## Description
1. Open the project's description editor on the website.
2. If the editor has a Markdown mode, paste `description.md`. Otherwise switch it to its HTML or source view and paste
   `description.html`, which is the same text.
3. Each `[IMAGE: file.png — caption]` line marks where a picture goes. Upload the screenshots first (below), then put
   the picture in place of the line, with the editor's image button or as `![caption](image URL)` in Markdown.

`summary.txt` is the one-line summary shown under the project name.

## Images tab
Upload the files in `screenshots/`. `screenshots/captions.md` has a title and a description for each, in a sensible
order. `02_adder.png` works well as the featured image.

## Changelog
`changelog-1.1.0.md` is the changelog that went out with the 1.1.0 file.

## Retaking the screenshots
They were taken in the showcase world (`int16stone-showcase.zip`, built by `scripts/showcase-world.py`), in fullscreen
with the HUD hidden. The GUI pictures are crops of the open screen. In `19_portable_reader.png` a development tool's
on-screen note was painted out of the top-left corner; nothing else in any picture was edited.
