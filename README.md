# Droid Task Manager 1.0.0

Native Android system monitor with a dashboard, process table and installed application manager. No Internet permission, analytics, external UI libraries or persistent background monitoring service. English UI, README in Bulgarian. Android 8.0 (API 26) and above; target API 34, compile API 35. Java 17, Android Gradle Plugin 8.7.3, Gradle 8.9.

## CI fix 1

Използвай приложените `.github/workflows/android.yml` и `release-signing.yml`, не стандартния GitHub Android template. Изтрий/деактивирай стария workflow с `chmod +x gradlew`. Виж `CI-FIX.md` за корекция и release подписване.

## Компилация в GitHub

1. Създай празно GitHub repository, без автоматично добавяне на README, ако ще използваш git push.
2. Разархивирай пакета. Влез в директорията `DroidTaskManager`. Качи **всички** файлове, включително скритата `.github/` директория и `.gitignore`.
3. Ако използваш git (замени USER и REPO):

```bash
git init
git add -A
git commit -m 'Droid Task Manager 1.0.0'
git branch -M main
git remote add origin https://github.com/USER/REPO.git
git push -u origin main
```

4. В GitHub → Actions → Android APK отвори последното успешно изпълнение. В Artifacts изтегли `DroidTaskManager-v1.0.0-debug`, разархивирай и инсталирай `app-debug.apk`.
5. По желание Actions → Android APK → Run workflow → включи `smoke_test`. След успешна компилация се стартира Android 14 емулатор, инсталира се APK, проверява се стартирането и наличността на показателите на таблото. Артефакт `emulator-smoke` съдържа screenshot, UI XML и logcat. Тестът не проверява ROOT режима.

CI използва инсталиране на Gradle чрез setup-gradle (не е нужен Gradle wrapper), Android SDK 35, Java 17, тестове, lint, debug APK и apksigner verify. APK е подписан с debug ключ, не е подписан с твоя release ключ. За последователни обновявания върху вече инсталиран APK използвай един и същ ключ; GitHub runner може да генерира различен debug ключ при отделни компилации. За production настрой собствен signing key; не качвай ключове в публично repository.

## Локална компилация

Необходими JDK 17, Gradle 8.9, Android SDK command-line tools, platform 35 и build tools 35.0.0. След инсталиране на SDK и приемане на лицензите:

```bash
export ANDROID_HOME=/path/to/android-sdk
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
sdkmanager 'platforms;android-35' 'build-tools;35.0.0' 'platform-tools'
bash scripts/build.sh
bash scripts/install.sh
```

Скриптът install.sh инсталира APK на свързано устройство чрез adb; можеш да подадеш друг път като аргумент. Ако вече има приложение с различен signing key, adb ще откаже обновяването; не се деинсталира автоматично. Android Studio: File → Open → директорията на проекта; използвай Gradle 8.9 (локална инсталация или генерирай wrapper с `gradle wrapper --gradle-version 8.9`).

## Екрани

- Overview: CPU utilization (aggregate), RAM used/available, RX/TX throughput, internal data filesystem, battery percent and battery temperature, uptime, device and own process memory (PSS). 60 samples per chart. Network chart axes scale independently. First CPU and network rates require two valid samples. Sampling stops when activity is not in the foreground.
- Processes: visible process list, PID, UID, name, importance where Android reports it, process CPU share and memory; search and sort by name, RAM, CPU or PID. ROOT uses RSS; Android API fallback shows PSS for own UID only. RSS is not equivalent to PSS. Process CPU is a share of the entire machine (100% = all logical cores), not per-core htop percentage.
- Apps: installed packages, optional system apps, search by label/package, sort by name/last use/foreground time. Optional Usage access for Android-reported usage stats across queried last 24h (Android may expand aggregation boundaries). This does not identify whether the app is currently running. Launch app, open system app details to force stop/uninstall manually; optional root force-stop for non-system apps.
- Settings: System/Light/Dark, refresh 1/2/5/10 seconds, optional ROOT, Usage access. Theme and interval persist. ROOT must be opted in for each app process lifetime. No rooting or bypass of system authorization. Every stop action asks for confirmation.

## Android restrictions

Modern Android restricts `/proc/stat`, other apps' process info and memory; ordinary apps may only see their own processes. Android 14+ allows `killBackgroundProcesses` only for own app. On Android 8–13 the app can request background stopping, but the OS may ignore it. The system App info screen provides the user-facing Force stop button where permitted. CPU, network, battery and process values unsupported by device are shown as N/A. No made-up values. No active background service or thermal/CPU per-core telemetry. The app uses `QUERY_ALL_PACKAGES` for an installed app list, and `PACKAGE_USAGE_STATS` only after user grants Usage access. Google Play restricts these permissions; this project is intended for GitHub sideloading, not a Play policy-certified release.

ROOT mode uses an existing `su` provider (e.g. Magisk) and commands `ps`, `/proc/stat`, `/proc/PID/stat`, `am force-stop`, `kill -TERM`. If root output fails, the monitor falls back to Android APIs. Direct actions limited to verified non-system user apps; current-user only, own package excluded. SIGTERM checks process starttime and UID again before sending to reduce PID reuse risk (not atomic). No arbitrary shell input. No mass-kill or RAM cleaner. OS/vendor SELinux and toybox differences may restrict some values or commands. Root operations may slow refresh. Android TV launcher category and keyboard focus are included, but remote behavior and TV layout are not validated.

## Tests performed locally

`bash scripts/test.sh`: 44 core assertions (CPU accounting, parsing, delta math, invalid values, PID reuse, shell package validation); 3 mock su subprocess assertions (success, denial, timeout); Java syntax parser across 5 source files. XML and workflow YAML parsed and shell scripts syntax-checked. No Android SDK/Gradle or emulator in authoring environment; DNS access to SDK download unavailable. Android type checking, resource linking, APK build, lint, on-device UI and ROOT integration remain unverified. GitHub CI is configured to perform compile/lint/signature checks and optional emulator smoke; these have not been executed here.

## References

- https://developer.android.com/reference/android/app/ActivityManager
- https://developer.android.com/reference/android/app/usage/UsageStatsManager
- https://developer.android.com/build/releases/agp-8-7-0-release-notes
