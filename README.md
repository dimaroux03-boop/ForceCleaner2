# Force Cleaner 11 (experimental rewrite)
Независимый проект на Java, не патч исходного APK. Использует Shizuku UserService и команды ps/am force-stop. Список показывает процессы текущего пользователя, сопоставленные с установленными пакетами по имени; изолированные и нестандартно названные процессы могут отсутствовать. Защита основных системных пакетов, launcher, IME и persistent/low UID. Очистка останавливает пользовательские приложения, не удаляет кэш. Виджет, плитка и accessibility-функции оригинала не перенесены. Отдельный applicationId позволяет установить рядом с оригиналом. Сборка и тестирование на устройстве не выполнялись.

## GitHub
Распакуйте архив в корень репозитория (включая скрытую папку .github). Actions → Build APK → Run workflow. После успешной сборки скачайте артефакт Force-Cleaner-11, распакуйте APK и установите. Запустите Shizuku и выдайте разрешение приложению. Debug-подпись GitHub может меняться между сборками.


Исправление: явные ID всех методов AIDL, AndroidX. Используйте внешний main.yml с распаковкой ForceCleaner-11-fixed.zip. Компиляция не проверена.

## Доработка 11.0
Компактные строки, размеры в dp, кэш иконок (64), блокировка кнопок во время операций, результат очистки в строке состояния вместо Toast, отмена собственных уведомлений после операции. Уведомления других приложений напрямую не удаляются; force-stop обычно снимает их, но поведение зависит от Android. Уведомление самого Shizuku не затрагивается. Добавлен workflow GitHub Actions; распакуйте весь архив, включая .github, в корень репозитория. Сборка и тестирование не выполнены: локально нет Android SDK и Gradle.

## 12.0
Add the Очистка tile from Android Quick Settings edit mode after opening Force Cleaner and granting Shizuku access. Tap to stop running non-system apps. Force-stop can interrupt background tasks and notifications. The tile does not clear cache or dismiss notifications belonging to arbitrary apps. Keep Shizuku running. Tile execution depends on Android service lifecycle; device testing is required.

## 13.0
AMOLED cards, custom searchable whitelist with app icons and switches. Existing Shizuku and tile logic retained.
