Winlator Limbo - Winlator 11.3 with a setup screen for Limbo and OT6.5 (Winlator is LGPL-2.1, by brunodev85).

BUILD (once)
1. Make a new GitHub repository.
2. Upload .github/ and limbo.patch to the top level of the repository.
3. Open the Actions tab, wait for the build, download Winlator-Limbo-apk and unzip it.

PHONE
1. Uninstall normal Winlator first (same app id, different signature). This deletes its containers.
2. Install Termux and the built APK.
3. In Termux: mkdir -p ~/.termux; echo allow-external-apps=true >> ~/.termux/termux.properties; termux-setup-storage
4. Put the Fortnite folder and Limbo-main side by side. Open Winlator, allow the permissions,
   choose the three folders, press Play.

EACH TIME: press Play.

Not built or tested yet.
