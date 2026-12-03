# План: перенос пяти функций из pixel-ims-apn-tuner в Pixel IMS X

Дата: 2026-12-03. Основание: разбор релизов pixel-ims-apn-tuner 1.0.5–1.0.9 (коммиты `4885a09..556b166`).
Порядок выполнения: **1 → 4 → 5 → 2 → 3** (номера – из разбора). Переносим идеи и ключи CarrierConfig, а не код: у них Java, свой ADB-транспорт и нет тестов.

## Общие правила для исполнителя

- Ветка `feature/tuner-port` от `main`. Один пункт – один коммит (или PR), в сообщении коммита номер пункта.
- В рабочем дереве уже есть незакоммиченное изменение `gradle/wrapper/gradle-wrapper.properties`. Не трогать и не включать в коммиты.
- Сборка требует патченый `android.jar` (см. `CLAUDE.md`). Перед каждым коммитом: `./gradlew ktlintCheck testDebugUnitTest assembleDebug`.
- Kotlin namespace остаётся `dev.bluehouse.enablevolte`. Новый код – в этом же пакете.
- Имена ключей брать из констант `CarrierConfigManager` / `CarrierConfigManager.ImsSs` / `ImsSms` и проверять по `compileSdk 36`. Строковый литерал – только если константы нет, с комментарием, откуда ключ.
- Все обращения к телефонии на запись идут через `BrokerQueue` (как `writeVoImsOptIn`, `writeCrossSimUserFlag`), иначе после патча безопасности 2025-10 запись отклоняется.
- Строки интерфейса: `values/strings.xml` (английский) + `values-ja` + `values-zh-rCN`. Если перевода нет, оставить английский текст в обоих, не выдумывать.
- Новые поля `SubscriptionSettings` добавлять с безопасным значением по умолчанию и поддержать в `exportToJson()` / `importFromJson()`: старый экспорт без поля должен импортироваться без ошибок.
- Для логики, которую можно проверить без устройства, – чистые функции и юнит-тесты в `app/src/test/...`. `Bundle` в JVM-тестах не работает, поэтому функции возвращают `Map<String, Any>`, а в `Bundle` перекладываются в одном адаптере.
- Ручные проверки на устройстве ниже помечены «Проверка на устройстве». Их выполняет человек. Пункт считается готовым только после неё.

---

## Пункт 1. Определение IMS-стека

**Цель.** Знать во время работы, какой IMS-стек на телефоне: Shannon (Pixel 6–10) или AOSP ImsStack на MediaTek (Pixel 11). Пункт ничего не меняет в применяемых настройках. Он нужен как основа: функции, специфичные для Shannon, в будущем показываются только при `SHANNON`.

**Шаги.**
1. Новый файл `ImsStack.kt`:
   - `enum class ImsStack { SHANNON, AOSP_IMSSTACK, UNKNOWN }`;
   - чистая функция `detectImsStack(packageExists: (String) -> Boolean, fileExists: (String) -> Boolean): ImsStack`:
     - `com.shannon.imsservice` установлен → `SHANNON`;
     - иначе есть `/system_ext/priv-app/ShannonIms/ShannonIms.apk`, `/system/priv-app/ShannonIms/ShannonIms.apk` или `/product/priv-app/ShannonIms/ShannonIms.apk` → `SHANNON`;
     - иначе `com.android.imsstack` установлен → `AOSP_IMSSTACK`;
     - иначе `UNKNOWN`;
   - `object ImsStackDetector { fun get(context: Context): ImsStack }` с кешем на процесс (`lazy`/`@Volatile`), обёртка над `PackageManager.getPackageInfo` и `File.exists()`.
2. `AndroidManifest.xml`, блок `<queries>`: добавить `<package android:name="com.shannon.imsservice" />` и `<package android:name="com.android.imsstack" />` с комментарием «определение IMS-стека, см. ImsStack.kt».
3. Показать результат в `pages/Diagnostics.kt` строкой «IMS stack: Shannon / AOSP ImsStack (MediaTek) / Unknown».
4. Писать результат в `BootLog` при автоприменении (одна строка за загрузку).
5. Правило по умолчанию, зафиксировать в KDoc: `UNKNOWN` трактуется как «не Shannon». Функции только для Shannon при `UNKNOWN` не показываются.

**Тесты.** `ImsStackTest.kt`: четыре ветки `detectImsStack` (пакет Shannon, только файл Shannon, только imsstack, ничего).

**Проверка на устройстве.**
- Pixel 6–10: в диагностике `Shannon`.
- Pixel 11: в диагностике `AOSP ImsStack`. Имя пакета `com.android.imsstack` взято у pixel-ims-apn-tuner и нами не проверено. Сначала проверить `adb shell pm list packages | grep -i ims`. Если имя другое, поправить константу.

---

## Пункт 4. Фильтр спутниковых SIM

