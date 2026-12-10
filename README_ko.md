[English](README.md) | [한국어](README_ko.md)

# Android TV Bus Board

설정한 요일·시각에 프로젝터를 Sleep 상태에서 자동으로 깨워, 지정한 정류장(`arsId`)과 2개 노선(`busRouteId`)의 실시간 버스 위치 및 초 단위 도착 남은 시간을 동시에 띄워주는 Android TV 풀스크린 버스 현황판 앱입니다.

---

## 주요 기능

- **평일 08:50 자동 기상 (`WakeScheduler` + `WakeUpReceiver`)**:
  - `AlarmManager.setAlarmClock`으로 월~금 `08:50:00` 정각 알람을 자동 예약합니다.
  - `ACQUIRE_CAUSES_WAKEUP` WakeLock으로 화면을 깨우고 풀스크린 현황판을 즉시 실행합니다.
- **2개 노선 동시 공통 노선도 (`BusBoardView`)**:
  - 두 노선의 정류장 목록을 서울시 버스 API로 동적 조회해 합류 정류장을 자동 계산하고, 실시간 버스 위치를 동시에 표시합니다.
- **초 단위 카운트다운 및 위치 보간 (`BusApiClient`)**:
  - 서울시 버스 API(`ws.bus.go.kr`)에서 설정한 `arsId` 및 2개 `busRouteId`를 폴링하고, 매 프레임 남은 시간(`분:초`)과 버스 위치를 부드럽게 보간합니다.

---

## 설정

`src/com/obtuse/busboard/Secrets.java`를 생성해 공공데이터포털(`data.go.kr`) 서울시 버스 API 키를 설정한 뒤, 앱 내 설정 서랍에서 `arsId`와 노선 ID를 입력하세요:
```java
private static final String SERVICE_KEY = "YOUR_API_KEY";
```
