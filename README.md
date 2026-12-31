# Power Shatter

<p>
  <a href="https://github.com/ardakazanci/PowerShatter/issues?q=is%3Aissue+label%3Aroadmap"><img src="https://img.shields.io/badge/Status-Work_in_progress-F5A623" alt="Status: work in progress"></a>
  <a href="https://github.com/ardakazanci/PowerShatter/issues/1"><img src="https://img.shields.io/badge/JetBrains_IDEs-2025.3%2B_planned-000000?logo=jetbrains" alt="Planned support: JetBrains IDEs 2025.3 and later"></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&amp;logoColor=white" alt="Built with Kotlin"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/ardakazanci/PowerShatter?color=blue" alt="License: MIT"></a>
  <a href="https://github.com/ardakazanci/PowerShatter/issues"><img src="https://img.shields.io/github/issues/ardakazanci/PowerShatter" alt="Open issues"></a>
  <a href="https://github.com/sponsors/ardakazanci"><img src="https://img.shields.io/badge/Sponsor-EA4AAA?logo=githubsponsors&amp;logoColor=white" alt="Sponsor on GitHub"></a>
  <a href="https://buymeacoffee.com/ardakazanci"><img src="https://img.shields.io/badge/Buy_Me_a_Coffee-Support-FFDD00?logo=buymeacoffee&amp;logoColor=000000" alt="Support on Buy Me a Coffee"></a>
</p>

![Power Shatter: the words "work in progress" breaking into glass shards inside a code editor](docs/images/work-in-progress.svg)

> [!WARNING]
> **Work in progress.** There's no release to install yet. So far, deleted characters, words, selections and lines shatter, and undo puts them back together. Lines with errors crack, and fixing the error seals the crack with gold. Settings are under **Settings | Editor | Power Shatter**. The rest of this README describes what's planned.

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

- [x] Project skeleton and CI
- [x] Single character shatter
- [x] Word and line shatter
- [x] Reassembly on undo
- [x] Settings, including intensity and reduced motion
- [x] Error cracks and gold repair

The first release, v0.1, is planned to cover everything up to and including settings. Error cracks and gold repair are planned for v0.2.

## Compatibility

The plan is to support JetBrains IDEs from version 2025.3 onwards, without depending on any specific language.

## Support

If you'd like to support the project, you can [sponsor it on GitHub](https://github.com/sponsors/ardakazanci) or [buy me a coffee](https://buymeacoffee.com/ardakazanci).

## License

[MIT](LICENSE)
