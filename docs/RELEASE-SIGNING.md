# Future release signing (inactive)

The active CI builds only Debug APKs. Do not copy the archived workflow into `.github/workflows` without updating its SDK setup and reviewing it. The previous workflow is retained only for reference.

## Signed release APK

Keep your existing keystore if you have one. Otherwise, on Debian install the JDK and generate a key once:

```bash
sudo apt update
sudo apt install default-jdk
mkdir -p ~/Android-Signing
chmod 700 ~/Android-Signing
cd ~/Android-Signing
keytool -genkeypair -v -keystore widelogic-release.jks -storetype JKS \
  -alias widelogic -keyalg RSA -keysize 4096 -validity 36500
chmod 600 widelogic-release.jks
```

Back up the key and passwords securely. Losing the release key prevents normal updates to APKs signed with it. Never commit keystores, passwords or Base64 key files. Base64 is not encryption.

Open your repository: Settings > Secrets and variables > Actions > New repository secret. Add these four **repository secrets**:

| Name | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Output of `base64 -w 0 ~/Android-Signing/widelogic-release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | `widelogic` (or your actual key alias) |
| `ANDROID_KEY_PASSWORD` | Private key password |

If you use GitHub CLI, you can stream the key directly without creating a Base64 file:

```bash
base64 -w 0 ~/Android-Signing/widelogic-release.jks | gh secret set ANDROID_KEYSTORE_BASE64
```

Existing secrets are unchanged by this update. Do not paste secrets into the workflow or a chat.

When release CI is restored in a future revision, configure it to use the default branch, run tests, align and sign the release APK, verify the signature, and produce SHA-256 checksums. The current workflow does not offer a release option or access these secrets.

```bash
sha256sum -c SHA256SUMS.txt
apksigner verify --verbose --print-certs DroidTaskManager-release.apk
adb install -r DroidTaskManager-release.apk
```

`apksigner` and `adb` are available through Android SDK Build Tools and Platform Tools. A valid APK signature does not eliminate Google Play Protect scanning. A debug-signed APK cannot normally be updated with a differently signed release APK. Back up app data before manually uninstalling an incompatible installation; uninstalling removes local app data.

### Local release signing

With JDK 17, Gradle 8.9, Android SDK 35 and Build Tools 35.0.0 installed, run from the project root:

```bash
gradle --no-daemon :app:assembleRelease :app:lintRelease
tools="$ANDROID_HOME/build-tools/35.0.0"
"$tools/zipalign" -P 16 -f 4 app/build/outputs/apk/release/app-release-unsigned.apk app-release-aligned.apk
"$tools/apksigner" sign --ks ~/Android-Signing/widelogic-release.jks \
  --ks-key-alias widelogic --out DroidTaskManager-release.apk app-release-aligned.apk
"$tools/apksigner" verify --verbose --print-certs DroidTaskManager-release.apk
```

Passwords are entered interactively. Sign only after alignment.

