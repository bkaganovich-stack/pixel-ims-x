# План: производительность интерфейса и системные цвета

Дата: 2026-12-05. Основание: разбор кода `main` на `0d2cd22` (2.2.1, versionCode 29). Только анализ, код не менялся.

**Статус (2026-12-07): план закрыт.** Части 1 и 2 вошли в 2.3.0 и 2.3.1 (PR #31–#36). Оставшиеся пункты помечены ниже «Не будем делать»: ни один не даёт заметного выигрыша.

Замеров на телефоне нет: `adb devices -l` не нашёл ни одного устройства. Цифры ниже — оценки по коду и по собранному `PixelIMSX-2.2.0-v28.apk`. Как снять замеры, сказано в разделе «Проверка на устройстве».

## Главное

1. **Каждое чтение одного ключа конфига тянет весь конфиг оператора через Binder.** `getBooleanValue` и соседние геттеры (`Moder.kt:942-1036`) каждый раз вызывают `getConfigForSubIdWithFeature(...)` и ещё `defaultCarrierServicePackageName` — два вызова через Shizuku и Parcel со всем PersistableBundle (сотни ключей, 100–200 КБ). Экран SIM-карты читает ~35 ключей, «Дамп конфига» и «Режим эксперта» — все ~700 ключей `CarrierConfigManager`, то есть ~1400 IPC и десятки мегабайт сериализации на одно открытие экрана. Однократный снимок уже есть: `readConfig(keys)` (`Moder.kt:563`).
2. **Системные цвета уже включены.** `EnableVoLTETheme` (`ui/theme/Theme.kt:46,51`) по умолчанию берёт `dynamicLightColorScheme`/`dynamicDarkColorScheme` на Android 12+, и `HomeActivity.kt:98` ничего не переопределяет. На Pixel интерфейс уже следует Material You. Если он выглядит монохромным, причина, скорее всего, в системной палитре (стиль обоев «Монохромный» или серые обои), а не в приложении. Проверить на телефоне: `adb shell settings get secure theme_customization_overlay_packages` (только чтение) покажет `theme_style`. Значит, настройка нужна наоборот: выбор между «Системные цвета» (как сейчас) и собственной палитрой приложения. Сейчас запасная палитра ниже Android 12 — шаблонный фиолетовый из мастера Android Studio (`ui/theme/Color.kt`), а не монохром. Какую палитру делать вторым вариантом, решает пользователь (см. часть 2).
3. **Release собирается без R8**, APK весит 34 МБ, из них ~31,7 МБ dex (`app/build.gradle`: `minifyEnabled false`). В зависимостях 8 неиспользуемых библиотек.

## Часть 1. Производительность

### Находки

Влияние: high — заметная задержка или блокировка главного потока; medium — лишняя работа, которую видно на медленном Shizuku или при повторных заходах; low — гигиена. Риск — риск исправления.

| # | Где | Что | Влияние | Риск |
| --- | --- | --- | --- | --- |
| P1 | `Moder.kt:930-1036` (`get*Value`) | На каждый ключ 2 IPC и весь Bundle. `defaultCarrierServicePackageName` тоже IPC | high | низкий |
| P2 | `pages/DumpedConfig.kt:52-91`, `pages/Editor.kt:419-455` + `fieldToDataRow` (`Editor.kt:333`) | ~700 ключей × P1. Плюс `rowsLoaded += 1` из фонового потока на каждую строку: столько же перерисовок диалога прогресса | high | низкий |
| P3 | `pages/Config.kt:182-245` (`loadFlags`) | ~35 отдельных чтений конфига. Вызывается при открытии экрана, после «Применить чужие настройки» и «Начать с нуля» | high | низкий |
| P4 | `pages/Home.kt:148-156`, `:160-168`, `:340-345` (`loadFlags`) | Список SIM (Binder), `isIMSRegistered` на каждую SIM (Binder) — на главном потоке, в `LaunchedEffect` (Main) и на каждом `ON_RESUME` | high | низкий |
| P5 | `HomeActivity.kt:133`, `:165-177` | `carrierModer.subscriptions` на главном потоке при `ON_CREATE` и каждом `ON_RESUME`; Home на том же `ON_RESUME` читает тот же список ещё раз (P4). Два одинаковых Binder-запроса подряд | medium | низкий |
| P6 | `pages/DumpedConfig.kt:99` | Текст 100–200 КБ одним `Text` внутри `Column.verticalScroll`: вся строка измеряется и раскладывается целиком, прокрутка дёргается | medium | низкий |
| P7 | `pages/Home.kt:94`, `:112`, `:543`, `:555`; `BootLog.kt:64` | Чтение файла журнала (до 32 КБ) и разбор строк на главном потоке, в том числе при каждом `ON_RESUME`. Результат — один большой `Text` в `verticalScroll` | medium | низкий |
| P8 | `pages/Home.kt:81`, `:84`; `HomeActivity.kt:116`; `pages/Config.kt:79`; `pages/DumpedConfig.kt:46`; `pages/Editor.kt:417` | `CarrierModer`, `SettingsRepository`, `SubscriptionModer` создаются заново при каждой рекомпозиции, без `remember` (в `Config.kt:75-76` и `Diagnostics.kt:56-57` уже сделано правильно). Сами объекты дешёвые, но лямбды, которые их захватывают, получаются нестабильными | low | низкий |
| P9 | `pages/Home.kt:101-102`, `:109-110` | `LegacyMigration.detect` и `legacyVersion` — два вызова `PackageManager` в композиции и на каждом `ON_RESUME` | low | низкий |
| P10 | `pages/Editor.kt:509` | `items(section.rows)` без `key`: при поиске строки переиспользуются по позиции, а не по ключу | low | низкий |
| P11 | `pages/Editor.kt:398-415` | Фильтрация всех ~700 строк на каждый введённый символ, на главном потоке | low | низкий |
| P12 | `HomeActivity.kt:94-95` | `HiddenApiBypass.addHiddenApiExemptions` повторяется: `PixelImsApplication.onCreate` (`:41-42`) уже сделал это в том же процессе | low | низкий |
| P13 | `app/build.gradle` `buildTypes.release` | `minifyEnabled false`: R8 не убирает неиспользуемый код, dex 31,7 МБ из 34 МБ APK. Больше dex — дольше установка и первая компиляция, больше страниц для холодного старта | medium | высокий |
| P14 | `app/build.gradle` dependencies | Не используются: `arrow-core`, `arrow-fx-coroutines`, `compose.material` (M2; нужны только `material-icons-core`), `runtime-rxjava2`, `runtime-livedata`, `accompanist-systemuicontroller`, `constraintlayout`, `appcompat` (проверено поиском импортов по `app/src`) | medium | низкий |
| P15 | Baseline profile | Своего профиля нет. В APK есть только профили библиотек (`assets/dexopt/baseline.prof`, 11 КБ) и `profileinstaller`. Свой профиль для запуска и экрана SIM ускорил бы холодный старт сборки не из Play | low | средний |
| P16 | `ui/theme/Theme.kt:59-63` | `window.statusBarColor` при targetSdk 36 на Android 15+ ничего не делает (edge-to-edge обязателен). Мёртвый код, лишний `SideEffect` на каждую рекомпозицию темы | low | низкий |
| P17 | `app/build.gradle` `composeOptions.kotlinCompilerExtensionVersion "1.4.0"` | Игнорируется при плагине `org.jetbrains.kotlin.plugin.compose`. Не скорость, но путает | low | низкий |

Отброшено как неподтверждённое: запись конфига при переключателях (`updateCarrierConfig`) уже идёт через `BrokerQueue`, главный поток не ждёт; `saveSlotSettings` пишет через `apply()`. `LazyColumn` для `Home` и `Config` не нужен: 20–40 элементов, `Column` дешевле. Плитки быстрых настроек (`*QSTileService.kt`) читают состояние в `onStartListening`, это не интерфейс приложения.

### Шаги (по ценности и риску)

#### Шаг 1. Один снимок конфига на чтение (P1, P2, P3)
- В `SubscriptionModer` добавить `fun configSnapshot(): PersistableBundle` — один вызов `getConfigForSubIdWithFeature`, имя пакета оператора кэшируется в поле (оно не меняется, пока жив Binder; сбрасывать вместе с `InterfaceCache`).
- Чистый класс `ConfigView(bundle)` с теми же геттерами (`isVoLteConfigEnabled`, `isVoNrConfigEnabled`, ... `getBooleanValue(key)`) поверх уже полученного Bundle. Свойства `SubscriptionModer` оставить, они делегируют в `ConfigView(configSnapshot())`, чтобы не трогать `AutoApplyWorker`, плитки и `matchesSettings` за один раз.
- `Config.loadFlags`, `Home.saveAllSubscriptionSettings`, `DumpedConfig`, `Editor.fieldToDataRow` переходят на один снимок за проход.
- `DumpedConfig`/`Editor`: считать прогресс пачками (раз в 50 строк) или убрать `FiniteLoadingDialog` — с одним IPC загрузка будет почти мгновенной.
- Тест `ConfigViewTest`: геттеры над `Bundle` из `Map` (как `CarrierConfigEchoTest`), составные свойства (`isVoNrConfigEnabled` = два ключа, `is4GPlusEnabled` = три).
- Риск: значение из снимка может отстать от записи, сделанной в ту же секунду. Сейчас то же самое (`verifyWrite` уже ждёт применения), поведение не меняется.

#### Шаг 2. Binder и файлы с главного потока (P4, P5, P7, P9)
- `Home.loadFlags`: читать в `withContext(Dispatchers.IO)`, состояние присваивать на Main. `ON_RESUME` запускает корутину через `scope.launch`.
- `HomeActivity`: список SIM грузится один раз на уровне `PixelIMSApp` (на IO) и передаётся в `Home` параметром; Home свой список не перечитывает. На `ON_RESUME` — одна перезагрузка.
- `BootLog.readNewestFirst` и `LegacyMigration.detect` — на IO; на `ON_RESUME` перечитывать журнал, только если изменился `lastModified` файла.
- Проверка: `StrictMode.ThreadPolicy` с `detectDiskReads()`/`detectCustomSlowCalls()` в debug-сборке (`PixelImsApplication`, только `BuildConfig.DEBUG`), в logcat не должно быть нарушений при открытии Home и SIM.

#### Сделано по шагам 1–2 (2026-12-05, рабочее дерево `main`, не закоммичено)
Сделано проще, чем описано выше, с тем же эффектом:
- `ConfigSnapshot.kt`: `ScopedSnapshot<T>` хранит один загруженный конфиг на время блока в текущем потоке. `SubscriptionModer.withConfigSnapshot { ... }`: внутри все `get*Value` и свойства берут конфиг из одной загрузки (2 IPC на весь блок вместо 2 на ключ). Вне блока поведение прежнее. Значение привязано к потоку, поэтому проверка записи на потоке `BrokerQueue` (`verifyWrite`, `readConfig`) всегда читает свежий конфиг. Отдельный `ConfigView` не понадобился, свойства не дублируются.
- Обёрнуты: `Config.loadFlags`, `Home.saveAllSubscriptionSettings` (экспорт), `DumpedConfig`, `Editor`, `matchesSettings` (автоприменение и восстановление перед чтением).
- `HomeActivity`: список SIM читается на IO, одна загрузка за раз (ON_CREATE и сразу за ним ON_RESUME больше не читают его дважды), передаётся в `Home` параметром. Повтор `HiddenApiBypass` убран.
- `Home`: свой список SIM не читает; статус IMS — по subId, на IO, при смене списка и на `ON_RESUME`; конфликты пересчитываются при смене списка. Журнал загрузки читается и очищается на IO. `CarrierModer`/`SettingsRepository` под `remember`.
- Тест `ScopedSnapshotTest` (8 тестов): одна загрузка на блок, без чтений — без загрузки, вложенный блок, новая загрузка в следующем блоке, сброс после исключения, неудачная загрузка не кэшируется, другой поток снимок не видит. Всего 17 наборов, 141 тест.
- Не будем делать:
  - `LegacyMigration.detect` на IO: вызов `PackageManager` занимает меньше 1 мс, а на IO раздел вверху экрана появлялся бы с задержкой и сдвигал содержимое.
  - Проверка `lastModified` журнала загрузки: файл до 32 КБ уже читается на IO.
  - StrictMode в debug-сборке: работу с главного потока подтвердили замеры на Pixel 11 (таблица ниже).
  - Прогресс пачками в Editor: с одной загрузкой конфига он не нужен.
- Замеры на Pixel 11 Pro XL (2026-12-05, release, подпись `pixel-ims-v2`, установка поверх 2.2.1, `run-from-apk` в обоих случаях). Время загрузки — от первой до последней строки `Resolving … value of key` в logcat:

| | 2.2.1 | Новая сборка |
| --- | --- | --- |
| Экран SIM (`loadFlags`, 27 чтений) | 96–107 мс | 7 мс |
| «Дамп конфига» (~890 ключей) | 3378 мс | 21 мс |
| «Режим эксперта» (892 ключа) | 2542 мс | 15 мс |
| Холодный старт, `TotalTime` | 296–302 мс | 276–288 мс |
| Главная, медиана кадра за 5 с после старта | 28–31 мс | 21–24 мс |
| Главная, самый долгий кадр | 34–150 мс | 23–42 мс |

  В новом дампе в logcat 658 строк вместо 890: пропал один сплошной кусок из 232 строк за 3 мс (logd не успел принять поток строк), а не часть ключей. Записей конфига и сбросов IMS во время замеров не было, сбоев тоже.

#### Шаг 3. Неиспользуемые зависимости (P14, P17)
- Удалить 8 зависимостей из P14, `composeOptions`. `com.google.android.material` остаётся (XML-тема), пока шаг 2 части 2 её не заменит.
- Проверка: `./gradlew ktlintCheck testDebugUnitTest assembleDebug assembleRelease`, сравнить размер APK.
- Сделано (2026-12-05, ветка `build/unused-deps`): удалены все 8 и `composeOptions`. Release-APK 34,1 → 30,2 МБ, dex 31,8 → 27,9 МБ. `appcompat` и `lifecycle-livedata` остаются в APK как транзитивные зависимости `material` и `work-runtime`, так и должно быть. `compose_version = '1.2.0'` в корневом `build.gradle` для `ui` и `ui-tooling-preview` не трогал: Gradle всё равно поднимает их до версии, которую требует `material3`.

#### Шаг 4. Мелкие правки Compose (P6, P8, P10, P11, P12, P16)
- `remember { ... }` для `CarrierModer`/`SettingsRepository`/`SubscriptionModer` во всех экранах.
- `DumpedConfig`: `LazyColumn` по строкам вместо одного `Text`.
- `Editor`: `items(section.rows, key = { it.field.name })`; фильтр по `snapshotFlow { searchKeyword }.debounce(150)` на `Dispatchers.Default`.
- Убрать повтор `HiddenApiBypass` из `HomeActivity` (оставить комментарий, что это делает `PixelImsApplication`) и `statusBarColor` из темы.
- Сделано (2026-12-05, ветка `perf/compose-cleanup`): `remember` для `SettingsRepository` в `Config` (остальные экраны получили `remember` в #31); «Дамп конфига» — `LazyColumn` по строкам, долгое нажатие по-прежнему копирует весь дамп; в «Режиме эксперта» у заголовков и строк ключи (`класс/поле`). Повтор `HiddenApiBypass` убран в #31, `statusBarColor` — в #32.
- Не будем делать: фильтр «Режима эксперта» с задержкой на фоновом потоке (P11). Это ~900 сравнений строк на символ, меньше миллисекунды, и `remember(sections, searchKeyword)` уже не пересчитывает без изменений; задержка только замедлила бы отклик.

#### Шаг 5. R8 и baseline profile (P13, P15) — отдельный релиз
- `minifyEnabled true`, `shrinkResources true`. Правила keep: AIDL `IPrivilegedService` и его реализация, `BrokerInstrumentation`, `LegacyExportInstrumentation` (запускаются по имени из манифеста/`am instrument`), классы, которые достаются рефлексией в `ImsRegistrationCheck`, `-dontwarn` для скрытых API из патченного `android.jar`, `-keepattributes SourceFile,LineNumberTable` для читаемых трасс в журнале загрузки.
- Риск высокий: Shizuku, скрытые API и инструментации ломаются только во время работы, юнит-тесты этого не поймают. Нужен полный прогон по `2026-12-04-2.2.0-device-checklist.md` на Pixel 11 и проверка миграции со старого приложения.
- Baseline profile: модуль `:baselineprofile` с Macrobenchmark требует устройства и отдельной инфраструктуры. Делать после R8, если замеры холодного старта покажут, что он того стоит.
- Сделано (2026-12-05, ветка `build/r8`): `minifyEnabled true`, `shrinkResources true`, в `proguard-rules.pro` — `-dontobfuscate` (имена не меняются: вызовы скрытых API, обе инструментации и задачи WorkManager находят классы по имени, журнал загрузки пишет имена исключений; код открыт, переименование ничего не прячет), `-keepattributes SourceFile,LineNumberTable`, keep для `BrokerInstrumentation`, `LegacyExportInstrumentation` и плиток (`Class.forName` в `Config`). Рефлексия в `ImsRegistrationCheck`, `Utils` и `SubscriptionModer` идёт по классам фреймворка, их R8 не трогает; `-dontwarn` не понадобился. Shizuku, HiddenApiBypass и WorkManager приносят свои правила. `PrivilegedService`/`IPrivilegedService` нигде не используются, R8 их убрал.
- Release-APK 30,2 → 5,4 МБ (dex 27,9 → 3,8 МБ). ktlint и 145 тестов проходят. На Pixel 11 Pro XL проверено: Shizuku, экраны SIM, дампа и эксперта, применение с проверкой записи, плитки, экспорт и импорт, проверка обновлений, автоприменение после перезагрузки, журнал загрузки.
- Не будем делать: baseline profile. Нужен модуль Macrobenchmark, а холодный старт и так ~280 мс.

### Проверка на устройстве (когда Pixel будет подключён)
Только чтение, настройки телефона не меняются, Shizuku-запросы не подтверждаются:
```bash
export ANDROID_SERIAL=$(adb devices -l | awk '/model:Pixel_11_Pro_XL/{print $1; exit}')
adb shell am force-stop io.github.bkaganovich_stack.pixelimsx
adb shell am start -W -n io.github.bkaganovich_stack.pixelimsx/dev.bluehouse.enablevolte.HomeActivity
adb shell dumpsys gfxinfo io.github.bkaganovich_stack.pixelimsx reset
# открыть экран SIM, «Дамп конфига», «Режим эксперта», прокрутить
adb shell dumpsys gfxinfo io.github.bkaganovich_stack.pixelimsx
adb logcat -d -s Choreographer:I | grep -i skipped
```
`force-stop` приложения X закрывает только его процесс; во время замера не должно идти автоприменение. Снять до и после шагов 1–2: `TotalTime` холодного старта, janky frames и время открытия «Дампа конфига».

## Часть 2. Выбор системных цветов

### Что уже есть
- Android 12+: всегда системные цвета (`Theme.kt:51-54`). Ниже 12: шаблонные фиолетовые схемы `Purple40/80` (`Color.kt`).
- XML-тема окна (`res/values/themes.xml`, `values-night/themes.xml`) — `Theme.MaterialComponents.DayNight.DarkActionBar` с фиолетовым `purple_500`/`teal_200`. Её видно до первого кадра Compose и на системном экране-заставке Android 12+.
- Плитки быстрых настроек и значок запуска (слой `monochrome` в `mipmap-anydpi-v26`) уже окрашивает система, менять не нужно.

### Предлагаемая настройка
Режим цветов: `SYSTEM` (системные цвета Material You, по умолчанию на Android 12+) и `APP` (своя палитра приложения). Ниже Android 12 переключатель не показывается, всегда `APP`.

Нужно решение пользователя: какой будет палитра `APP`.
- Вариант А: нейтральная монохромная (серые тона под значок Pixel IMS X). Тогда «монохромный» становится явным выбором, а не случайностью обоев.
- Вариант Б: фирменный цвет приложения (один seed-цвет, схема строится из него).
В обоих случаях фиолетовый шаблон из `Color.kt` уходит.

### Шаги

#### Шаг 1. Хранение
- `SettingsRepository`: `var colorMode: ColorMode` (`KEY_COLOR_MODE = "color_mode"`, строка `system`/`app`, по умолчанию `system`), запись через `apply()`.
- В экспорт/импорт **не включать**: файл переносит настройки SIM между устройствами (`settingsToJson` пишет только `slots`), `autoApplyEnabled` туда тоже не входит. Внешний вид — свойство устройства. `EXPORT_VERSION` и `parseSettingsJson` не меняются.
- `LegacyMigration.importExport` тоже не трогает.

#### Шаг 2. Тема без вспышки при запуске
- Чистая функция `fun resolveColorMode(saved: ColorMode, sdkInt: Int): Boolean` (true = системные цвета): `SYSTEM` и `sdkInt >= 31`.
- `HomeActivity.onCreate`: до `setContent` прочитать `repo.colorMode` синхронно (одна строка из маленького файла настроек, ~1–2 мс) и держать её в `mutableStateOf`, чтобы переключение применялось без пересоздания Activity.
- `EnableVoLTETheme(dynamicColor = ...)` получает значение параметром; значение по умолчанию `true` убрать, чтобы превью и экран не расходились молча.
- XML-тема окна: заменить на `Theme.Material3.DayNight.NoActionBar` (уже в `com.google.android.material` 1.13) с `android:windowBackground` = нейтральный `?attr/colorSurface`. Тогда до первого кадра виден нейтральный фон, а не фиолетовая полоса, при любом режиме. Цвета `purple_*`/`teal_*` из `colors.xml` удалить.
- Не вызывать `DynamicColors.applyToActivitiesIfAvailable`: Compose берёт цвета сам, XML-тема отвечает только за фон до первого кадра.

#### Шаг 3. Переключатель в интерфейсе
- `pages/Home.kt`: новый раздел «Внешний вид» перед «Автоматизацией» (`HeaderText` + `BooleanPropertyView` «Системные цвета» с подсказкой). Показывать только при `VERSION.SDK_INT >= VERSION_CODES.S`.
- Нажатие: записать в `SettingsRepository` и обновить состояние, поднятое из `HomeActivity` (лямбда или `CompositionLocal`). Тема перерисуется сразу.

#### Шаг 4. Жёстко заданные цвета
- `pages/Diagnostics.kt:157-158`: `Color(0xFF2E7D32)` (успех) и `Color(0xFFB26A00)` (предупреждение) не зависят от схемы и в тёмной теме плохо читаются. Заменить на цвета схемы: успех — `primary`/`tertiary`, предупреждение — `tertiary` или своя пара `success`/`warning` в расширенной схеме (`CompositionLocal`), с вариантами для светлой и тёмной темы.
- `ui/theme/Color.kt`: заменить `Purple*/PurpleGrey*/Pink*` палитрой `APP` (полные `lightColorScheme`/`darkColorScheme`, включая `surfaceVariant`, `primaryContainer`, `secondaryContainer`, которые используют `HomeActivity.kt:101`, `Editor.kt:466,503`, `Config.kt:869`).
- `HomeActivity.kt:235,242,254,262`: верхняя панель `primary`/`onPrimary` подходит обеим палитрам, менять не нужно. Если выбран вариант А, проверить контраст `onPrimary` на сером `primary`.
- Остальные экраны берут цвета из `MaterialTheme.colorScheme` — правок не нужно.

#### Шаг 5. Строки
`values/strings.xml`, `values-ja/strings.xml`, `values-zh-rCN/strings.xml`:

| Ключ | en | ja | zh-rCN |
| --- | --- | --- | --- |
| `appearance` | Appearance | 外観 | 外观 |
| `use_system_colors` | Use system colors | システムの色を使用 | 使用系统颜色 |
| `use_system_colors_hint` | Follow the wallpaper colors (Material You). Off: the app's own palette. | 壁紙の色に合わせます（Material You）。オフ：アプリ独自の配色。 | 跟随壁纸颜色（Material You）。关闭：使用应用自带配色。 |

Японский и китайский переводы машинные, как и прежние; переводы и так отстают (179 строк против 202).

#### Шаг 6. Тесты
- `ColorModeTest`: `resolveColorMode` — `SYSTEM` на 31+ → true, `SYSTEM` на 30 → false, `APP` на любой версии → false; неизвестная строка в настройках → `SYSTEM`.
- `SettingsJsonTest`: экспорт не содержит `color_mode`, импорт файла с лишним полем `colorMode` не падает (на будущее).
- На устройстве: переключить режим, проверить светлую и тёмную тему, холодный старт без фиолетовой вспышки, экран «Диагностика» (значки ✓/!), «Режим эксперта» (липкий заголовок).

#### Сделано по части 2 (2026-12-05, ветка `feat/color-mode`)
Пользователь выбрал вариант А, монохромную палитру. Отличия от плана:
- Вместо перечисления `ColorMode` — `Boolean` `SettingsRepository.useSystemColors` (ключ `use_system_colors`, по умолчанию `true`): вариантов два. В экспорт не входит.
- Чистые функции `useDynamicColor(useSystemColors, sdkInt)` и `supportsDynamicColor(sdkInt)` в `ui/theme/ColorMode.kt`, тест `ColorModeTest` (4 теста). Проверка экспорта не понадобилась: `settingsToJson` пишет только `slots`.
- Палитра задаёт все роли, включая `surfaceContainer*`: их значения по умолчанию в Material 3 фиолетовые (нижняя панель, диалоги, дорожки переключателей).
- `values-night/themes.xml` удалён, тема окна одна (`Theme.Material3.DayNight.NoActionBar`), фон окна — `window_background` в `values/colors.xml` и `values-night/colors.xml`.
- Проверено пользователем на Pixel 11 Pro XL: переключение в обе стороны, светлая и тёмная тема, запуск без вспышки, «Диагностика».

## Общие правила для исполнителя
- Ветки: `perf/config-snapshot` (часть 1, шаги 1–4), `feat/color-mode` (часть 2), `build/r8` (часть 1, шаг 5) — отдельно, R8 последним.
- Незакоммиченное изменение `gradle/wrapper/gradle-wrapper.properties` не трогать и не коммитить.
- Перед каждым коммитом: `./gradlew ktlintCheck testDebugUnitTest assembleDebug`.
- После шагов 1–2 части 1 снять замеры из раздела «Проверка на устройстве» и записать в PR до/после.
