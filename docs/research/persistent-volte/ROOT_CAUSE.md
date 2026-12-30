# Причина: VoLTE включён, а звонок уходит в EDGE

Pixel 11 Pro XL, Android 17 `CP4A.261205.008.B2`, патч 2026-12-05, Pixel IMS X 2.4.3. SIM 1 — beeline (в роуминге), SIM 2 — МТС.

Переключатель VoLTE и служба IMS читают разные источники.

| Кто | Источник | После reboot без Shizuku |
|---|---|---|
| `ImsManager` (переключатель, запрос голоса) | VoIMS opt-in в базе подписок | сохраняется |
| `com.android.imsstack` (регистрация, звонки) | `carrier_volte_available_bool` из CarrierConfig | теряется |

В стандартной конфигурации МТС ключа нет. Его добавляет временный override приложения, а он живёт в памяти процесса телефонии. Без ключа ImsStack не регистрируется в IMS, и звонок идёт через CS.

Три отказа, которые нельзя смешивать:

- **Нет регистрации IMS** — это и происходит на МТС.
- **Нет голосовой capability** — запрос был (`Network=LTE, Capabilities=[voice sms ]` в 18:41:49), до его выполнения не дошло.
- **Отказ установления вызова через IMS** — не наблюдался: вызов сразу начинался в CS (`CSCALL_STARTED`).

Подробности: [DEVICE_RESULTS.md](DEVICE_RESULTS.md), [AOSP_ANALYSIS.md](AOSP_ANALYSIS.md).
