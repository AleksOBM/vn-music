# Application and tab movement parameters

The application behavior is configured through `application.yaml` placed next to the JAR.
When the file is absent or invalid, the embedded `application-defaults.yaml` is used.
Theme is selected with `theme: light`, `theme: dark`, `theme: system`, `theme: blue`,
`theme: sepia`, `theme: dracula`, `theme: nord`, or `theme: amoled`.
Diagnostic tab movement logging is controlled with `logging.tabMovement`; set it to `false` for
production builds or leave it enabled while investigating drag behavior.
The following table documents every supported YAML parameter and its default value:

| YAML parameter | Default | Purpose |
|---|---:|---|
| `theme` | `system` | Color theme: `light`, `dark`, `system`, `blue`, `sepia`, `dracula`, `nord`, or `amoled`. |
| `logging.tabMovement` | `true` | Writes tab movement diagnostics to `~/VN Music/tab-movement.log`. |
| `tabs.allowMoveLeft` | `true` | Allows preview reordering toward the left when enabled. |
| `tabs.allowMoveRight` | `true` | Allows preview reordering toward the right when enabled. |
| `tabs.maxTabWidthDp` | `280 dp` | Maximum width of a tab before its title is shortened. |
| `tabs.leftCompensationPx` | `0 px` | Direction-specific scroll compensation when moving left. |
| `tabs.rightCompensationPx` | `0 px` | Direction-specific scroll compensation when moving right. |
| `tabs.autoScrollEdgePx` | `48 px` | Distance from the window edge that activates edge scrolling. |
| `tabs.autoScrollHiddenThreshold` | `0.3` (30%) | Minimum portion of the adjacent tab hidden beyond the window before edge scrolling starts. |
| `tabs.reorderOverlapPx` | `10 px` | Concrete overlap with the neighboring tab required before preview moves. |
| `tabs.reorderPause` | `1080 ms` | Pause between preview steps and edge-scroll ticks. |
| `tabs.placementAnimationDurationMillis` | `600 ms` | Duration of the animation when neighboring tabs change positions. |
| `tabs.scrollWheelStepPx` | `50 px` | Distance scrolled by one mouse-wheel event over the tab row. |

Example external configuration:

```yaml
theme: system
logging:
  tabMovement: false
tabs:
  allowMoveLeft: true
  allowMoveRight: true
  maxTabWidthDp: 280
  leftCompensationPx: 0
  rightCompensationPx: 0
  autoScrollEdgePx: 48
  autoScrollHiddenThreshold: 0.3
  reorderOverlapPx: 10
  placementAnimationDurationMillis: 600
  reorderPause: 1080
  scrollWheelStepPx: 50
```

Crossing a threshold updates a visual preview only; the actual `onTabMoved` callback runs when the
mouse button is released. Edge scrolling keeps the preview position visible. The dragged tab
receives a dynamic horizontal offset so its center follows the mouse pointer while the preview
order changes. Preview scrolling starts immediately after a reorder decision, so the dragged tab
does not wait for the neighboring placement animation before its new position is revealed. Its
`zIndex` is raised during dragging so it stays above neighboring tabs.
The dragged item itself is not placement-animated, preventing its cursor-following offset from
fighting the neighbor animation. The directly displaced neighbor is also placed immediately in
its new slot, so a short drag/release cycle cannot leave it visually at the old position.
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
placement animation. The dragged tab remains above a displaced neighbor while their bounds
overlap.
Boundary reveal behavior is also directional: the left boundary avoids a competing scroll during
the first preview step, while the right boundary keeps its existing reveal animation. If the left
neighbor is visible, the strategy applies the new order without a competing boundary scroll, so
the neighbor moves to the right instead of making the rest of the row shift left first. If the
left neighbor is completely hidden, the same post-layout correction is used because its geometric
overlap cannot be measured. When the dragged tab becomes the first item and boundary reveal is
enabled, it starts at offset `0` so the dragged tab remains attached to the cursor.
Displaced tabs retain the configured placement animation, while stationary tabs are placed
immediately during an active preview. This prevents a narrow viewport's anchor correction from
animating an otherwise unchanged tab and making it jump. For the visible left-boundary neighbor,
scroll correction starts after that placement animation completes, preventing two simultaneous
movements from causing a jump. A completely hidden neighbor uses immediate post-layout correction.
Drag records also include the dragged layout center and calculated visual offset from the cursor.
After each preview step, a post-layout visibility check prevents the dragged tab from leaving the
viewport during a scroll.
When a visible left neighbor exceeds `autoScrollHiddenThreshold`, it also triggers preview/reveal
even if the cursor itself has not reached the edge zone.
If that neighbor is clipped but does not yet overlap the dragged tab, it is revealed first;
preview reorder waits until an actual overlap is detected, avoiding an abrupt early swap.
During preview scrolling, the displaced tab is tracked by its stable key rather than its changing
list index, so the scroll does not accidentally move the dragged tab after the order changes.
After preview reorders that require it, the list's automatic anchor shift is compensated on the next
layout frame so the dragged tab remains in the insertion slot while edge scrolling continues.
When the neighboring target is already clipped, the dragged-tab anchor is clamped to the visible
viewport before delayed edge scrolling starts, so releasing quickly cannot leave the dragged tab
outside the viewport.
Edge-scroll animation is limited by the latest measured dragged-tab speed; long scroll distances
therefore take longer instead of moving the row faster than the pointer.
Anchor corrections use the same frame-limited scrolling instead of applying a single large pixel
delta, preventing visible jumps after a hidden target is recovered.
For a visible left-boundary preview, the first slot is requested at offset `0` before the preview
order changes, then the dragged tab is corrected back to that slot after layout; this prevents a
partially hidden target from pushing the dragged tab outside the layout, especially when the
viewport is narrow.

## Diagnostics

Tab dragging diagnostics are appended to `~/VN Music/tab-movement.log`. The log contains the
current application window size in dp and px as `WINDOW` records, including detected resizes,
active movement settings, cursor coordinates, dragged-tab position, viewport bounds, visible tab
positions, neighboring-tab geometry, and preview decisions for each drag. Scroll corrections are
logged as `SCROLL` records with their phase, target position, pixel delta, elapsed time, speed,
easing progress, and sampled viewport positions. Frame samples are rate-limited so diagnostics do
not significantly alter drag timing. Ordinary middle-of-list auto-scroll and visibility recovery
use the same post-layout animated correction as boundary movement; their log records identify the
reason as `auto-scroll` or `ensure-visible`. If a target is outside the viewport, recovery now reveals it in small frame-sized scroll steps
instead of falling back to an abrupt system scroll. When the missing target is the dragged tab,
its stable key is recovered in speed-limited frame-sized steps so it cannot jump while recovery is
running; recovery follows the active drag direction even when the item index matches the first
visible index.
The `preview-anchor-request` phase identifies the anchor preservation paired with a visible
left-boundary reorder; `preview-correction` remains the post-layout fallback.
Possible cursor detachment is recorded as `ATTACHMENT` with `layout-missing` or `offset-jump`
phases, including the cursor position, layout center, visual offset, rendered center, layout and
rendered bounds, viewport clipping on each side, scroll-job state, and preview state.
Preview-anchor recovery runs at the `PlaylistTabs` level rather than inside the dragged item's
`pointerInput`, so it is not cancelled when `LazyRow` temporarily disposes that item after a
preview reorder. If the dragged item is already missing from the viewport, this emergency recovery
restores its composition with frame-limited scrolling; animated scrolling is still used for
ordinary corrections.
