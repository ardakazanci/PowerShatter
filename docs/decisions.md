# Decisions

## Overlay: a transparent component on the editor content

**Stage 1, checked against the 2025.3 platform source.**

The pieces need a layer above the code that scrolls with it, lets the mouse through and costs little to redraw.

| | `IdeGlassPaneUtil.installPainter` | Transparent component on `editor.contentComponent` |
|---|---|---|
| Repainted area | The target component's full bounds on every frame. `Painter` has no way to ask for a smaller area. | Any rectangle, so only the old and new positions of the pieces |
| Effect on the rest of the IDE | Makes the window's glass pane visible while the painter is installed | None outside the editor |
| Coordinates | Painted from the window's root, then converted | Already in editor content coordinates |
| Scrolling | Has to follow the editor and be clipped to it | Moves with the code and is clipped by the viewport |
| Mouse | Not affected | Needs `contains()` to return `false` |

**Choice:** the transparent component (`ShatterOverlay`). Repainting only the pieces is what keeps the effect cheap, and content coordinates keep the pieces aligned with the code while scrolling. The platform puts embedded inlay components on the same parent.

**Trade-off:** the overlay is a child of the editor's component, so it must be removed when the editor closes or the plugin is unloaded. It's a `Disposable` tied to both.

## Detecting Backspace and Delete: an action listener

`DocumentListener` alone can't tell a key press from a refactoring that removes one character. `AnActionListener` marks the time when the `EditorBackSpace` or `EditorDelete` action is running, and only deletions in that time count. Undo, reformatting and reloads from disk happen outside those actions.

The alternative was to wrap the editor's own handlers for those keys. That would put our code in the path of every key press, so a mistake could break typing.

## Colors: lexer first, then analysis

The editor highlighter gives colors from the lexer only. Colors that code analysis adds, such as those for functions and properties, are in the markup model. Both are merged in layer order, so a piece has the color that was on screen.
