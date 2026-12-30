import java.nio.charset.StandardCharsets

File generator = new File('release_notes.groovy').canonicalFile
assert generator.isFile() : 'Run regression tests from the repository root.'

String rewriteReleaseNotes(File script, String input) {
  File inputFile = File.createTempFile('release-notes-regression-', '.md')
  try {
    inputFile.setText(input, StandardCharsets.UTF_8.name())
    Process process = new ProcessBuilder('groovy', script.absolutePath, inputFile.absolutePath)
      .redirectErrorStream(true)
      .start()
    String output = process.inputStream.getText(StandardCharsets.UTF_8.name())
    assert process.waitFor() == 0 : "Generator failed:\n${output}"
    return output
  } finally {
    inputFile.delete()
  }
}

String categorizedOnly = rewriteReleaseNotes(generator, '''## Features
* api: introduce an endpoint (#12) (developer)

## Chores
* deps: bump package from 1.0 to 2.0 (#13) (dependabot[bot])
''')
assert categorizedOnly.contains('## Features\n* api: introduce an endpoint (#12) (developer)')
assert categorizedOnly.contains('## Chores\n* deps: bump package from 1.0 to 2.0 (#13) (dependabot[bot])')
assert !categorizedOnly.contains('## ✨ Features & highlights')
assert !categorizedOnly.contains('## 📦 Dependencies')

String mixed = rewriteReleaseNotes(generator, '''## Chores
* maintenance: Add new workflow (#20) (developer)

## Commits
- abcdef1: Fix startup failure (developer)

## Documentation
* guide: update installation instructions (#21) (developer)
''')
assert mixed.contains('## Chores\n* maintenance: Add new workflow (#20) (developer)')
assert mixed.contains('## Documentation\n* guide: update installation instructions (#21) (developer)')
assert mixed.contains('## 🐞 Bug fixes\n- abcdef1: Fix startup failure (developer)')
assert !mixed.contains('## ✨ Features & highlights')
assert !mixed.contains('## 📚 Documentation')

String categoryAfterCommits = rewriteReleaseNotes(generator, '''## Commits
- abc1234: Fix loading issue (developer)

## Chores
- fedcba1: Add new deployment configuration (developer)

## Commits
- 123abcd: Update README.md (developer)
''')
assert categoryAfterCommits.contains('## Chores\n- fedcba1: Add new deployment configuration (developer)')
assert categoryAfterCommits.contains('## 🐞 Bug fixes\n- abc1234: Fix loading issue (developer)')
assert categoryAfterCommits.contains('## 📚 Documentation\n- 123abcd: Update README.md (developer)')
assert !categoryAfterCommits.contains('## ✨ Features & highlights')

String nestedCategory = rewriteReleaseNotes(generator, '''## Continuous Integration
### Workflows
* **release:** adjust publishing sequence (developer)
''')
assert nestedCategory.contains('## Continuous Integration\n### Workflows\n* **release:** adjust publishing sequence (developer)')
assert !nestedCategory.contains('## 🏗️ Build & Packaging')

String plainList = rewriteReleaseNotes(generator, '''- abc1234: Fix cache invalidation (developer)
- def5678: Update README.md (developer)
''')
assert plainList.contains('## 🐞 Bug fixes\n- abc1234: Fix cache invalidation (developer)')
assert plainList.contains('## 📚 Documentation\n- def5678: Update README.md (developer)')

