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
