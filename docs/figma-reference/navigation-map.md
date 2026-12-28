# Navigation map

Mappings are inferred from screen controls and existing Android navigation. Prototype connections were not independently verified.

- [Home Screen/empty state](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-73) (`1:73`) → Home / FirstFragment (empty)
- [Home Screen](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-183) (`1:183`) → Home / FirstFragment (populated)
- [App Settings](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-357) (`1:357`) → SettingsFragment
- [App Settings — Premium Purchased](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-513) (`1:513`) → SettingsFragment, premium state
- [Premium](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-669) (`1:669`) → Premium / PremiumFragment
- [Photo Detection Progress](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-759) (`1:759`) → DetectionFragment, progress state
- [Video](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-803) (`1:803`) → Video analysis / DetectionFragment video state
- [Video Export Result](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-879) (`1:879`) → ExportResultFragment, video result state
- [Error](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-945) (`1:945`) → Detection error / DetectionFragment error state
- [Manual Selection — Image](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-990) (`1:990`) → ManualSelectFragment, image selection state
- [Manual Selection — Video](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-1101) (`1:1101`) → ManualSelectFragment, video selection state
- [Blur Editor — Gaussian](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-1237) (`1:1237`) → BlurOptionFragment, editor state
- [Blur Editor — Mosaic](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-1442) (`1:1442`) → BlurOptionFragment, editor state
- [Blur Editor — Colour](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-1647) (`1:1647`) → BlurOptionFragment, editor state
- [Video Export Settings and Progress](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-1841) (`1:1841`) → Export progress state, destination undecided
- [Manual Editor](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-1929) (`1:1929`) → ManualSelectFragment, manual drawing mode
- [Blur effects](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-2043) (`1:2043`) → Blur effects / BlurOptionFragment
- [Blur effects](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-2160) (`1:2160`) → Blur effects alternate / BlurOptionFragment
- [Blur effects](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-2277) (`1:2277`) → Blur effects alternate / BlurOptionFragment
- [Background Blur](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-2421) (`1:2421`) → Background blur / BlurOptionFragment background mode
- [Recents](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-2492) (`1:2492`) → History / RecentsFragment
- [Recents-Search](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-2616) (`1:2616`) → History search / RecentsFragment
- [Recents-Delete](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-2724) (`1:2724`) → History item actions / RecentsFragment
- [Recents-Filters](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-2865) (`1:2865`) → History filters / RecentsFragment
- [Recents](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=1-3002) (`1:3002`) → History delete confirmation / RecentsFragment
- [Image Export Sheet](https://www.figma.com/design/o1KbPSvxb2nmXTLXeH6TRW/Face-Blur-App?node-id=3-214) (`3:214`) → Image export dialog or sheet, destination undecided

## Relationships and limits

- Bottom navigation includes Home, Recents and app Settings. Frames 1:357 and 1:513 show app preferences and premium status. Frames 1:1237, 1:1442 and 1:1647 show blur editor settings.
- Photo detection progress 1:759 displays 67% and scanning text. A completed detection screen is not established by this frame.
- Manual Selection 1:990 and 1:1101 select detected photo and video faces respectively. Manual Editor 1:1929 provides brush controls for manually marking regions. The designs do not establish whether this requires a separate Android destination.
- Video export configuration and progress appear in 1:1841. Export & Process precedes processing, followed by the completed video result 1:879. Image Export Sheet 3:214 offers format selection and Save Photo before saving an image. A corresponding image result or progress route is not established.
- Recents shows media rows and item actions including Download, Share and Delete. The design does not establish what tapping a row does. This interaction remains unresolved.
See [screen interactions](interactions.md) for control-level mapping. Figma returned no prototype connections for the page. The Settings frames 1:357 and 1:513 show app preferences and premium status despite their Image Settings layer names.



See [pre-implementation audit](pre-implementation-audit.md) for proposed routing, reasoning, missing classes and approval decisions. Proposed transitions are not verified Figma connections.

