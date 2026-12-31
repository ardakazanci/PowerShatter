# Power Shatter

![Power Shatter: the words "work in progress" breaking into glass shards inside a code editor](docs/images/work-in-progress.svg)

> [!WARNING]
> **Work in progress.** There's no working plugin yet, so there's nothing to install. This README describes what's planned.

Power Shatter is a plugin for JetBrains IDEs that applies its effects to the code itself, rather than around the caret. Delete some code and it breaks like glass. Undo, and the pieces fly back together. Fix an error, and the crack it left is sealed with gold, like [kintsugi](https://en.wikipedia.org/wiki/Kintsugi).

## Planned effects

| When you... | The editor... |
|---|---|
| Delete a character | Breaks it into a few falling pieces |
| Delete a word or selection | Spreads a crack from the caret, then breaks the characters in sequence |
| Delete a line | Cracks it, pauses the pieces briefly, then shatters it |
| Undo a deletion | Flies the pieces back to rebuild the text |
| Leave an error in the code | Draws a thin crack on that line |
| Fix the error | Seals the crack with gold |

## Design rules

- Typing is never delayed. Pauses apply to the pieces, not to the editor.
- The plugin only draws. It never changes the contents of your files.
- Effects don't block selection or mouse clicks.
- When nothing is on screen, no timer runs.
- If an effect fails, it's skipped and the editor carries on.

## Roadmap

- [ ] Project skeleton and CI
- [ ] Single character shatter
- [ ] Word and line shatter
- [ ] Reassembly on undo
- [ ] Settings, including intensity and reduced motion
- [ ] Error cracks and gold repair

The first release, v0.1, is planned to cover everything up to and including settings. Error cracks and gold repair are planned for v0.2.

## Compatibility

The plan is to support JetBrains IDEs from version 2025.3 onwards, without depending on any specific language.

## License

[MIT](LICENSE)
