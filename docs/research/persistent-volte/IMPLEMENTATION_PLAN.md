# Реализация

`PersistentVoLteManager` и постоянная запись **не реализуются**: прошивка отклоняет `persistent=true`. Все записи CarrierConfig остаются временными. Рабочий путь на Pixel 11 — автозапуск Shizuku и `AutoApplyWorker`.

Сделано в ветке `fix/persistent-volte-imsstack`:

| Что | Где |
|---|---|
| Поддержка opt-in трёх видов: Shannon — ожидается, AOSP ImsStack — нет, неизвестный стек — неизвестно | `PersistentVoLte.kt` |
| Включить opt-in на ImsStack нельзя: ничего не пишется, результат `BrokerResult.UNSUPPORTED`, а не `OK` | `Moder.setPersistentVoLTE` |
| Автоприменение не включает и не снимает opt-in на ImsStack | `AutoApplyWorker.ensurePersistentVoLTE` |
| Включённый раньше opt-in: «Вернуть исходное значение VoLTE» при наличии копии, иначе обычный выключатель | `Config.kt`, `Moder.restoreOriginalOptIn` |
| Для неизвестного стека текст без обещания, что VoLTE заработает до запуска Shizuku | `persistent_volte_unknown` |
| На Pixel 11 текст объясняет, зачем нужны автозапуск Shizuku и автоприменение | `persistent_volte_unsupported` |
| Раздельно: VoLTE в CarrierConfig, регистрация IMS и её транспорт, голос MMTEL через LTE | `VoLteStatus.kt`, вкладка «Главная» |
| Приход Shizuku или разрешения сразу запускает автоприменение, не дожидаясь паузы между повторами (до 5 часов) | `AutoApplyWorker.enqueueWhenReady` |
| Проверка регистрации IMS для журнала больше не задерживает запись на следующую SIM (было до 40 с) | `AutoApplyWorker.applySettings` |

Поведение Shannon не менялось. «Звонки по 4G» при возврате opt-in на ImsStack не трогается: исходное значение может быть «выключено», и вместе с ним выключился бы работающий VoLTE.

Не проверено: звонки на Pixel 6–10 на одном opt-in после reboot.
