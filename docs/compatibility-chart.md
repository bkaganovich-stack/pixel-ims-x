# 통신사 별 호환성 정리

저의 경험 및 Discussions / 타 채널을 통해 보고된 해당 패치의 통신사별 적용 여부에 대해 정리합니다.

## 면책 조항

이 차트에서의 호환성은 실제 동작을 보증하지 **않습니다**. 작동 여부는 통신사 혹은 구글의 변경 사항에 따라 얼마든지 변경될 수 있으며, 그런 경우에 원 제작자는 일체의 작동을 보증할 수 없습니다. 이 패치는 대체 수단일 뿐입니다. VoLTE, Wi-Fi Calling 및 기타 앱에서 제공하는 다른 기능의 정식 호환 여부는 통신사 혹은 구글에게 문의하세요.  
이 차트에 통신사가 등재되어 있지 않다고 하여 패치가 작동하지 않는 것은 아닙니다. 만약 목록에 등재된 통신사 외의 통신사에서 작동이 확인될 경우 Discussions -> Carrier-specific Experiences에 글을 남겨 주시거나 PR을 작성하여 이 문서를 업데이트 해 주세요.

| 대륙   | 국가 (MCC)       | 이동통신사명 (MNC) | VoLTE 작동 여부 | Wi-Fi Calling 작동 여부    | 비고                                                                                                                                                                     |
| ------ | ---------------- | ------------------ |------------| -------------------------- |------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 아시아 | 대한민국 (450)   | SKT (05)           | △           | 통신사에서 서비스하지 않음 | OMD를 `OMD 기타LTE핸드셋_VOLTE` 혹은 `OMD Default5G` 로 등록할 경우 IMS는 활성화되나 불안정한 상태                                                                                               |
| 아시아 | 대한민국 (450)   | LG U+ (06)         | O          | 통신사에서 서비스하지 않음 | OMD 등록을 해제하여야 작동                                                                                                                                                       |
| 아시아 | 대한민국 (450)   | KT (08)            | △     | 통신사에서 서비스하지 않음 | Pixel 6 / 6 Pro / 6A 모델에 한해, OMD를 `PTA_VOLTE` 로 등록할 경우, 수신 정상 작동. 유선전화(114, 070, 1544 동)와 KT로의 발신은 정상적이나, SKT 혹은 LG U+로의 발신 시 통화 불가한 노이즈 발생. 통화중 대기 후 재개 시 일부 정상 통화 가능 |
| 아시아 | 방글라데시 (470) | Grameenphone (01)  | O          | ?                          | [링크 참조](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-4940003)                                                                       |
| 북중미 | 멕시코 (334)     | Movistar (03)      | O          | ?                          | [링크 참조](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-5014817)                                                                       |
| 북중미 | 멕시코 (334)     | Newww (140)        | O          | ?                          | 기기 등록 필요, [링크 참조](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-4988569)                                                             |
| 유럽   | 불가리아 (284)   | Yettel (05)        | O          | 통신사에서 서비스하지 않음 | [링크 참조](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-5012767)                                                                       |
| 유럽   | 폴란드 (260)     | Orange PL (03)     | O          | O                          | [링크 참조](https://github.com/kyujin-cho/pixel-volte-patch/issues/17)                                                                                                     |
| 유럽   | 폴란드 (260)     | Plus (01)          | O          | O                          | [링크 참조](https://github.com/kyujin-cho/pixel-volte-patch/issues/17)                                                                                                     |
| 유럽   | 폴란드 (260)     | Play (06)          | O          | O                          | APN을 ims로 설정 필요, [링크 참조](https://github.com/kyujin-cho/pixel-volte-patch/issues/17)                                                                                    |
| 유럽   | 루마니아 (226)   | Vodafone (01)      | O          | O                          | [링크 참조](https://github.com/kyujin-cho/pixel-volte-patch/discussions/6)                                                                                                 |
| 유럽   | 루마니아 (226)   | Orange RO (10)     | O          | O                          | [링크 참조](https://github.com/kyujin-cho/pixel-volte-patch/discussions/6)                                                                                                 
| 오세아니아          | 뉴질랜드  (530)       | Spark NZ (05) | O          | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-4940003)                                                                   |

## Pixel IMS X 2.1.x 기능 – 모델별 확인 결과

USSD over IMS, SMS over IMS, Wi-Fi 통화 기본 모드에 대한 기기별 확인 결과입니다. `?` 는 아직 확인되지 않음을 뜻합니다. 결과는 모델, 통신사, Android 빌드와 함께 알려 주세요.

| 모델                          | IMS 스택        | USSD over IMS | SMS over IMS | Wi-Fi 통화 기본 우선 | 비고 |
| ----------------------------- | --------------- | ------------- | ------------ | -------------------- | ---- |
| Pixel 6 / 6 Pro / 6a          | Shannon         | ?             | ?            | ?                    |      |
| Pixel 7 / 7 Pro / 7a          | Shannon         | ?             | ?            | ?                    |      |
| Pixel 8 / 8 Pro / 8a          | Shannon         | ?             | ?            | ?                    |      |
| Pixel Fold                    | Shannon         | ?             | ?            | ?                    |      |
| Pixel 9 / 9 Pro / 9 Pro XL / 9 Pro Fold / 9a | Shannon | ?   | ?            | ?                    |      |
| Pixel 10 / 10 Pro / 10 Pro XL / 10 Pro Fold  | Shannon | ?   | ?            | ?                    |      |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | O             | O            | O                    | Pixel 11 Pro XL, `CP4A.261105.040.D1`. USSD: 응답 수신 확인. SMS: IMS로 발송되고 실패 시 CS 재시도가 동작함 (테스트 SIM에서는 네트워크가 IMS와 CS 모두에서 RP cause 21로 SMS를 거부함). Wi-Fi 통화: "Wi-Fi 우선"이 설정되며, SIM 설정에서 직접 고른 모드는 유지됨. |

## Pixel IMS X 2.2.0 기능 – 모델별 확인 결과

SIM 연동, 쓰기 확인, 자동 적용 알림은 IMS 스택과 관계없지만, SIM 연동을 위해서는 Shizuku를 통해 ICCID를 읽을 수 있어야 합니다. 읽을 수 없으면 로그에 `NoIdentity`가 표시되고 2.1.x와 같은 방식으로 동작합니다. `?` 는 아직 확인되지 않음을 뜻합니다.

| 모델                          | IMS 스택        | ICCID 읽기 (SIM 연동) | eSIM ICCID 읽기 | 비고 |
| ----------------------------- | --------------- | --------------------- | --------------- | ---- |
| Pixel 6 – 10 (전 모델)        | Shannon         | ?                     | ?               |      |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | 예                    | 예              | Pixel 11 Pro XL, `CP4A.261105.040.D1`, 2026-12-04: 물리 SIM(Partner IL)과 eSIM(MTS RU), 재부팅 후에도 인식됨. |

### 영상 통화(ViLTE) 코덱 테이블

2026-12-04, Pixel 11 Pro XL (`CP4A.261105.040.D1`, AOSP ImsStack), SIM 2개(Partner IL, MTS, 둘 다 영상 통화 켜짐)에서 `adb shell dumpsys carrier_config`로 확인: 플랫폼 기본값에 이미 영상 payload 테이블(`imsvt.video_codec_capability_payload_types_bundle` = `{imsvt.h264_payload_type_int_array=[99, 100]}`)이 있고, 두 통신사 프로필 모두 이를 덮어쓰지 않습니다. 따라서 테이블 누락 검사는 이 통신사들에서 경고를 내지 않으므로 2.2.0에는 포함하지 않았습니다. IMS 스택이 이 키를 실제로 읽는지는 확인하지 않았습니다(로그와 함께 영상 통화가 필요).

## Pixel IMS X 2.2.1 IMS 재시작 간격 제한 – 모델별 확인 결과

AOSP ImsStack에서는 한 슬롯의 IMS를 약 1초 이내에 두 번 재시작하면 재부팅 전까지 IMS를 통한 SMS가 동작하지 않습니다(`ImsSmsImpl.sendSms failed: mSmsTL is null`). 2.2.1부터는 모든 재시작이 이전 재시작 후 2.2초가 지날 때까지 기다리고, 대기 중인 재시작이 있으면 새 요청은 그 재시작에 합쳐집니다. 열: 재시작 간격이 2.2초 이상 유지되었는지(`CarrierModer` 로그의 `waited`, `joined pending`), 이후 IMS가 다시 등록되었는지, logcat에 `mSmsTL`이 나타나지 않았는지. `?` 는 아직 확인되지 않음을 뜻합니다. 가능하면 SMS를 보낸 뒤 결과를 알려 주세요.

| 모델                          | IMS 스택        | 재시작 간격 ≥ 2.2초 | IMS 재등록 | `mSmsTL` 없음 | 비고 |
| ----------------------------- | --------------- | ------------------- | ---------- | ------------- | ---- |
| Pixel 6 – 10 (전 모델)        | Shannon         | ?                   | ?          | ?             | SMS 문제는 ImsStack에서만 확인됨. 이 모델에서는 스위치가 계속 적용되는지, 탭 후 재시작이 약 2.5초 안에 일어나는지 확인. |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | 예                  | 예         | 예            | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-04, Wi-Fi로 등록된 eSIM(MTS RU). VoLTE 후 0.5초 뒤 VoNR: 재시작 1회. 스위치 직후 Restart IMS: 2.2초 간격(`waited 1173 ms`). Restart IMS 3회 연속: 재시작 2회(`waited 2067 ms`, `joined pending`). 재부팅 후 자동 적용: 두 SIM 모두 적용, MTS는 8초 후 재등록. 미확인: SMS 발송, 빠른 설정 타일, *Reset all settings*. |

## Pixel IMS X 2.3.0 R8 빌드와 시스템 색상 – 모델별 확인 결과

2.3.0은 통신 동작을 바꾸지 않지만, R8로 축소한 첫 릴리스 빌드입니다. 이로 인한 문제는 실행 중에만, 시스템을 이름으로 호출하는 경로에서 나타납니다: Shizuku, 적용 및 쓰기 확인, 빠른 설정 타일, 재부팅 후 자동 적용. **Use system colors**(Home → Appearance)는 Android 12 이상이 필요하며, 지원되는 모든 Pixel이 해당됩니다. `?` 는 아직 확인되지 않음을 뜻합니다. 모델과 Android 빌드와 함께 결과를 알려 주세요.

| 모델                          | IMS 스택        | 적용 및 확인 | 빠른 설정 타일 | 재부팅 후 자동 적용 | 시스템 색상 스위치 | 비고 |
| ----------------------------- | --------------- | ------------ | -------------- | ------------------- | ------------------ | ---- |
| Pixel 6 – 10 (전 모델)        | Shannon         | ?            | ?              | ?                   | ?                  |      |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | 예           | 예             | 예                  | 예                 | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-05, 2.2.1 위에 R8 빌드 설치: Shizuku, SIM·설정 덤프·전문가 모드 화면, 내보내기와 가져오기, 업데이트 확인, 부팅 로그도 동작함. 색상 스위치는 같은 테마 코드의 사전 빌드에서 확인함. |

## Pixel IMS X 2.3.2 AGP 9 빌드 – 모델별 확인 결과

2.3.2는 앱 코드를 바꾸지 않습니다. Gradle 9.9와 Android Gradle Plugin 9.5로 빌드되었고, 이 버전의 R8은 이전 2.3.x와 다르게 코드와 리소스를 축소합니다. 그래서 2.3.0 표의 실행 중 경로를 다시 확인했습니다. 릴리스는 Android 16 에뮬레이터에서 자동 릴리스 검사(서명, 강제 바이트코드 검증, 실행)도 통과했습니다. `?` 는 아직 확인되지 않음을 뜻합니다. 모델과 Android 빌드와 함께 결과를 알려 주세요.

| 모델                          | IMS 스택        | 적용 및 확인 | 빠른 설정 타일 | 재부팅 후 자동 적용 | 비고 |
| ----------------------------- | --------------- | ------------ | -------------- | ------------------- | ---- |
| Pixel 6 – 10 (전 모델)        | Shannon         | ?            | ?              | ?                   |      |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | 예           | 예             | 예                  | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-07. 2.3.1 위에 설치. 강제 바이트코드 검증 오류 없음, 실행 123 ms. Shizuku, SIM·설정 덤프·전문가 모드 화면도 동작함. |

## Pixel IMS X 2.3.3 러시아어 인터페이스 – 모델별 확인 결과

2.3.3은 러시아어 번역을 추가하며 그 밖의 앱 코드는 바꾸지 않습니다. 릴리스는 Android 16 에뮬레이터에서 자동 릴리스 검사(서명, 강제 바이트코드 검증, 실행)를 통과했습니다. `?` 는 아직 확인되지 않음을 뜻합니다. 모델과 Android 빌드와 함께 결과를 알려 주세요.

| 모델                          | IMS 스택        | 적용 및 확인 | 빠른 설정 타일 | 재부팅 후 자동 적용 | 비고 |
| ----------------------------- | --------------- | ------------ | -------------- | ------------------- | ---- |
| Pixel 6 – 10 (전 모델)        | Shannon         | ?            | ?              | ?                   |      |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | 예           | 예             | 예                  | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-09. 2.3.2 위에 설치. 강제 바이트코드 검증 오류 없음. 러시아어 인터페이스, Shizuku, SIM 화면도 동작함. |

### 2.3.4

2.3.4는 일본어와 중국어 번역만 완성하므로 위의 2.3.3 표가 그대로 적용됩니다. Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-09: 2.3.3 위에 설치, 강제 바이트코드 검증 오류 없음, Shizuku, SIM 화면, 설정 적용, 빠른 설정 타일 동작함. 릴리스는 Android 16 에뮬레이터에서 자동 릴리스 검사를 통과했습니다.

## Pixel IMS X 2.4.0: VoLTE 고급 설정, 오류 보고서, SIM 교체 (기종별)

| 기종                          | IMS 스택        | 2.3.4 위에 설치 | 통신사 설정 변화 없음 | 비고 |
| ----------------------------- | --------------- | --------------- | --------------------- | ---- |
| Pixel 6 – 10 (전 모델)        | Shannon         | ?               | ?                     |      |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | 예              | 예                    | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-10, SIM 2개(물리 SIM, eSIM). 강제 바이트코드 검증 오류 없음. 업데이트 전후 두 슬롯의 `dumpsys carrier_config` 오버라이드가 동일함. VoLTE 고급 설정(버전 7번 누르기), 오류 보고서 카드, 빠른 설정 타일 동작함. SIM 교체 후 이전 카드 오버라이드 삭제는 아직 기기에서 확인하지 않음. |

## Pixel IMS X 2.4.1: 빠른 설정 타일 (기종별)

| 기종                          | IMS 스택        | 2.4.0 위에 설치 | 통신사 설정 변화 없음 | 비고 |
| ----------------------------- | --------------- | --------------- | --------------------- | ---- |
| Pixel 6 – 10 (전 모델)        | Shannon         | ?               | ?                     |      |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | 예              | 예                    | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-10, SIM 2개(물리 SIM, eSIM). 강제 바이트코드 검증 오류 없음. 업데이트 전후 두 슬롯의 `dumpsys carrier_config` 오버라이드가 동일함. 타일 4개 모두 실제 상태를 보여 줌(잠금 상태에서도). VoLTE 타일: 끄기와 켜기, 값이 카드 설정에 저장됨. IMS 타일: 패널을 닫은 상태에서 재시작한 후 실제 상태로 끝남. 확인하지 않음: 타일로 바꾼 후 재부팅, "Open the app" 경우. |

## Pixel IMS X 2.4.2: 통화 중 변경 없음, Backup calling (기종별)

| 기종                          | IMS 스택      | VoLTE 통화 중 자동 적용 | Wi-Fi 통화 중 자동 적용 | SIM 설정을 연 후 Backup calling 플래그 | 비고 |
| ----------------------------- | ------------- | ----------------------- | ----------------------- | -------------------------------------- | ---- |
| Pixel 10 Pro XL               | Shannon       | 통화 유지, 자동 적용은 대기 | ?                   | 켜진 상태 유지 (SIM 1개)               | `CP4A.261205.008.B3`, Android 17, 2026-12-15, SIM 1개. 2.3.4 위에 테스트 빌드 설치: 업데이트 전후 `dumpsys carrier_config` 오버라이드가 동일함. 설정이 이미 일치하여 통화 후 기록할 것이 없었음. |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack | 통화 유지, 통화 후 적용 | 통화 유지, 통화 후 적용 | 데이터 자동 전환이 꺼져 있으면 꺼짐, 켜져 있으면 유지 (SIM 2개) | Pixel 11 Pro XL, `CP4A.261205.008.B2`, Android 17, 2026-12-15, SIM 2개(물리 SIM, eSIM). 통화 중에는 아무것도 기록하지 않고 IMS도 다시 시작하지 않음. 통화 후 6초 만에 IMS가 다시 등록되고 SMS가 전송됨. 안내 문구와 버튼이 동작하며, 자동 전환을 켜면 안내가 사라짐. 서명된 2.4.2를 2.4.1 위에 설치해도 `dumpsys carrier_config` 오버라이드가 동일함. 내보내기, 초기화, 가져오기, VoLTE 타일이 동작함. 긴급 콜백 모드는 기기에서 확인하지 않음. |

### 2.4.3

2.4.3은 업데이트 확인만 변경하므로(사전 출시 버전을 더 이상 안내하지 않음) 위의 2.4.2 표가 그대로 적용됩니다.

### 2.4.4

2.4.4는 재부팅 후 자동 적용과 **홈**의 VoLTE 상태 표시를 변경합니다. `?`는 아직 확인되지 않음을 뜻합니다. 모델과 Android 빌드를 함께 알려 주세요.

| 모델                          | IMS 스택      | Shizuku를 늦게 시작     | 재부팅 후 SIM 2개       | 홈의 VoLTE 상태 | 비고 |
| ----------------------------- | ------------- | ----------------------- | ----------------------- | --------------- | ---- |
| Pixel 6 – 10 (기타)      | Shannon       | ?                       | ?                       | ?               | **Keep VoLTE on after reboot**만 켠 상태에서 재부팅 후 VoLTE 통화도 확인하지 않음. |
| Pixel 10 Pro XL               | Shannon       | ?                       | SIM 1개: Shizuku 시작 약 12초 후 적용 | ? | `CP4A.261205.008.B3`, Android 17, 2026-12-31, SIM 1개(beeline RU). 2.4.3 위에 설치했으며, 업데이트 전후와 재부팅 후 `dumpsys carrier_config` 오버라이드가 동일함. 부팅 약 20초 후, Shizuku가 시작되고 설정이 적용되기 전에 IMS가 LTE로 등록되고 음성을 사용할 수 있었음. 이후 자동 적용이 IMS를 다시 시작했고 12초 만에 LTE로 다시 등록됨. 통화와 **Keep VoLTE on after reboot**가 켜져 있었는지는 확인하지 않음. |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack | 3초 이내 적용, 다음 재시도 43초 전 | 서로 4초 이내 (이전 31초) | 예, Wi-Fi 등록 및 미등록 상태 | Pixel 11 Pro XL, `CP4A.261205.008.B2`, Android 17, 2026-12-31, SIM 2개, 같은 코드의 테스트 빌드. 서명된 2.4.4를 그 위에 설치해도 `dumpsys carrier_config` 오버라이드가 동일함. MTS에서는 `carrier_volte_available_bool` 하나로 VoLTE 통화가 가능함. Shizuku 권한을 취소한 뒤 다시 허용하는 경우와 원래 opt-in 값 복원은 확인하지 않음. |
