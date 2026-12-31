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

## Detecting deletions: an action listener

`DocumentListener` alone can't tell a key press from a refactoring that removes one character. `AnActionListener` marks the time when one of the editor's delete actions is running, such as `EditorBackSpace`, `EditorDeleteToWordStart` or `EditorDeleteLine`, and only deletions in that time count. Undo, reformatting and reloads from disk happen outside those actions.

The alternative was to wrap the editor's own handlers for those keys. That would put our code in the path of every key press, so a mistake could break typing.

With several carets, one action changes the document several times. The deletions are collected and start together when the action ends, so they share the piece limit, and the lines below are already in their final place.

Cut isn't included, because the text is moved rather than deleted.

## Colors: lexer first, then analysis

The editor highlighter gives colors from the lexer only. Colors that code analysis adds, such as those for functions and properties, are in the markup model. Both are merged in layer order, so a piece has the color that was on screen.

## Drawing: one image in memory

**Stage 2, measured on an Apple silicon Mac with Java's Metal pipeline.**

Drawing each piece straight to the screen has a fixed cost per piece on the GPU, whatever its size. For 285 small pieces, which is about one deleted line, a frame took about 11 ms. Drawing the same pieces into one image in memory and copying that to the screen took about 2 ms.

Packing the pieces into a single texture didn't help, because the cost is in the draw calls.

**Choice:** `ShardLayer` draws into one image, which is freed when the animation ends.

**Trade-off:** the cost now grows with the number of pixels. When a deletion covers many lines of a HiDPI display, the pieces are drawn at half resolution.

## Bouncing: paths planned up front

Each piece's path, including its bounces, is worked out when it breaks. After that, its position depends only on time. It's the same at any frame rate, and drawing needs no collision checks.

**Trade-off:** pieces don't react to edits or scrolling that change the lines below while they fall. The effect lasts less than a second, so this is hard to notice.

## Large deletions: only what's visible

Only text in the visible area is read, so deleting 500 lines costs the same as deleting one screen. Past 240 characters, neighbors with the same style break as one piece. If there are still too many, some are left out evenly.

## Undo: hide the restored text with a highlighter

The text is back in the document as soon as undo runs, so without hiding it, the pieces would fly to text that's already there.

**Choice:** a temporary highlighter with a transparent text color, one layer above the selection. It hides only the letters. The selection, the caret line and other backgrounds look normal, and the document isn't touched.

**Trade-off:** a highlighter that's left behind would leave text invisible. It's removed when the pieces arrive, which takes at most 0.75 seconds, and also on any change to the document, on an error, and when the editor closes or the plugin is unloaded.

## Undo: don't rewind the fall

At first the return played the fall backwards. All pieces of a character left together, took equally long and started close to home, so the text seemed to slide in as a block.

**Choice:** every piece gets its own direction, distance, start, speed, curve and spin. It bursts out, tumbles, and is pulled home. Characters further from the caret still tend to go first.

## Undo: read the text when it's done

One undo can apply many changes. Past about fifty, for example after holding Backspace, the platform switches the document to bulk mode, where the editor has no layout. So during undo only the offsets of restored text are followed, and the text is read once undo has finished.

If undo replaces or moves text, it's reverting something like a rename, and there's no effect. Text that was cut does come back in pieces, because undo can't tell it from a deletion.

Redo has no effect of its own. It only ends a return that's still running.

## Settings: read when an effect starts

Choices are saved for the whole IDE in `power-shatter.xml`. Effects read them each time they start, so there's nothing to notify and no restart. An effect that's already running finishes with the choices it started with.

## Settings preview: the real overlay in a small editor

**Choice:** the preview is a read-only editor that uses the same capture code and the same `ShatterOverlay` as real editors. It plays what's selected on the page, before it's applied. The listeners ignore it, because it isn't a main editor.

**Trade-off:** the preview deletes and restores text in its own document, so it has to put the sample back whenever it's interrupted. It plays when the page opens, when a choice changes and on request, but never in a loop, so no timer runs while the page is just open.

## Reduced motion: fade whole characters

With reduced motion, deleted characters fade out where they were and restored ones fade in, in 0.15 seconds. Nothing breaks, moves or grows. Intensity doesn't apply to these fades.

When a whole line is deleted, the next line moves up at once, so the fading text briefly overlaps it. Delaying the edit isn't an option, because typing must never wait.

