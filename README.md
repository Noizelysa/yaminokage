# YaminoKage

**YaminoKage** (`com.yaminokage.unicodepad`) is an Android Unicode character pad, fancy font explorer, and custom symbol keyboard forked from [Ryosuke839/UnicodePad](https://github.com/Ryosuke839/UnicodePad), styled with a signature **Dark + Gold** aesthetic.

## Features

- **Dark + Gold Theme (Default)**: Deep obsidian surfaces (`#0D0D10` / `#121216` / `#16161B`) paired with gold accents (`#D4AF37` / `#F2D06B`), rounded cards/chips, themed icons, and adaptive launcher icon.
- **Full Unicode Pad**: Browse all Unicode blocks, search by character name or Unihan reading, inspect code points, UTF-8 bytes, font metrics, radical-stroke index, Emoji, Favorites, Recent history, and edit sessions with undo/redo.
- **New Character Table (`Symbols` Tab)**: Editable data-driven table (`app/src/main/assets/character_table.json`, plus optional `character_table.csv`) with **Symbols**, **Arrows**, **Decorative**, **Math**, **Box / Lines**, **Emoji**, and **Kaomoji** categories.
- **Font Category (`Fonts A-Z` Tab)**: Interactive `A`–`Z` letter tabs showing 38 Unicode style variants per letter (Bold, Italic, Bold Italic, Script, Fraktur, Double-Struck, Sans, Monospace, Circled, Squared, Small Caps, Fullwidth, Superscript, Upside Down) loaded from `app/src/main/assets/font_variants.json`, with one-tap toggle between **Tap: Type** and **Tap: Copy**.
- **Auto-Loading Asset Fonts**: Place any `.ttf` or `.otf` file inside `app/src/main/assets/fonts/` and rebuild — YaminoKage automatically detects and lists it in the Font Selector alongside user-imported fonts and fallback chains.
- **Fancy Text Keyboard (`InputMethodService`)**: System-wide Dark + Gold keyboard (`YaminoKage Fancy Keyboard`) that converts typed text into 20+ Unicode font styles in real time, supports prefix/suffix **Decorations** (presets + custom prefix/suffix + Wrap Box compose buffer), and includes a quick Symbols/Custom Board drawer. Enable & select it directly from **Settings → Fancy Text Keyboard**.
- **Custom Board (`Board` Tab)**: Create multiple named symbol boards, add custom characters/kaomoji/strings (or send any character from the detail sheet via `+ Board`), rename boards/items, remove entries, drag-to-reorder in both grid and list modes, and persist automatically to local storage (`custom_boards.json`) with JSON backup export/import.

## Project Details

- **App Name**: `YaminoKage`
- **Package Name / Application ID**: `com.yaminokage.unicodepad`
- **Fork Repository**: [`Noizelysa/yaminokage`](https://github.com/Noizelysa/yaminokage)
- **Upstream**: [`Ryosuke839/UnicodePad`](https://github.com/Ryosuke839/UnicodePad)

## Customizing Data & Fonts

- **Character Table**: Edit `app/src/main/assets/character_table.json` (or add `app/src/main/assets/character_table.csv` with `category,group,item` rows).
- **Font Variants (A–Z)**: Edit or replace `app/src/main/assets/font_variants.json`.
- **Bundled Fonts**: Drop `.ttf` or `.otf` font files into `app/src/main/assets/fonts/`.

## Building

Builds, lint checks, and unit tests run automatically via GitHub Actions (`.github/workflows/android.yml`) on push and pull requests.

To build locally with JDK 17 and the Android SDK:

```bash
./gradlew lintFdroidDebug testFdroidDebugUnitTest assembleFdroidDebug
```

## Credits & License

- Original **UnicodePad** created by [Ryosuke839](https://github.com/Ryosuke839/UnicodePad).
- Includes Unicode Character Database data (Unicode® Terms of Use) and Noto Color Emoji (`SIL Open Font License 1.1`).
- Licensed under the [Apache License, Version 2.0](LICENCE).
