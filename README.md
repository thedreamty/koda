<p align="center">
  <img src="docs/koda-hero.png" alt="Koda" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/thedreamty/koda/releases/latest">
    <img src="docs/badges/release.svg" height="24" alt="release: v1.1.0" />
  </a>
  <img src="docs/badges/android.svg" height="24" alt="android: 8.0+ (API 26)" />
  <img src="docs/badges/kotlin.svg" height="24" alt="kotlin: 2.1" />
  <img src="docs/badges/compose.svg" height="24" alt="ui: Material 3" />
  <img src="docs/badges/media3.svg" height="24" alt="audio: Media3" />
  <a href="LICENSE">
    <img src="docs/badges/license.svg" height="24" alt="license: MIT" />
  </a>
</p>

<p align="center">
  Музыкальный плеер для Android в стиле Material 3 Expressive.<br />
  Локальная медиатека, импорт плейлистов, тексты песен с подсветкой слов и статус в Discord.
</p>

<p align="center">
  <a href="https://github.com/thedreamty/koda/releases/latest"><strong>Скачать APK</strong></a>
  ·
  <a href="#возможности">Возможности</a>
  ·
  <a href="CHANGELOG.md">История изменений</a>
  ·
  <a href="#приватность">Приватность</a>
  ·
  <a href="#сборка-из-исходников">Сборка</a>
  ·
  <a href="https://github.com/thedreamty/koda/issues">Багрепорты</a>
</p>

## Скриншоты

<table align="center">
  <tr>
    <td align="center"><img src="docs/screenshots/home.png" width="175" alt="Главная" /></td>
    <td align="center"><img src="docs/screenshots/player.png" width="175" alt="Плеер и визуализатор" /></td>
    <td align="center"><img src="docs/screenshots/playlists.png" width="175" alt="Библиотека" /></td>
    <td align="center"><img src="docs/screenshots/search.png" width="175" alt="Поиск и импорт" /></td>
    <td align="center"><img src="docs/screenshots/settings.png" width="175" alt="Настройки" /></td>
  </tr>
  <tr>
    <td align="center"><sub>Главная</sub></td>
    <td align="center"><sub>Плеер и визуализатор</sub></td>
    <td align="center"><sub>Библиотека</sub></td>
    <td align="center"><sub>Поиск и импорт</sub></td>
    <td align="center"><sub>Настройки</sub></td>
  </tr>
</table>

<sub>На скриншотах показаны демонстрационные треки и обложки.</sub>

## Возможности

### Плеер и интерфейс
- Оформление в стиле **Material 3 Expressive**: плавающая панель навигации внизу, капсульный мини-плеер и обновлённые кнопки управления.
- Светлая и тёмная темы, динамические цвета из обоев (Android 12+), фирменная малиновая палитра и оттенок плеера под текущую обложку.
- Живая обложка, реагирующая на ритм трека, без запроса разрешения на микрофон.
- Синхронные тексты песен из нескольких источников с плавной пословной подсветкой (можно отключить в настройках) и кнопкой обновления текста.
- 5-полосный эквалайзер с пресетами и усилением баса, таймер сна и выбор нужного исполнителя, если у трека их несколько.
- Запоминание режимов повтора и перемешивания; включение перемешивания не перетасовывает уже прослушанную часть очереди.

### Библиотека и плейлисты
- Объединённая вкладка **«Библиотека»** с закреплёнными разделами **«Любимые»** и **«Топ 100»** (по числу прослушиваний) и обычными плейлистами.
- Возврат в начало вкладки повторным нажатием на её иконку в нижней панели.
- Поиск и выбор обложки из нескольких вариантов, плюс кнопка обновления всех недостающих обложек в плейлисте.
- Замена аудиофайла трека прямо из меню — без потери места в плейлистах, лайков, текста и обложки.
- Переименование плейлиста по нажатию на название, редактор тегов и очистка дубликатов.

### Импорт, резервные копии и Discord
- Быстрый импорт плейлистов и избранного из **Яндекс Музыки**, **Spotify**, **YouTube Music** и **Dysprix Music**, по ссылке или из файлов `CSV`, `M3U`/`M3U8`, `TXT` и `JSON`.
- Сохранение введённых токенов и ключей сервисов, а также очередь загрузки с возможностью отправить нужный трек вперёд.
- Экспорт и восстановление резервной копии (плейлисты, лайки, тексты, настройки и статистика прослушиваний).
- Настройка хранения обложек и аватаров: сохранять на телефон или держать только в кэше.
- Переключение языка приложения прямо в настройках: системный, русский или английский.
- **Discord Rich Presence**: отображение текущего трека и обложки в статусе Discord.
- Проверка обновлений с GitHub и установка поверх текущей версии.

## Приватность

- Токены сервисов и API-ключи хранятся на телефоне в зашифрованном виде.
- Приложение использует только защищённые HTTPS-соединения.
- База треков, ключи и настройки не выгружаются в облачный бэкап.
- Перед установкой обновления проверяется подпись APK.
- Нет рекламы, трекеров и скрытой аналитики.

## Сборка из исходников

Нужны JDK 17 или новее и Android SDK 36.

```bash
# Тесты и сборка debug-версии
./gradlew testDebugUnitTest :app:assembleDebug
```

Для подписанной релизной сборки создайте файл `keystore.properties` в корне проекта (он не попадает в Git):

```properties
storeFile=keystore/koda-release.jks
storePassword=your_store_password
keyAlias=koda-release
keyPassword=your_key_password
```

```bash
./gradlew :app:assembleRelease
```

Готовый APK появится в `app/build/outputs/apk/release/app-release.apk`.

## Лицензия

Проект распространяется под лицензией [MIT](LICENSE).
