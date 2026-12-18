# Brand theme and launcher icon

WHAT: Fixed brand color schemes (light and dark), bundled typography and
rounded shapes applied on every Android version, plus the adaptive launcher
icon including its monochrome themed layer.
HOW: `EnglishTutorTheme` selects the light or dark brand `ColorScheme` by the
system dark-theme setting and applies the brand `Typography` and `Shapes` to
Material 3. No dynamic (wallpaper) color API is used. Text uses the bundled
Plus Jakarta Sans variable font with explicit per-weight variation settings.

## Scope

In scope: `Theme.kt` color schemes, typography and shapes as applied by the
shell, the launcher icon drawables and adaptive-icon presets, and their
manifest references.

Out of scope (brand graphics owned by other modules): lesson-card tiles and
category tints, the conversation voice orb and message bubbles, and the
level-check result CEFR scale and tinted cards. Their behavior is specified by
the owning modules; this file only fixes the shared palette, font and shapes
they draw with.

## Requirements

### [X] Fixed brand palette in light and dark, no dynamic color

Light scheme: primary `#0B6E66`, secondary `#4B5BB8`, tertiary `#A8503A`,
background and surface `#F6F9F8`, with matching on-color, container,
surface-variant, outline and surface-container tokens. Dark scheme: primary
`#7DD8CC`, secondary `#BBC3FF`, tertiary `#FFB59F`, background and surface
`#0F1514`, with its matching token set. The scheme follows only the system
light/dark setting; the same brand scheme applies on every Android version and
no dynamic color source is consulted.

Rationale: wallpaper-derived colors are often muted and differ per device,
which conflicted with the wanted colorful, distinctive look, identical across
phones and screenshots.

Sources: app/src/main/java/com/flux/englishtutor/ui/theme/Theme.kt (LightColors, DarkColors, EnglishTutorTheme)

### [X] Plus Jakarta Sans for all text styles, explicit weight-axis values

All Material 3 text styles use the bundled variable font family, restricted to
weights 400 (Normal), 500 (Medium), 600 (SemiBold) and 700 (Bold), each
declared with an explicit `FontVariation.weight` matching its `FontWeight` so
the variable font does not fall back to its default weight. Display, headline
and large-title styles are SemiBold; the remaining styles keep the default
weight with the brand family at Material default sizes. The font file is
bundled in resources with its SIL OFL license text in assets.

Sources: app/src/main/java/com/flux/englishtutor/ui/theme/Theme.kt (PlusJakartaSans, AppTypography), app/src/main/res/font/plus_jakarta_sans.ttf, app/src/main/assets/licenses/plus_jakarta_sans_OFL.txt

### [X] Rounded brand shapes

Shape tokens are extraSmall 8dp, small 12dp, medium 20dp, large 28dp and
extraLarge 32dp, all fully rounded corners, applied through MaterialTheme
shapes on every screen.

Sources: app/src/main/java/com/flux/englishtutor/ui/theme/Theme.kt (AppShapes)

### [X] Adaptive launcher icon with monochrome themed layer

Both launcher presets (regular and round) are adaptive icons composed of the
same three layers: a teal-to-indigo linear-gradient background
(`#00A896` to `#3F51B5`, diagonal), a foreground white speech bubble with teal
(`#00897B`) sound-wave bars stroked with round caps, and a monochrome layer
repeating the bubble outline and bars in black for themed icons. The manifest
references these presets as the application icon and round icon.

Sources: app/src/main/res/drawable/ic_launcher_background.xml, app/src/main/res/drawable/ic_launcher_foreground.xml, app/src/main/res/drawable/ic_launcher_monochrome.xml, app/src/main/res/mipmap-anydpi/ic_launcher.xml, app/src/main/res/mipmap-anydpi/ic_launcher_round.xml, app/src/main/AndroidManifest.xml
