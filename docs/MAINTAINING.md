# Maintaining BIS Finder

For anyone building the plugin or updating its data. Players don't need any of this.

## Building

Requires Java 11.

```
./gradlew runClient   # starts RuneLite in developer mode with the plugin
./gradlew test
```

`runClient` also loads **BIS Finder test accounts**: pick one in its settings (Early, Mid-game, Late-game or Maxed) and BIS Finder
uses that account's levels and bank instead of yours. Each account is a text file in
`src/test/resources/com/bisfinder/accounts`. It's only in the developer client, never in the released plugin.

## Keeping the data current

A GitHub Action (`.github/workflows/data-refresh.yml`) runs every Monday, and can also be run by hand from the
**Actions** tab:

- It refreshes the data with `scripts/update_data.py`. If anything changed, it runs the tests and opens a pull request
  listing the added and changed items and monsters. What the calculator's data gets wrong or leaves out is corrected by
  hand, from the wiki's boss pages: max hits in `scripts/boss_hits.json`, and each phase's HP and attacks in
  `scripts/boss_phases.json`. New bosses with phases need an entry there.
- It runs `scripts/check_formulas.py` and opens an issue when the wiki calculator's formula code has changed, since
  those changes need code updates here. After reviewing, run `python scripts/check_formulas.py --accept` and commit.

`WikiCalculatorTest` compares damage numbers with ones taken from the wiki's calculator, for a few hundred setups. A setup is
skipped once the game changes its items or monster, and the test asks for new ones when fewer than 150 are left.

## Releasing

1. Merge the data pull request, if there is one.
2. Raise `version` in both `src/main/resources/com/bisfinder/version.properties` and `runelite-plugin.properties` (a test
   checks they match), and name the version in `CHANGELOG.md`.
3. Update the commit in the Plugin Hub entry.
