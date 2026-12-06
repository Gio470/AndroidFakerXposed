<p align="center">
  <img src=".github/icon.svg" width="128" alt="AndroidFakerXposed icon">
</p>

<h1 align="center">AndroidFakerXposed</h1>

<p align="center">An LSPosed module that gives each app you choose its own fake device identity.</p>

<p align="center">
  <img src=".github/screenshots.png" alt="The Apps list, an app's fake IDs, Settings and Logs">
</p>

## Features

- A separate fake identity per app: IMEIs, Android ID, advertising ID, SIM and carrier details, Wi-Fi and Bluetooth addresses, and Build fields
- Device and carrier presets, with every field switchable on or off
- Randomize IDs for all enabled apps at once
- Fast Reboot closes the enabled apps so they load their new IDs
- A log of changes, Fast Reboot results and LSPosed errors
- Dynamic or custom colours, a liquid-glass navigation bar, animated backgrounds, interface sounds and vibration

## Requirements

- Android 9 or newer
- LSPosed (API 93 or newer)
- Root, for Fast Reboot

## Installation

1. Download the APK from the latest [Actions](https://github.com/Gio470/AndroidFakerXposed/actions) run and install it.
2. In LSPosed, enable AndroidFakerXposed and add both the module itself and your target apps to its scope.
3. Open the app, turn on the apps you want to fake, then use Fast Reboot or restart them.

## Limitations

- Only Java APIs inside the target app are faked. Native code, hardware attestation and server-side checks still see the real device.
- Apps in the module's scope can read the fake IDs of every enabled app.
- Don't combine it with another identity module on the same app.

## Credits

- [Redmagic Tools](https://github.com/Gio470/Redmagic10Pro-tools-Evolution-X-): design, glass bars, sounds and settings
- [Morphe Manager](https://github.com/MorpheApp/morphe-manager): background animations and the drawer
- [NPatch](https://github.com/7723mod/NPatch): floating glass bar
- Bus-tracker: docked bar
- [Essentials](https://github.com/sameerasw/essentials): edge blur and back bar
- [YukiSU](https://github.com/Rouyashiki/YukiSU): motion presets
- [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) by Kyant: blur and refraction
- [Font Awesome Free](https://github.com/FortAwesome/Font-Awesome): icons

## Licence

[GPL-3.0](LICENSE). Code taken from other projects keeps its original notices.
