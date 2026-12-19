# Spec Delta

## MODIFIED Requirements

### Requirement: Adaptive and monochrome Coinleaf launcher icon
The app SHALL provide an adaptive launcher icon (`mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`) featuring the **Minimalist Wallet Leaf** emblem (overlapping rounded card leaf layers with a gold coin entry slot on a deep teal background `#064E3B`) within the adaptive safe zone, plus a clean single-color monochrome silhouette (`ic_launcher_monochrome.xml`) for Android 13+ themed icons.

#### Scenario: Rendering standard and themed Coinleaf launcher icons
- **GIVEN** the updated APK is installed on Android 13+ (API 33+)
- **WHEN** the launcher renders both standard adaptive shapes (circle, squircle, rounded square) and Material You themed icon mode
- **THEN** the **Minimalist Wallet Leaf** mark stays cleanly centered inside the `66dp` safe zone of the `108dp` viewport without clipping in `ic_launcher_foreground.xml`, and `ic_launcher_monochrome.xml` renders a crisp single-color silhouette with zero multi-color artifacts