**Цель.** Не показывать и не настраивать спутниковый eSIM-профиль (Skylo, Pixel 9–11, Android 15+). Сейчас «применить ко всем» и автоприменение могут записать в него настройки.

**Шаги.**
1. В `Utils.kt` расширение `SubscriptionInfo.isNonTerrestrialOnly(): Boolean`: на `SDK_INT >= 35` вызвать `isOnlyNonTerrestrialNetwork()` (через рефлексию, если метод недоступен при компиляции), при любой ошибке `false`.
2. `CarrierModer.subscriptions`: отфильтровать такие подписки. Это единая точка для `HomeActivity`, `AutoApplyWorker` и экспорта.
3. `CarrierModer.getActiveSubscriptionInfoForSimSlotIndex`: вернуть `null`, если подписка только спутниковая (её используют QS-плитки).
4. Залогировать в `BootLog` факт пропуска (subId, без ICCID).

**Тесты.** Логику фильтра вынести в функцию над списком с предикатом и покрыть тестом. Вызов `SubscriptionInfo` тестом не покрывается.

**Проверка на устройстве.** Pixel 9 или новее со спутниковым профилем: `adb shell dumpsys isub` показывает NTN-подписку, а в приложении, QS-плитках и логе автоприменения её нет.

---

## Пункт 5. Режим Wi-Fi-звонков по умолчанию

**Цель.** Убрать ситуацию «VoWiFi включён, но не работает», когда режим Wi-Fi-звонков по умолчанию «предпочитать мобильную сеть».

**Важно: сначала проверить предпосылку.** pixel-ims-apn-tuner читает режим через `getVoWiFiModeSetting()` и, если значение не в 0..2, пишет `WIFI_PREFERRED`. Но, насколько известно, `getVoWiFiModeSetting()` при незаданном `siminfo.wfc_ims_mode` возвращает режим оператора по умолчанию, а не `-1`. Тогда их код просто записывает значение оператора, и заявленного эффекта нет. Это нужно проверить на устройстве до реализации:
```
adb shell content query --uri content://telephony/siminfo --projection _id:wfc_ims_mode:wfc_ims_roaming_mode
```

**Предлагаемая реализация (без записи в siminfo).**
0. Новый файл `ImsExtrasConfig.kt` с чистой функцией `buildImsExtras(settings: SubscriptionSettings, sdk: Int): Map<String, Any>`. `applyAllSettings` перекладывает её результат в `Bundle` одним циклом. Сюда же потом добавляются ключи из пунктов 2 и 3.
1. Новое поле `SubscriptionSettings.preferWifiCallingByDefault: Boolean = true`.
2. В `applyAllSettings`, если `voWiFiEnabled && preferWifiCallingByDefault`: записать `KEY_CARRIER_DEFAULT_WFC_IMS_MODE_INT = WIFI_MODE_WIFI_PREFERRED`, а при `voWiFiEnabledWhileRoaming` ещё и `KEY_CARRIER_DEFAULT_WFC_IMS_ROAMING_MODE_INT`. Это меняет только значение по умолчанию. Выбор, который пользователь сделал в настройках SIM, хранится в `siminfo` и сохраняется.
3. Если проверка выше покажет, что на Pixel значение по умолчанию игнорируется, тогда запасной вариант: через `ITelephony` (`getVoWiFiModeSetting` / `setVoWiFiModeSetting`, проверить наличие в `android-hidden-api`) в `BrokerQueue` писать `WIFI_PREFERRED`, только если сырое `siminfo.wfc_ims_mode` (через уже существующий `rawSubscriptionProperty`) равно `-1`.
4. Переключатель в разделе VoWiFi на `pages/Config.kt`: «Prefer Wi-Fi calling by default».
5. Обновить `matchesSettings`, экспорт и импорт.

**Тесты.** `ImsExtrasConfigTest.kt`: ключи режима появляются только при `voWiFiEnabled`, ключ для роуминга только при `voWiFiEnabledWhileRoaming`.

**Проверка на устройстве.** На SIM без ручного выбора режима после применения в «Звонки через Wi-Fi» стоит «Предпочитать Wi-Fi». На SIM с ручным выбором «Мобильная сеть» выбор не изменился.

---

## Пункт 2. USSD через IMS

**Цель.** USSD-запросы (`*100#`) работают через IMS на 4G/5G/VoWiFi, с запасным переходом на 3G/2G.