// Real-world upstream misclassifications (JD-GUI Duo 2.0.120).
String misclassified = '''## ✨ Features
- Merge on a fallback review when Codex cannot review [#547](https://github.com/nbauma109/jd-gui-duo/pull/547) ([Author](https://github.com/nbauma109/jd-gui-duo/commit/abcdef1))
- Show the control flow graph as movable boxes instead of a PlantUML image
- Handle the reviews of pull requests from forks

## 🐞 Bug Fixes
- Wait for JitPack without provoking HTTP 429
- Fall back to Maven Central when the mirror lacks the latest Maven
- Don't open the folder of a loose class file as an archive

## ♻️ Code Refactoring
- Consume source line mappings from Transformer API

## 👷 Continuous Integration
- Pin release action to 997afce

## 🧹 Chores
- Run CodeRabbit on demand, in quiet mode, reviews only
- Roll out Kai, Qodo and Greptile on-demand reviews
- Keep WinGet release notes within the manifest limit
- Replace netbeans-visual-diff-standalone with built-in DiffPanel and shared search icons
- Automated cleanup refactoring
- **deps**: Bump org.eclipse.jdt:org.eclipse.jdt.core from 3.47.0 to 3.48.0

## 🏗️ Build & Packaging
- Update jitpack download links for new release 2.0.119

## 📚 Documentation
- Make both side panels resizable, dockable and collapsible
- Fix macOS Dock icon reverting to Java Duke in .app bundle launcher
- Update README for bleeding edge version reference
- Fix documentation typo

[Download](https://example.com/download)
'''
String corrected = rewriteReleaseNotes(generator, misclassified)
def sections = corrected.split(/(?m)^## /).findAll { it.trim() }
def sectionFor = { String bullet -> sections.find { it.readLines().any { line -> line.contains(bullet) } }.readLines()[0] }
assert sectionFor('fallback review') == '👷 Continuous Integration'
assert sectionFor('reviews of pull requests') == '👷 Continuous Integration'
assert sectionFor('Wait for JitPack') == '👷 Continuous Integration'
assert sectionFor('Fall back to Maven Central') == '👷 Continuous Integration'
assert sectionFor('Run CodeRabbit') == '👷 Continuous Integration'
assert sectionFor('Roll out Kai') == '👷 Continuous Integration'
assert sectionFor('Keep WinGet') == '👷 Continuous Integration'
assert sectionFor('Replace netbeans') == '♻️ Code Refactoring'
assert sectionFor('Automated cleanup') == '♻️ Code Refactoring'
assert sectionFor('Update jitpack download links') == '📚 Documentation'
assert sectionFor('Make both side panels') == '✨ Features'
assert sectionFor('Fix macOS Dock icon') == '🐞 Bug Fixes'
assert sectionFor('Fix documentation typo') == '📚 Documentation'
assert sectionFor('Bump org.eclipse.jdt') == '🧹 Chores'
assert !corrected.contains('## 🏗️ Build & Packaging')
assert corrected.contains('[Download](https://example.com/download)')
assert misclassified.readLines().findAll { it.startsWith('- ') }.sort() ==
       corrected.readLines().findAll { it.startsWith('- ') }.sort()
assert rewriteReleaseNotes(generator, corrected) == corrected

String newDestination = rewriteReleaseNotes(generator, '''## Features
- Handle reviews of pull requests from forks

## Documentation
- Fix documentation typo

## Custom
- Handle reviews of pull requests from forks
''')
assert newDestination.contains('## 👷 Continuous Integration\n- Handle reviews of pull requests from forks')
assert newDestination.contains('## Custom\n- Handle reviews of pull requests from forks')
assert newDestination.contains('## Documentation\n- Fix documentation typo')
assert !newDestination.contains('## Features')

// Moving the only bullet must not discard non-bullet Markdown in the source section.
String trailingProse = rewriteReleaseNotes(generator, '''## Features
A note before the bullet.

- Handle the reviews of pull requests from forks

[Download](https://example.com/download)

## Continuous Integration
- Existing workflow
''')
assert trailingProse.contains('## Features\nA note before the bullet.\n\n\n[Download](https://example.com/download)')
assert trailingProse.contains('## Continuous Integration\n- Existing workflow\n- Handle the reviews of pull requests from forks')
assert rewriteReleaseNotes(generator, trailingProse) == trailingProse

// Neither removing nor inserting a bullet may split a multiline Markdown item.
String multiline = rewriteReleaseNotes(generator, '''## Features
- Handle the reviews of pull requests from forks

  Additional detail about fork reviews.

  - Nested detail
- Wait for JitPack without provoking HTTP 429

## Continuous Integration
- Existing workflow

  More details about the workflow.

  - Nested detail

[Download](https://example.com/download)
''')
assert multiline.contains('## Features\n- Handle the reviews of pull requests from forks\n\n  Additional detail about fork reviews.\n\n  - Nested detail')
assert multiline.contains('## Continuous Integration\n- Existing workflow\n\n  More details about the workflow.\n\n  - Nested detail\n- Wait for JitPack without provoking HTTP 429\n\n[Download](https://example.com/download)')
assert rewriteReleaseNotes(generator, multiline) == multiline

// Author names must not trigger the CI override (or suppress a real app fix).
String authorMetadata = rewriteReleaseNotes(generator, '''## Features
- Add a review panel (Codex) [#12](https://github.com/example/project/pull/12)
- Add a review tab (CodeRabbit)
- Handle reviews of pull requests from forks (developer) [#13](https://github.com/example/project/pull/13)

## Documentation
- Fix macOS Dock icon (Docs) [#14](https://github.com/example/project/pull/14)
- Fix documentation typo (developer)
''')
assert authorMetadata.contains('## Features\n- Add a review panel (Codex) [#12](https://github.com/example/project/pull/12)\n- Add a review tab (CodeRabbit)')
assert authorMetadata.contains('## 👷 Continuous Integration\n- Handle reviews of pull requests from forks (developer) [#13](https://github.com/example/project/pull/13)')
assert authorMetadata.contains('## 🐞 Bug Fixes\n- Fix macOS Dock icon (Docs) [#14](https://github.com/example/project/pull/14)')
assert authorMetadata.contains('## Documentation\n- Fix documentation typo (developer)')

String raw = rewriteReleaseNotes(generator, '''## Commits
- abc1234: Update jitpack download links for new release 2.0.119 (developer)
- def5678: Merge on a fallback review when Codex cannot review (developer)
- abc7890: Merge pull request #123 from example/branch (developer)
''')
assert raw.contains('## 📚 Documentation\n- abc1234: Update jitpack download links')
// Only actual merge commits are excluded, not substantive changes starting with 'Merge'.
assert raw.contains('## 👷 Continuous Integration\n- def5678: Merge on a fallback review')
assert !raw.contains('abc7890')

println 'Release notes regression tests passed.'
