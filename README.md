# Power Shatter

<p>
  <a href="https://github.com/ardakazanci/PowerShatter/issues?q=is%3Aissue+label%3Aroadmap"><img src="https://img.shields.io/badge/Status-Work_in_progress-F5A623" alt="Status: work in progress"></a>
  <a href="https://plugins.jetbrains.com"><img src="https://img.shields.io/badge/JetBrains_IDEs-2025.3%2B-000000?logo=jetbrains" alt="For JetBrains IDEs 2025.3 and later"></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&amp;logoColor=white" alt="Built with Kotlin"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Source_available-blue" alt="License: source available"></a>
  <a href="https://github.com/ardakazanci/PowerShatter/issues"><img src="https://img.shields.io/github/issues/ardakazanci/PowerShatter" alt="Open issues"></a>
  <a href="https://github.com/sponsors/ardakazanci"><img src="https://img.shields.io/badge/Sponsor-EA4AAA?logo=githubsponsors&amp;logoColor=white" alt="Sponsor on GitHub"></a>
  <a href="https://buymeacoffee.com/ardakazanci"><img src="https://img.shields.io/badge/Buy_Me_a_Coffee-Support-FFDD00?logo=buymeacoffee&amp;logoColor=000000" alt="Support on Buy Me a Coffee"></a>
</p>

![A deleted line of code shatters like glass, and undo puts it back together](docs/images/marketplace/shatter-and-undo.gif)

> [!NOTE]
> **Not released yet.** Version 1.0 is being prepared for JetBrains Marketplace.

Power Shatter is a plugin for JetBrains IDEs that applies its effects to the code itself, rather than around the caret. Delete some code and it breaks like glass. Undo, and the pieces fly back together. Fix an error, and the crack it left is sealed with gold, like [kintsugi](https://en.wikipedia.org/wiki/Kintsugi).

## Effects

| When you... | The editor... |
|---|---|
| Delete a character | Breaks it into a few falling pieces |
| Delete a word or selection | Spreads a crack from the caret, then breaks the characters in sequence |
| Delete a line | Cracks it, pauses the pieces briefly, then shatters it |
| Undo a deletion | Flies the pieces back to rebuild the text |
| Leave an error in the code | Draws a thin crack on that line |
| Fix the error | Seals the crack with gold |

Choose the effects, their intensity and reduced motion in **Settings | Editor | Power Shatter**.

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
- [ ] Release on JetBrains Marketplace

## Compatibility

Power Shatter supports JetBrains IDEs from version 2025.3 onwards and doesn't depend on any specific language. It's tested with IntelliJ IDEA 2025.3 and 2026.3.

## Support

Power Shatter is free, with every effect included. If you enjoy it, it would make me very happy if you star the project and [follow me on GitHub](https://github.com/ardakazanci).

You can also [sponsor the project on GitHub](https://github.com/sponsors/ardakazanci) or [buy me a coffee](https://buymeacoffee.com/ardakazanci).

## License

The source code is public, but it isn't open source. You can read it, and build it to review it or suggest a change, but not distribute it. See the [license](LICENSE). Released versions are covered by the [end user license agreement](docs/EULA.md).

Code published up to commit `3cae285` remains available under the MIT License.
