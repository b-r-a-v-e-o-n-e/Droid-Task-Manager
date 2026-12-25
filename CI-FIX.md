# Droid Task Manager 1.0.0 — CI fix 1

Причина: стандартен Android workflow използва Java 11 и `chmod +x gradlew`, а проектът няма Gradle wrapper. Новите workflows инсталират Java 17 и Gradle 8.9, използват ubuntu-24.04 и Android SDK 35. Няма промяна на версията, Java сорса, package ID или ключовете.

## Инсталиране на корекцията
Разархивирай CI-Fix **извън** локалното repository, после:

```bash
bash /path/to/CI-Fix/apply-ci-fix.sh /path/to/Droid-Task-Manager
cd /path/to/Droid-Task-Manager
git status --short
git add -A -- .github/workflows .gitignore
git commit -m 'Fix Android CI and release signing'
git push
```

Скриптът архивира заменените workflows и деактивира стандартния шаблон с Java 11 и chmod gradlew. Други workflows остават непокътнати; провери предупрежденията. Пътят до резервното копие се отпечатва. Не създава commit и не качва нищо сам.

Ръчно през GitHub: изтрий стария template (с `chmod +x gradlew`), замени/създай `.github/workflows/android.yml` и `.github/workflows/release-signing.yml` със съдържанието на файловете. Не добавяй нов стандартен Android шаблон. В корена трябва да са `settings.gradle`, `build.gradle`, `app/`, `scripts/`, `.github/`.

Debug: Actions → Android APK → Run workflow → main. Artifact DroidTaskManager-v1.0.0-debug.
Release: Settings → Secrets and variables → Actions: ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD. Actions → Signed Release APK → Run workflow (default branch). Artifact DroidTaskManager-signed-release. Release APK и SHA256SUMS.txt. Не качвай ключове в Git.

Проверки: локални Java core тестове, синтаксис на YAML/shell и симулация на прилагане на корекцията. Реално изпълнение на GitHub, Android build/lint и подписване не са проверени тук (липсва Android SDK/Gradle и частният ключ).
