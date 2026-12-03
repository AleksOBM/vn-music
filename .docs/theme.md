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

## Theme previews

| Theme | Screenshot |
|---|---|
| Light | <img alt="VN Music in light theme" height="400" src="../.img/screen-light.png"/> |
| Dark | <img alt="VN Music in dark theme" height="400" src="../.img/screen-dark.png"/> |
| Blue | <img alt="VN Music in blue theme" height="400" src="../.img/screen-blue.png"/> |
| Sepia | <img alt="VN Music in sepia theme" height="400" src="../.img/screen-sepia.png"/> |
| Dracula | <img alt="VN Music in Dracula theme" height="400" src="../.img/screen_dracula.png"/> |
| Nord | <img alt="VN Music in Nord theme" height="400" src="../.img/screen-nord.png"/> |
| AMOLED | <img alt="VN Music in AMOLED theme" height="400" src="../.img/screen-amoled.png"/> |
