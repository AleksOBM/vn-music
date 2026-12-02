# Theme configuration

The application theme is configured through `application.yaml` placed next to the JAR.
When the file is absent or invalid, the embedded `application-defaults.yaml` is used.

Set `theme` to one of the supported values:

```yaml
theme: system
```

Supported values are `light`, `dark`, `system`, `blue`, `sepia`, `dracula`, `nord`, and `amoled`.
The theme is represented by `ThemeConfig` in the `io.github.aleksobm.vnmusic.theme` package.
