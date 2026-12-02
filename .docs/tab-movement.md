# Application and tab movement parameters

The application behavior is configured through `application.yaml` placed next to the JAR.
When the file is absent or invalid, the embedded `application-defaults.yaml` is used.
Theme is selected with `theme: light`, `theme: dark`, or `theme: system`.
The following table documents every supported YAML parameter and its default value:

| YAML parameter | Default | Purpose |
|---|---:|---|
| `theme` | `system` | Color theme: `light`, `dark`, or `system` according to the operating system. |
| `tabs.allowMoveLeft` | `true` | Allows preview reordering toward the left when enabled. |
| `tabs.allowMoveRight` | `true` | Allows preview reordering toward the right when enabled. |
| `tabs.maxTabWidthDp` | `280 dp` | Maximum width of a tab before its title is shortened. |
| `tabs.leftCompensationPx` | `0 px` | Direction-specific scroll compensation when moving left. |
| `tabs.rightCompensationPx` | `0 px` | Direction-specific scroll compensation when moving right. |
| `tabs.autoScrollEdgePx` | `48 px` | Distance from the window edge that activates edge scrolling. |
| `tabs.autoScrollHiddenThreshold` | `0.3` (30%) | Minimum portion of the adjacent tab hidden beyond the window before edge scrolling starts. |
| `tabs.reorderOverlapThreshold` | `0.1` (10%) | Portion of the neighboring tab that must overlap the dragged tab before preview moves. |
| `tabs.reorderPause` | `1080 ms` | Pause between preview steps and edge-scroll ticks. |
| `tabs.placementAnimationDurationMillis` | `600 ms` | Duration of the animation when neighboring tabs change positions. |
| `tabs.scrollWheelStepPx` | `50 px` | Distance scrolled by one mouse-wheel event over the tab row. |

Example external configuration:

```yaml
theme: system
tabs:
  allowMoveLeft: true
  allowMoveRight: true
  maxTabWidthDp: 280
  leftCompensationPx: 0
  rightCompensationPx: 0
  autoScrollEdgePx: 48
  autoScrollHiddenThreshold: 0.3
  reorderOverlapThreshold: 0.1
  placementAnimationDurationMillis: 600
  reorderPause: 1080
  scrollWheelStepPx: 50
```

Crossing a threshold updates a visual preview only; the actual `onTabMoved` callback runs when the
mouse button is released. Edge scrolling keeps the preview position visible. The dragged tab
receives a dynamic horizontal offset so its center follows the mouse pointer while the preview
order changes. Its `zIndex` is raised during dragging so it stays above neighboring tabs.
The dragged item itself is not placement-animated, preventing its cursor-following offset from
fighting the neighbor animation.
On a narrow window, edge scrolling and this preview animation work together. After a preview step
at the window edge, the next step requires one additional edge-scroll tick, so only one newly
revealed neighboring tab can be crossed at a time. When a hidden neighbor causes a preview step,
one edge-scroll tick is performed immediately to keep the preview visible under the cursor.
If the next neighbor is completely outside the viewport, the list smoothly scrolls to that index
in either direction. Preview movement is clamped to the first and last tab: once the dragged tab
reaches a boundary, it cannot move beyond it, and that boundary is smoothly brought into view.
When a preview step reveals a hidden neighboring tab, the scroll offset uses the dragged tab width
to keep the insertion slot visible without moving the list during ordinary preview transitions.
Direction-specific insertion compensation and dragged-tab layering are provided by
`TabMovementStrategy`, allowing left and right movement to use different visual behavior.
The strategy also controls the z-order of the displaced neighbor during each directional
placement animation.
Boundary reveal behavior is also directional: the left boundary avoids a competing scroll during
the first preview step, while the right boundary keeps its existing reveal animation. If the left
neighbor is completely hidden, the strategy previews the insertion before revealing it, so the
hidden tab is displaced to the right. After the placement animation, the row is smoothly scrolled
so the freed insertion slot is visible.