## Typing mark: off by default

It reacts to `AnActionListener.afterEditorTyping`, once the character is in the document. The cracks leave a gap in the middle, so the character stays readable. They're gone within 0.17 seconds.

## Shortcut: Ctrl+Alt+Shift+8, or Option+Shift+Command+8 on macOS

Nothing in IntelliJ IDEA 2025.3 or its bundled plugins uses it. The only free letter with these modifiers is Q, but Option+Shift+Command+Q logs out of macOS without asking.

## Errors: ask the editor's highlights when analysis finishes

`DaemonListener.daemonFinished` says when code analysis is done. The errors are then read from the highlighters that the IDE added to the document, so any language works and nothing is analyzed twice.

Only the severity `ERROR` itself counts. "`ERROR` or higher" would include the highlight of the element under the caret, which the platform ranks one above errors.

Results are ignored while the IDE is indexing or in power save mode, because errors are then missing without being fixed.

## Errors: every change restarts the wait

An error gets a crack once it has been there for 1.5 seconds without any change to the document. Counting from when the error first appeared isn't enough: a line that takes five seconds to type can be wrong the whole time.

A crack is repaired once analysis no longer finds the error and nothing has been typed for 0.7 seconds. Opening a comment, for example, hides every error below it until the comment is closed. Without the wait, those cracks would turn to gold and come back.

**Trade-off:** while someone types without a pause, new errors don't crack and fixed ones aren't sealed.

## Errors: a crack is a highlighter

**Choice:** each crack is a highlighter with its own renderer, not part of the overlay. The editor moves it along with the text and draws it behind the letters and the error underline, so both stay readable. If the text is deleted, the highlighter goes with it, and there's nothing left to repair.

A crack reaches at most seven line heights to either side of the error, so a long line isn't crossed out.

**Trade-off:** the editor draws it again on every repaint, for as long as the error exists. So a crack that has finished growing is kept as a picture. With more than eight repairs at once, for example after adding an import, the gold is drawn without its glow.

There's no crack for an error on a blank line, and at most 200 per editor.

## Hardening: what was measured

Measured on 2026-12-31 on an Apple Silicon Mac, in an XML file with 10,000 lines. The first table is the time the plugin adds to one key press, from reading the text to starting the effect.

| Action | Median | 95th percentile |
| --- | --- | --- |
| Backspace | 0.5 ms | 1.2 ms |
| Delete a word | 0.4 ms | 0.9 ms |
| Delete a line (55 characters) | 1.5 ms | 1.8 ms |
| Undo a deleted line | 1.3 ms | 1.5 ms |
| Delete 9,000 lines, then undo | 18 ms | 25 ms |

Drawing one frame at the Maximum intensity, on Metal at 2x:

| Deleted text | Median | 95th percentile |
| --- | --- | --- |
| One character | 0.1 ms | 0.3 ms |
| One line | 1.0 ms | 1.1 ms |
| 60 lines | 3.7 ms | 4.1 ms |

The targets are 1 ms on average to capture a character and 4 ms to draw a frame. The slowest frames of a 60-line deletion at Maximum go slightly over.

## Hardening: unloading without a restart

The plugin was disabled and enabled again in a separate IDE while pieces were flying, while undo was hiding text and while a crack was on screen. Each time its classes were freed, and the editor kept no component or highlighter from it. With only a finished crack on screen, none of the plugin's timers run.

**Known limit:** if the plugin is unloaded at the very moment its settings page closes, the IDE may ask for a restart. The classes are still freed shortly after, and 0.4 seconds later unloading works.

## Subscription: only the error effects

**Choice:** deleting and undoing are free, and cracks on errors and their gold need a subscription. JetBrains Marketplace calls this freemium. The IDE gets the license from JetBrains, and the plugin checks its signature with code adapted from JetBrains' own example. The plugin itself never uses the network.

The settings preview plays the paid effects without a subscription, so they can be seen before buying.

**Trade-off:** anyone who can read the code can also remove the check. The license forbids it, but nothing prevents it. Obfuscating the released version wouldn't help while the source is public.

## Subscription: local builds have everything

A version that ends in `-SNAPSHOT` doesn't ask for a subscription, so the paid effects can be worked on. The version is written to a file at build time, because the platform's API for reading it became internal in 2026.3.
