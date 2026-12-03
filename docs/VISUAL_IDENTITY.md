# Schizo visual identity

The default ClickGUI is the original Mio-style floating category layout, refined with animated controls and the fixed **Zio Red** palette. The seven columns are Combat, Misc, Render, Movement, Player, Exploit and Client; HUD editing is separate. The mini-game panel and Games setting have been removed from the current development candidate. Old Games settings are ignored.

## ClickGUI panel style

The UI module's **Style** setting controls density and header treatment. **Slim** is the constructor default; Plain and Schizo remain selectable. Existing saved styles are not replaced solely because the color default changes. Style and palette are separate settings.

## Default palette

In the **UI** module, choose **Palette > Zio Red** to restore the reference colors. The following values are RGBA (0–255), not opaque RGB approximations.

| Setting | RGBA |
| --- | --- |
| Accent (`Color`) | 138, 0, 0, 130 |
| Panel background (`BgColor`) | 12, 12, 12, 180 |
| Button (`BgButton`) | 255, 0, 0, 255 |
| Enabled background (`BgEnabled`) | 93, 0, 0, 90 |
| Overlay tint (`Tint`) | 0, 0, 0, 122 |
| Gradient (`GradientColor`) | 128, 0, 0, 87 |
| Text (`TextColor`) | 159, 0, 0, 255 |
| Enabled text (`EnabledColor`) | 126, 0, 0, 255 |

Explicit selection of Zio Red replaces rainbow and synced modes on these eight UI colors with fixed values. Named palette application also updates notification watermark/bracket stored accent colors; notification settings remain separately configurable. The six surface/accent colors are the palette record; text and enabled text are separate settings.

Other available choices are Mio and Schizo (violet), Midnight (blue), Frost (cyan), Amethyst (plum), and Custom. Changing an individual surface/accent palette color marks the palette Custom. Choosing a named preset is an intentional action, not a requirement to use that theme.

## Existing configurations

- A complete, exact, fixed stock legacy purple Mio/Schizo palette without a saved `uiPaletteRevision` marker upgrades once to Zio Red. Modern deliberate purple choices with the marker are not migrated by that rule.
- Partial, custom and dynamic legacy colors are not forced through the stock-purple migration. A mismatched historical named red palette is preserved as Custom rather than overwritten with the current violet named preset.
- The separate historical green Schizo migration remains in place.
- UI colors and selection are saved in the normal module configuration. HUD layout files do not contain theme colors.

Back up the existing configuration before testing migration. Verify the actual loaded colors and modes, not just the displayed palette name, and restart to verify persistence.

## Loading screen

The loading overlay uses a black background, the supplied red raster emblem and a pink progress bar (`#FF66C4`). This is independent of the ClickGUI palette. Other emblem call sites may use the supplied purple raster; this document does not authorize changing them.

## Acceptance

Check the seven floating category columns, scale, scroll, expansion, search and input at representative window sizes. Verify both clean startup and migration of a backed-up configuration. Use the exact candidate JAR and record its commit/checksum with screenshots. Automated tests complement but do not replace hands-on acceptance. See [release checklist](RELEASE_CHECKLIST.md).
