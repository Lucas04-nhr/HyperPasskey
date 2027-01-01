# Changelog

The release workflow publishes the section of the tagged version as the release notes.

## 2.0.1

- On the About page, Open source licenses now comes before Legal and privacy.
- Shortened some texts, such as the dialog for withdrawing your agreement.
- The copyright notice on the About page now shows only the current year, based on the device’s date.
- Local builds now use the `-debug` suffix. You can update to a published build with the same build number.
- The About page now shows only the maintainer’s GitHub profile and avatar.

## 2.0.0

- The app is now called Hyper Passkey and has a new interface built with Miuix, with a floating bottom bar, dynamic colors and dark mode.
- The app and its passwords shortcut have new layered icons that follow the system's dynamic colors, dark mode and themed icons. The About page shows the new app icon too.
- Added Simplified Chinese, Traditional Chinese, Japanese and English. The language can be changed under Personalization.
- An update that only changes the app itself no longer needs a restart. The home page shows whether the running system hooks belong to the installed version and offers a soft reboot only when they do not. Updating from an older version to this one still needs one restart.
- Added update checks with a stable and a nightly channel. The app can download an update, check the file and open the installer.
- The module scope now only offers the system framework, Settings, Security and Scanner, so that other apps cannot be selected by mistake. Each of the four can still be turned on or off.
- The settings are now grouped into pages for features, system, personalization and status. The system status moved there from the home page.
- Added first-run pages with a legal and privacy statement. The app asks for your agreement once, also after an update to this version, and does not go online before. On the About page you can read the statement again or withdraw your agreement, which turns all features off.
- Added a launch screen with an animated app icon. It also plays after changing the language and at the end of the first-run pages.
- A message now confirms that the passwords shortcut was added to the home screen.
- Added a troubleshooting page, which checks the module step by step and lists hooks that failed. Tap the status card on the home page seven times to open it.
- The module logs can be exported to the Download folder from the troubleshooting page, or with seven taps on the app icon on the About page.
- Added Texture Set, which adjusts the background of the About page. Tap the copyright line there seven times to unlock it.
- Fixed nightly updates, which could not be downloaded. The app now unpacks a nightly, checks it and opens the installer. Update once by hand from a nightly that does not have this fix.
- The changes made in this project are now licensed under the GPL-3.0 instead of the AGPL-3.0.
