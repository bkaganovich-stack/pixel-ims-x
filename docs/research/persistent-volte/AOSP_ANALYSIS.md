# Исходники и прошивка

Код прошивки получен дизассемблированием `TeleService.apk` и `ImsStack.apk`, снятых с этого Pixel 11. Сами APK в репозиторий не добавлены.

## Постоянный override

Механизм из гипотезы существует: `mPersistentOverrideConfigs`, запись в XML с суффиксом `-override` и чтение в `EVENT_DO_FETCH_DEFAULT` после загрузки. При сборке конфигурации он накладывается поверх стандартной.

Но перед записью стоит проверка `secureOverrideConfig()`:

1. вызов от uid shell отклоняется: `overrideConfig cannot be invoked by shell`;
2. `persistent && isUserBuild() && !isSystemApp()` отклоняется: `overrideConfig with persistent=true only can be invoked by system app`.

`isSystemApp()` смотрит `FLAG_SYSTEM` / `FLAG_UPDATED_SYSTEM_APP` у пакетов вызывающего uid. Права shell, делегированные через Shizuku, uid не меняют.

| Источник | Запрет persistent |
|---|---|
| ветка `master` (ссылка из задачи) | нет |
| `android16-release`, `android16-qpr1-release` | нет |
| `android16-qpr2-release`, `android17-release`, `android17-qpr2-release` | есть |
| **прошивка Pixel 11** | **есть** |

Ветка `master` отстаёт от выпускаемых версий, поэтому по ней гипотеза выглядит рабочей. Старые ветки не равны прошивкам Pixel с теми же версиями: запрет мог прийти и с патчем безопасности.

## ImsStack

В прошивке `ServiceCaps.updateServiceCapabilities()` вычисляет VoLTE как «поддержка устройством И `carrier_volte_available_bool`». `VOIMS_OPT_IN_STATUS` встречается в Java-коде один раз и в этом решении не участвует. В исходниках AOSP нативная проверка `AosServiceAvailableCellular::CheckServiceAvailable()` блокирует сотовую регистрацию при том же условии; нативная библиотека прошивки не проверялась.

## Другие пути

| Путь | Почему не подходит |
|---|---|
| `cmd phone cc set-value -p` | только root и только не `user`-сборка |
| Приложение оператора (`CarrierService`) | нужны carrier privileges: сертификат на SIM или в конфигурации оператора |
| Тестовое правило carrier privileges | хранится в полях процесса, reboot не переживает; без него кеш приложения оператора не читается |
| VoIMS opt-in | сохраняется, но ImsStack его не учитывает |
| Системное приложение | нужны изменение раздела и разблокированный загрузчик |

Обход проверки `isSystemApp()` через уязвимости не рассматривался: это ограничение безопасности платформы, введённое намеренно.

## OTA

При смене `Build.FINGERPRINT` `clearCachedConfigForPackage(null)` удаляет все файлы `carrierconfig-*`, в том числе `-override`. Даже разрешённый постоянный override не пережил бы OTA.
