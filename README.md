<p align="center">
  <img src="docs/koda-banner.svg" alt="Koda" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/thedreamty/koda/releases/latest">
    <img src="https://img.shields.io/github/v/release/thedreamty/koda?style=flat-square&color=FF2E63&labelColor=161114&label=release" alt="Latest release" />
  </a>
  <a href="https://github.com/thedreamty/koda/releases">
    <img src="https://img.shields.io/github/downloads/thedreamty/koda/total?style=flat-square&color=FF5C87&labelColor=161114&label=downloads" alt="Downloads" />
  </a>
  <a href="https://github.com/thedreamty/koda/stargazers">
    <img src="https://img.shields.io/github/stars/thedreamty/koda?style=flat-square&color=E6B7C2&labelColor=161114&label=stars" alt="Stars" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-2EE6A6?style=flat-square&labelColor=161114" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.1-8B5CF6?style=flat-square&labelColor=161114" alt="Kotlin 2.1" />
  <a href="LICENSE">
    <img src="https://img.shields.io/github/license/thedreamty/koda?style=flat-square&color=F5F5F7&labelColor=161114&label=license" alt="MIT License" />
  </a>
</p>

<p align="center">
  Нативный музыкальный плеер для Android на Kotlin, Jetpack Compose и Media3 ExoPlayer.<br />
  Локальная медиатека, импорт плейлистов, синхронная лирика и визуализатор обложки в стиле Material Design 3.
</p>

<p align="center">
  <a href="https://github.com/thedreamty/koda/releases/latest"><strong>Скачать APK</strong></a>
  ·
  <a href="#возможности">Возможности</a>
  ·
  <a href="#безопасность-и-приватность">Безопасность</a>
  ·
  <a href="#сборка-и-подпись">Сборка</a>
  ·
  <a href="https://github.com/thedreamty/koda/issues">Багрепорты</a>
</p>

## Скриншоты

<table align="center">
  <tr>
    <td align="center"><img src="docs/screenshots/home.png" width="175" alt="Главная" /></td>
    <td align="center"><img src="docs/screenshots/player.png" width="175" alt="Плеер" /></td>
    <td align="center"><img src="docs/screenshots/playlists.png" width="175" alt="Плейлисты" /></td>
    <td align="center"><img src="docs/screenshots/search.png" width="175" alt="Поиск и импорт" /></td>
    <td align="center"><img src="docs/screenshots/settings.png" width="175" alt="Настройки" /></td>
  </tr>
  <tr>
    <td align="center"><sub>Главная</sub></td>
    <td align="center"><sub>Плеер и визуализатор</sub></td>
    <td align="center"><sub>Плейлисты</sub></td>
    <td align="center"><sub>Поиск и импорт</sub></td>
    <td align="center"><sub>Настройки</sub></td>
  </tr>
</table>

<sub>Все обложки и треки на скриншотах сгенерированы специально для демонстрации.</sub>

## Возможности

### Воспроизведение и интерфейс
- Дизайн **Material Design 3 Expressive**: светлая и тёмная темы, динамические цвета из обоев (Android 12+) и фирменная малиновая палитра, если динамические цвета выключены.
- Поддержка системного монохрома Android 13+ (Themed Icons) и адаптивной иконки без зашитых скруглений.
- Оттенок развёрнутого плеера и нижней панели под обложку текущего трека.
- **Визуализатор обложки в такт музыке**: работает напрямую с декодированным PCM-потоком ExoPlayer, не требует разрешения на запись аудио и подстраивается под темп трека.
- Синхронная лирика в режиме фокуса (3 крупные строки с плавным переходом и отсчётом в паузах).
- Встроенный **5-полосный эквалайзер** с пресетами и усилением баса, круговой таймер сна, редактор метаданных и обложек.
- Фоновое воспроизведение через Media3 `MediaSessionService`, перетаскивание треков в очереди, честный линейный возврат назад при включённом перемешивании и управление жестом назад.

