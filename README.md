# GSBOX 앱

https://gsbox.kr 을 앱 화면으로 보여주는 안드로이드 앱(Flutter 웹뷰)입니다.

## 파일 구성
- `lib/main.dart` — 앱 코드 (주소는 맨 위 `kHomeUrl`에서 바꿈)
- `pubspec.yaml` — 앱 이름·버전·사용 패키지
- `.github/workflows/build-apk.yml` — main에 올리면 APK 자동 빌드

## APK 받는 법
GitHub → Actions → 최신 "Build APK" 실행 → 아래 Artifacts의 `gsbox-apk` 다운로드

## GSBOX 앱 (build-apk-mobile.yml) — 위젯 포함
gsbox.kr 을 여는 앱 + 홈 화면 배치도 위젯. gsbox.kr/m 의 앱 설치 버튼이 받는 파일입니다.
- 소스: `widget-app/` (안드로이드 기본 API만 사용, 패키지 `kr.itit.webwidget`)
- 위젯 크기: 2×2 · 4×2 · 4×3 · 4×4 · 크게(스크롤). 위젯을 추가하면 배치도를 고르는 화면이 열림
  - gsbox.kr 관리자 › 배치도 위젯에서 만든 `?wk=` 주소를 불러오거나, 링크 주소를 붙여넣거나, 로그인 화면에서 영역을 직접 고름
- 빌드: `widget-app/build.sh` (Ubuntu: aapt apksigner zipalign android-sdk-platform-23 dalvik-exchange)
- 서명키: 저장소 Secrets `GSBOX_WIDGET_KEYSTORE`(base64) · `GSBOX_WIDGET_KEYSTORE_PASS` 가 있으면 Actions 가 소스로 빌드,
  없으면 `widget-app/GSBOX.apk` 를 그대로 배포. **키를 잃어버리면 기존 설치본에 업데이트가 안 되니 따로 보관**
- APK 받기(고정 주소): https://github.com/it7993it-alt/gsbox/releases/download/mobile-apk/GSBOX.apk
- 예전 Flutter 앱(패키지 `kr.gsbox.mobile`)과는 다른 앱이라, 예전 앱은 지우고 설치
