# Theme configuration

The native Windows and Linux installers include `resources/application.yaml` in the application
directory with the default `dark` theme. To change it after installation, edit that file. When
running a standalone JAR, `application.yaml` can instead be placed next to the JAR. If neither
file exists, or a file is invalid, the embedded `application-defaults.yaml` is used.

Set `theme` to one of the supported values:

```yaml
theme: system
```

Supported values are `light`, `dark`, `system`, `blue`, `sepia`, `dracula`, `nord`, and `amoled`.
The theme is represented by `ThemeConfig` in the `io.github.aleksobm.vnmusic.theme` package.