### Медиатека и импорт
- Локальные треки, альбомы, страницы артистов, папки и отдельный раздел избранного.
- Добавление файлов и папок через системный SAF без лишних разрешений, плюс автоматическая проверка на дубликаты.
- Быстрый импорт плейлистов и избранного из **Spotify** (OAuth PKCE с проверкой `state`), **Яндекс Музыки** (вход по коду или токену), **YouTube Music** и **Dysprix Music**, а также по ссылке или из файлов `CSV`, `M3U`/`M3U8`, `TXT` и `JSON`.
- Поиск и загрузка треков с умной очисткой запросов, фильтрацией ремиксов и приоритизацией очереди загрузки (кнопка внеочередной загрузки).
- Локальное сохранение обложек, аватаров артистов и экспорт плейлистов в `M3U8`.
- Уведомления об обновлениях с GitHub Releases и установка APK поверх текущей версии.

## Безопасность и приватность

- **Шифрование токенов через Android Keystore (AES-256-GCM)**: токены Spotify, Яндекс Музыки и API-ключ Dysprix шифруются аппаратно-защищённым ключом с уникальным IV при каждом сохранении.
- **Только HTTPS**: в `AndroidManifest.xml` и `network_security_config.xml` запрещён незашифрованный HTTP-трафик (`cleartextTrafficPermitted="false"`), доверяются только системные корневые сертификаты.
- **Отключён облачный бэкап**: `allowBackup="false"`, `fullBackupContent="false"` и `data_extraction_rules.xml` исключают выгрузку базы, токенов и настроек в облако или при переносе на другое устройство.
- **Проверка обновлений перед установкой**: апдейтер принимает только HTTPS-ссылки с `github.com` и `*.githubusercontent.com`, ограничивает размер файла, защищён от path traversal и сверяет SHA-256 подпись скачанного APK с сертификатом установленного приложения.
- **Защита OAuth от CSRF**: при входе в Spotify генерируется случайный `state`, который сверяется за константное время (`MessageDigest.isEqual`) при возврате в приложение.
- **Минимум прав и лимиты**: нет `RECORD_AUDIO` и широкого доступа к хранилищу для обложек, не хранятся ключи доступа в SQLite (`coverUri`), заданы лимиты размера для загружаемых плейлистов (10 МБ) и обложек (5 МБ).
- Нет встроенной аналитики, телеметрии и рекламы.

## Архитектура

Проект построен по модульной Clean Architecture:

| Модуль | Назначение |
| --- | --- |
| `:app` | Точка входа, навигация, адаптивная иконка, `AppUpdater` и конфигурация безопасности |
| `:core:model` | Доменные модели и форматтеры без зависимостей от Android UI |
| `:core:database` | База данных Room, сущности, DAO и Hilt-модуль |
| `:core:designsystem` | Тема Material 3 (малиновая + динамическая), формы, анимации и общие компоненты |
| `:core:playback` | `KodaPlaybackService`, `PlaybackController`, PCM-визуализатор и эквалайзер |
| `:data:library` | Сканирование `MediaStore`, SAF-импорт, DataStore и `SecureTokenCipher` |
| `:data:importer` | Провайдеры Spotify, Яндекс Музыки, YT Music, Dysprix, поиск, очередь загрузок и апдейтер |
| `:feature:*` | Изолированные экраны `library`, `playlists`, `importer`, `player`, `settings` |

## Сборка и подпись

Требования: JDK 17 или 21 и Android SDK 36.

```powershell
# Юнит-тесты и debug-сборка
.\gradlew.bat testDebugUnitTest :app:assembleDebug
```

Для подписанной релизной сборки с R8 создайте файл `keystore.properties` в корне проекта (он добавлен в `.gitignore`, не коммитьте его):

```properties
storeFile=keystore/koda-release.jks
storePassword=your_store_password
keyAlias=koda-release
keyPassword=your_key_password
```

Также поддерживаются переменные окружения: `KODA_KEYSTORE_PATH`, `KODA_KEYSTORE_PASSWORD`, `KODA_KEY_ALIAS`, `KODA_KEY_PASSWORD`.

```powershell
.\gradlew.bat :app:assembleRelease
```

Готовый подписанный APK появится по пути `app/build/outputs/apk/release/app-release.apk`.

## Лицензия

Проект распространяется под лицензией [MIT](LICENSE).
