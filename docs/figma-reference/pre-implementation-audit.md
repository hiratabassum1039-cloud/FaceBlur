# Pre-implementation audit

## Evidence and mapping

The screen documents preserve Figma layer text and geometry. The exported assets are individual images and vector groups, not proof of navigation. The graph and Kotlin sources establish declared and implemented destinations separately. No prototype connections were returned in the earlier page lookup.

| Figma nodes | UI evidence | Android mapping |
|---|---|---|
| 1:73, 1:183 | Home, import and quick actions | FirstFragment, implemented |
| 1:357, 1:513 | Settings, Preferences, Privacy & Security, Support, Language, App Theme; Unlock Premium or Manage Plan | Bottom-navigation SettingsFragment, declared and missing |
| 1:669 | Premium plans and purchase controls | PremiumFragment, declared and missing |
| 1:759, 1:803, 1:945 | Photo scanning progress, video analysis, no-face error | DetectionFragment states, declared and missing |
| 1:990, 1:1101 | Detected face selection, photo previews or video scene counts | ManualSelectFragment selection states, declared and missing |
| 1:1929 | Manual Selection with brush size and clear controls | Manual drawing mode, proposed within ManualSelectFragment |
| 1:1237, 1:1442, 1:1647 | Gaussian, mosaic and colour editor controls | BlurOptionFragment states, declared and missing |
| 1:2043, 1:2160, 1:2277, 1:2421 | Image blur effects and background blur controls | BlurOptionFragment modes, declared and missing |
| 1:1841 | Video export settings and exporting progress | Video export flow, proposed state or separate progress destination |
| 1:879 | Completed blurred video, gallery and sharing actions | ExportResultFragment, declared and missing |
| 3:214 | Image format selection and Save Photo | Proposed sheet on the image editor |
| 1:2492, 1:2616, 1:2724, 1:2865, 1:3002 | Recents list, search, actions, filters and delete confirmation | RecentsFragment, implemented with partial behavior |

The Settings frames contain app-wide preferences, support and subscription controls. Their Figma layer names include Image Settings, but the visible content matches the bottom-navigation tab and the existing `fragment_settings.xml`. The Settings-named editor frames instead contain selected faces and blur controls.

## Proposed behavior

These are recommendations for approval. The Figma evidence does not establish these transitions.

- Recents row tap opens a read-only preview for the saved image or video. Reuse a result preview in a viewing mode if practical. It should avoid exporting again or adding a duplicate recent item. Back returns to Recents with its search and filter retained. Handle unavailable media with a message and a way back. Existing Recents Kotlin already attempts navigation to ExportResultFragment on a row tap or View, but that class is missing. Its `filePath` may be a MediaStore content URI, as written by MediaExportHelper.
- Keep manual drawing as a mode within ManualSelectFragment initially. The selection frames choose detected faces, while 1:1929 adds brush controls for marking regions. Sharing selection data and the Continue to Blur destination reduces duplicated state. A separate Fragment remains an option if independent back-stack behavior or lifecycle needs emerge.
- After Save Photo on the image export sheet, save and register the image, then show a confirmation with preview and sharing options using an image mode of ExportResultFragment. Back to Home returns to Home. The existing video result provides a possible pattern, and `saveAndRegisterImage` supports saving and history registration. No image result frame or transition is verified. Decide whether a confirmation preview or a return to the editor is preferred.

## Proposed navigation flow

Home → media picker → detection progress → detected-face selection or no-face error → blur editor → image export sheet → save and register → image result preview.

Manual drawing is a mode of selection before the blur editor. For video, the proposed path from the editor continues through video export settings and progress to the video result. Recents row tap opens the saved-media preview and Back returns to Recents. Bottom navigation connects Home, Recents and app Settings.

## Graph comparison

`MainActivity` connects the bottom navigation to the NavController. The graph declares eight destinations. `FirstFragment` and `RecentsFragment` exist. `SecondFragment` is a template class outside the graph. The following six declared classes are missing:

- `ui.SettingsFragment`
- `ui.PremiumFragment`
- `ui.DetectionFragment`
- `ui.ManualSelectFragment`
- `ui.BlurOptionFragment`
- `ui.ExportResultFragment`

The graph already links detection to selection or blur options, selection to blur options, and blur options to result. It has no export progress destination or image export sheet. Those can be states or a dialog as proposed. Existing Home and Recents code attempts to open the result; Home also references a nonexistent `uriString` and mismatched adapter API. These source issues remain for implementation work.

## Decisions for approval

- Recents row tap opens a read-only saved-media preview, with Back returning to the filtered list.
- Manual drawing remains a mode of ManualSelectFragment.
- Image save opens an image result preview after successful registration, with a defined failure message on save failure.
