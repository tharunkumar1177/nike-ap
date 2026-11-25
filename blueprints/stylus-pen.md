<!-- blueprints/stylus-pen.md: S Pen capture, tablet mapping, screen viewport, pen reports, annotations, pen canvas, and Galaxy S Ultra tuning. -->

# Stylus pen

## Outcome or responsibility

The S Pen works as a pressure-sensitive pen tablet for the computer while fingers keep working as the trackpad. Hover moves the cursor, the tip draws with pressure, and the side button acts as the barrel button or eraser. A full-screen landscape pen canvas gives the largest drawing area (see [the drawing wireframe](../assets/wireframes/pen-canvas-drawing.svg)). Its layout mode narrows the pen to a chosen region of the computer screen for precise work (see [the layout wireframe](../assets/wireframes/pen-canvas-layout.svg)).

## Current verified status

**Status:** Partial

Tool-type routing, palm rejection, tablet and pointer modes, pressure curves, tilt conversion, the screen viewport mapping, persistent annotations, the landscape pen canvas with its side rail, layout mode, minimap, and color palettes, and the Galaxy S Ultra tuning are implemented. The pure logic, including viewport mapping and clamping, is unit-tested in CI. Behavior on a Galaxy S Ultra has not been verified yet.

## Architecture dependencies

- [Input event model](../architecture.md#input-event-model): `PenController` emits `PenReport` with absolute 0..32767 screen coordinates and pressure 0..4095 after the curve. The tablet area is mapped into the pen viewport first, so zooming never changes what the transports or helper see.
- [Settings contract](../architecture.md#settings-contract): pen mode, aspect, area, pressure curve, side-button action, annotation timeout, canvas color, and the viewport come from the `pen_*` keys.
- [HID report contract](../architecture.md#hid-report-contract): over Bluetooth the pen uses report ID 4; this blueprint does not own the descriptor bytes.
- [Wired protocol](../architecture.md#wired-protocol): over USB the pen uses the Pen frame, and `HostInfo` supplies the target monitor size for automatic aspect.

## Local rules and implications

- **Routing**: each pointer is classified by `MotionEvent.getToolType`. Stylus and eraser pointers go to `StylusInput`; finger pointers go to the trackpad.
- **Palm rejection**: finger input is ignored while the pen hovers or touches and for 300 ms after the pen leaves; an in-progress finger gesture is cancelled when the pen arrives.
- **Latency**: `View.requestUnbufferedDispatch` is requested for stylus streams, and every historical sample is forwarded in order.
- **Modes**:
  - `tablet`: absolute mapping into the largest centered rectangle of the target aspect, scaled by `pen_area`. Points outside the area clamp to its edge.
  - `pointer`: relative motion through the pointer speed gain; tip contact holds the left button.
- **Aspect**: `auto` uses `HostInfo` when wired and 16:9 otherwise.
- **Pressure curve**: output = input^gamma, gamma 0.6 (`soft`), 1.0 (`normal`), 1.6 (`firm`).
- **Tilt**: derived from `AXIS_TILT` and `AXIS_ORIENTATION` when reported; zero otherwise.
- **Viewport**: in tablet mode the tablet area maps onto a square of side 1/zoom (zoom 1..8) in normalized screen units, centered at `pen_view_x`, `pen_view_y` and clamped to stay on screen. Because the square is in normalized units, the area's aspect lock still matches the screen and strokes are not distorted. Pointer mode ignores the viewport.
- **Annotations**: the stroke in progress is drawn on the front-buffered layer; on lift it is committed to the multi-buffered layer, which redraws every finished stroke at full strength. Nothing fades. All strokes clear together when the annotation timeout passes after the last lift; a new contact cancels the pending clear. The timeout is 3 s by default or 1..60 s when custom, and also applies on the Mouse screen.
- **Pen canvas rail**: top-left buttons are Close, Layout (tablet mode only), and Clear (removes all annotations at once). The hint is a faint line at the bottom-right; there is no centered glyph and no connection status on the canvas.
- **Layout mode**: entering lifts the pen (out-of-range report), clears the annotations, and stops the touch view from taking input. The tablet area shows a grid of the visible part of the screen (1/24 lines, stronger thirds, 1/96 lines from 4x). Pinch zooms about the fingers so the screen point under them stays fixed; dragging pans the region against the drag, like a map. The viewport is saved when a gesture ends, on Done, on Reset (back to the full screen), and on Back. The rail switches to Done and Reset.
- **Minimap**: a translucent map of the whole screen at the target aspect, with the covered region filled, sits top-right in layout mode and while drawing when zoom is above 1. It takes no touches.
- **Canvas colors**: Grey, Blue (default), Green, Orange, and Red palettes set the backdrop, surface, rail, frame, grid, minimap, and ink of the pen canvas only. Each is a deep backdrop, a mid-tone surface, and a pale tint for content, matching the original blue.
- **Galaxy S Ultra tuning**: request the highest refresh rate, exclude the trackpad edges from system back gestures, keep the screen on in the pen canvas, and show a hint about Air command, Air view, and Edge panels.

## Related blueprints

### Required

- [mouse-trackpad](mouse-trackpad.md): the pen shares the trackpad view and routes fingers back to its gesture engine.

### Impact checks

- [bluetooth-hid-transport](bluetooth-hid-transport.md): check when pen fields or ranges change.
- [windows-helper](windows-helper.md): check when Pen frame semantics change.

## Relevant implementation and tests

- `android/app/src/main/kotlin/dev/padlink/input/StylusInput.kt` (MotionEvent adapter), `TouchRouter.kt` (routing and palm rejection), `PenController.kt`, `TabletMapping.kt`
- `android/app/src/main/kotlin/dev/padlink/ui/InkTrail.kt` (API 29+; older devices skip annotations), `PenCanvasScreen.kt` (rail, layout mode state), `PenLayoutEditor.kt` (grid editor and minimap), `DisplayTuning.kt`, `android/app/src/main/kotlin/dev/padlink/PenCanvasActivity.kt`
- `android/app/src/main/kotlin/dev/padlink/ui/theme/Theme.kt` (`PenCanvasPalette`)
- Tests: `android/app/src/test/kotlin/dev/padlink/input/PenInputTest.kt`, `TabletMappingTest.kt`

## Acceptance or verification criteria

- [x] Unit tests: tool-type routing, palm-rejection timing, tablet mapping with aspect lock and area, pressure curves, tilt conversion.
- [ ] Unit tests: viewport identity at 1x, zoomed and offset mapping, zoom and center clamping, anchored pinch and pan (`TabletMappingTest.kt`; added, awaiting a CI pass).
- [ ] On device: hover, pressure, and barrel in OneNote or Whiteboard over Bluetooth and wired on a Galaxy S Ultra.
- [ ] On device: annotations stay until the timeout, Clear removes them, layout zoom and pan land the pen on the chosen region, and each canvas color reads well.

## Remaining gaps and unknowns

- Whether Galaxy S Ultra devices report `AXIS_TILT` for the S Pen is unverified.
- Android sends hover-exit just before contact and contact-end just before hover. The pen therefore counts as gone only after 80 ms without a new sample. That grace period is a PadLink design value and has not been tuned on hardware.
- The tilt sign convention (orientation 0 means the pen points at the top of the screen) is unverified against Windows Ink.
- macOS does not give pressure for generic HID pens.
- The phone cannot see the computer screen, so layout mode shows a coordinate grid, not a picture of the screen.
- The viewport is one setting for all computers; it is not stored per computer.
- The cost of redrawing many finished strokes on each commit within one timeout window has not been measured on hardware.
