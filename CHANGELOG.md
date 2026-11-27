# Changelog

All notable changes to this project are documented here. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

## [0.1.0] - 2026-11-27

First tracked version.

### Added
- Home screen with pages, dock, home folders and widgets.
- App drawer with drawer folders, free ordering, search (top or bottom) and Organize mode with undo.
- Frosted long-press menu with the app's own shortcuts.
- Per-folder A-Z / manual order, grid and icon-size settings, light and dark themes.

### Known issues
- Back handling uses `onBackPressed()`; migrate to `OnBackInvokedCallback` before raising `targetSdk` to 36.
- The rename keyboard can cover a folder card anchored low on the screen.
- Light mode still uses the dark system theme for ripples and dialog chrome.
