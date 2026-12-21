# Text Formatting

Titles, subtitles, descriptions, task and reward names all support FTB Quests' formatting.

## The formatting editor

In the quest editor, click **Formatting...** above the description. Select text and click:
- **B** bold, **I** italic, **U** underline, **S** strikethrough, **?** scrambled, **Reset**
- one of the 16 colours, or **Hex colour** for any colour
- **Quest link...** (text that opens another quest), **Web link...**, **Picture...**, **Page break**

The preview on the right shows what players will see. It writes the codes below, so the files stay compatible with FTB Quests.

## & codes

| Code | | Code | |
|---|---|---|---|
| `&0` | black | `&8` | dark gray |
| `&1` | dark blue | `&9` | blue |
| `&2` | dark green | `&a` | green |
| `&3` | dark aqua | `&b` | aqua |
| `&4` | dark red | `&c` | red |
| `&5` | dark purple | `&d` | light purple |
| `&6` | gold | `&e` | yellow |
| `&7` | gray | `&f` | white |
| `&l` | **bold** | `&o` | *italic* |
| `&n` | underline | `&m` | strikethrough |
| `&k` | scrambled | `&r` | reset |

`&#FF8800` is any hex colour. `\&` is a plain `&`.

## JSON lines

A description line that starts with `[` or `{` is read as a Minecraft text component:

```json
["See ", {"text": "the next quest", "color": "aqua", "underlined": true,
  "clickEvent": {"action": "change_page", "value": "0F2A5C1B7D3E9A40"},
  "hoverEvent": {"action": "show_text", "contents": "Click to open"}}]
```

Hover text shows. Clicks: `change_page` opens a quest (any chapter), `open_url` opens a link (after asking), `run_command` runs a command.

## Pictures and page breaks

On their own line in a description:

```
{image:succsquests:uploaded/my_picture width:100 height:60 align:center}
{@pagebreak}
```

`align` is `left`, `center` or `right`. Short texture paths like `minecraft:item/emerald` mean that item's texture. Uploaded pictures are explained in [[Chapters and the Map]].