**Шаги.**
1. Ключи добавляются в `buildImsExtras` (создана в пункте 5).
2. Новое поле `SubscriptionSettings.ussdOverIms: Boolean? = null`. `null` значит «не управляем»: ключи не пишутся. Это обязательно: иначе автоприменение у существующих пользователей запишет `0` и ухудшит операторов, у которых в штатном профиле уже `1`.
3. При `true`: `KEY_CARRIER_USSD_METHOD_INT = USSD_OVER_IMS_PREFERRED` (1) и `ImsSs.KEY_NETWORK_INITIATED_USSD_OVER_IMS_SUPPORTED_BOOL = true`. При `false`: `KEY_CARRIER_USSD_METHOD_INT = USSD_OVER_CS_PREFERRED` (0). Значение `USSD_OVER_IMS_ONLY` (3) **не использовать никогда**: оно отключает запасной канал через 3G/2G. Ключи только при `sdk >= 31`.
4. Переключатель в `feature_toggles` на `pages/Config.kt`: «USSD over IMS (4G / Wi-Fi, 3G fallback)». Начальное состояние берётся из действующего конфига (`moder.getIntValue(KEY_CARRIER_USSD_METHOD_INT) == 1`). Первое нажатие переводит поле из `null` в `true`/`false`.
5. Обновить `matchesSettings` (сравнивать, только если поле не `null`), экспорт и импорт.

**Тесты.** `ImsExtrasConfigTest.kt`: `null` → ключей нет; `true` → `1` и флаг сети; `false` → `0`; значение `3` не встречается ни в одной ветке; при `sdk < 31` ключей нет.

**Проверка на устройстве.** На LTE: `adb shell dumpsys carrier_config | grep -i ussd` показывает `1`. Запрос `*100#` проходит, в `logcat` видно USSI через IMS. В режиме «только 3G» (если доступен) запрос тоже проходит.

---

## Пункт 3. SMS через IMS

**Цель.** SMS идут через IMS на LTE/NR (и Wi-Fi при включённом VoWiFi), при ошибке повторяются через CS.

**Шаги.**
1. Новое поле `SubscriptionSettings.smsOverIms: Boolean? = null`, тот же принцип «`null` = не управляем».
2. В `buildImsExtras` при `true` (и `sdk >= 31`):
   - `ImsSms.KEY_SMS_OVER_IMS_SUPPORTED_BOOL = true`;
   - `ImsSms.KEY_SMS_CSFB_RETRY_ON_FAILURE_BOOL = true`;
   - `ImsSms.KEY_SMS_OVER_IMS_SUPPORTED_RATS_INT_ARRAY` = `[EUTRAN, NGRAN]` из `AccessNetworkConstants.AccessNetworkType`, плюс `IWLAN`, если `voWiFiEnabled`.
   - pixel-ims-apn-tuner пишет ещё `carrier_supports_ims_sms_bool`. Проверить, есть ли такой ключ в `CarrierConfigManager` для `compileSdk 36`. Если нет, не писать.
3. При `false`: `KEY_SMS_OVER_IMS_SUPPORTED_BOOL = false`, остальные ключи не писать.
4. Переключатель «SMS over IMS (CS retry on failure)» рядом с USSD, начальное состояние из действующего конфига.
5. Обновить `matchesSettings`, экспорт и импорт.

**Ограничение для Pixel 6–10.** Ключи `imssms.*` читает IMS-сервис. Shannon, по данным pixel-ims-apn-tuner, использует AOSP-конфигурацию IMS только в отдельном режиме. Значит, на Pixel 6–10 эффект может отсутствовать. Пока не подтверждено на устройстве, под переключателем при `ImsStack.SHANNON` показывать короткую пометку «may have no effect on this device». Это первое практическое использование пункта 1.

**Тесты.** `ImsExtrasConfigTest.kt`: `IWLAN` в списке только при `voWiFiEnabled`; при `false` нет ключей RAT и повтора; при `null` нет ничего.

**Проверка на устройстве.** На Pixel 11 и на Pixel 6–10 отдельно: `dumpsys carrier_config | grep -i imssms` показывает значения. SMS отправляется при зарегистрированном IMS, в `logcat` видно отправку через IMS. На Pixel 6–10 записать, есть ли эффект, и по результату убрать или оставить пометку.

---

## Завершение

1. Версия: `versionCode 26`, `versionName "2.1.0"` в `app/build.gradle`.
2. README (`README.md` и `README.en.md`), раздел «Возможности этого форка»: строки про IMS-стек в диагностике, фильтр спутниковых SIM, Wi-Fi-звонки по умолчанию, USSD и SMS через IMS (с оговоркой для Pixel 6–10).
3. `docs/compatibility-chart*.md`: колонки результатов проверки пунктов 2, 3 и 5 по моделям.
4. Регрессия на устройстве перед релизом: выдача доступа в Shizuku, применение настроек, автоприменение после перезагрузки, сброс, экспорт и импорт настроек (включая импорт файла от 2.0.0), QS-плитки.

## Вне этого плана

- База операторов и APN из pixel-ims-apn-tuner, параметры XCAP/BSF и MVNO (пункт 7 разбора).
- Защитные настройки SIP (пункт 6 разбора): отдельно, только по данным базы или под переключателем.
- `ims.sa_disable_policy_for_emergency_int = 0`: не переносим.
- R8 и уменьшение размера APK: отдельная задача.
