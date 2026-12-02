# Architecture

The desktop UI is split by responsibility:

- `App.kt` coordinates playback state, playlists, and drag-and-drop actions.
- `AppContent.kt` renders the player, playlist tabs, and track list.
- `media` contains dropped-media parsing.
- `playback` contains playback modes.
- `tray` contains tray controllers and icon preparation.
- `theme` contains theme configuration and platform-specific system-theme detection.
- `tabs/ApplicationConfigLoader.kt` loads embedded and external configuration.
