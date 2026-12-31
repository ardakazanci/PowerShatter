# Releasing

Keys, passwords and tokens are read from environment variables only. Never put them in this repository, in `gradle.properties` or in an issue.

| Variable | Contents |
|---|---|
| `CERTIFICATE_CHAIN` | The certificate chain, as PEM text |
| `PRIVATE_KEY` | The private key, as PEM text |
| `PRIVATE_KEY_PASSWORD` | The password of the private key |
| `PUBLISH_TOKEN` | A Marketplace token. Not needed for the first upload |

[Plugin Signing](https://plugins.jetbrains.com/docs/intellij/plugin-signing.html) explains how to create the key and the certificate. Keep both files outside the project folder.

## Before the first release (owner)

1. Check that the name Power Shatter is free on [JetBrains Marketplace](https://plugins.jetbrains.com) and in trademark registers.
2. Have a lawyer check [`LICENSE`](../LICENSE) and the [EULA](EULA.md).
3. Create a vendor profile on Marketplace, declare the trader status, and enter the trader and bank details there. Part of these details are shown to users.
4. Ask marketplace@jetbrains.com whether payouts to your country and bank are possible.

## Build

1. In `plugin.xml`, set `release-date` to the day of the release. For a new major or minor version, also raise `release-version`: 1.0.x is `10`, 1.1.x is `11`. Leave both unchanged for bug fixes.
2. Update `change-notes`.
3. Build with the version number. Without `-SNAPSHOT`, the paid effects need a subscription:

   ```bash
   ./gradlew check verifyPlugin signPlugin verifyPluginSignature -Pversion=1.0.0
   ```

4. Install `build/distributions/power-shatter-1.0.0-signed.zip` from disk in a clean IDE. Check that the free effects play, and that the settings page offers the subscription.

## Upload

The first version has to be uploaded by hand on [Marketplace](https://plugins.jetbrains.com/author/me):

1. Upload the signed ZIP, and link to `docs/EULA.md` as the license and to this repository as the source code.
2. Add the pictures from `docs/images/marketplace`, starting with the GIF. Marketplace takes a video as a YouTube link, so upload the video to YouTube first, with its `.srt` file as English subtitles. Videos aren't kept in this repository.
3. Under **Sales Info**, choose **Add to Marketplace**. Enter the prices, the trial period and the product code `PPOWERSHATTER`. The product code is hard to change later.

Later versions can be uploaded with Gradle. This publishes to everyone once JetBrains approves it:

```bash
./gradlew publishPlugin -Pversion=1.0.1
```
