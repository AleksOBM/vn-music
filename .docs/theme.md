# Theme configuration

The native Windows and Linux installers include `application.yaml` next to the application JAR
with the default `dark` theme. To change it after installation, edit that file in the installed
application directory. If the file does not exist, create it manually; otherwise the embedded
`application-defaults.yaml` with default settings is used. Invalid files also fall back to the
embedded defaults.

Set `theme` to one of the supported values:

```yaml
theme: system
```

Supported values are `light`, `dark`, `system`, `blue`, `sepia`, `dracula`, `nord`, and `amoled`.
The theme is represented by `ThemeConfig` in the `io.github.aleksobm.vnmusic.theme` package.
