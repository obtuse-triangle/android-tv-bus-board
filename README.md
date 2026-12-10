[English](README.md) | [한국어](README_ko.md)

# Android TV Bus Board

An Android TV fullscreen morning bus arrival dashboard that automatically wakes the projector from sleep on configured days/times and displays real-time, second-by-second bus positions and arrival countdowns for two configurable Seoul Bus routes.

---

## Key Features

- **Weekday 08:50 AM Auto Wake-Up (`WakeScheduler` + `WakeUpReceiver`)**:
  - Schedules an exact `AlarmManager.setAlarmClock` trigger for Monday–Friday at `08:50:00`.
  - Acquires `ACQUIRE_CAUSES_WAKEUP` WakeLock and launches the fullscreen dashboard over the lock screen.
- **Dual-Route Common Corridor Map (`BusBoardView`)**:
  - Dynamically queries both routes via the Seoul Bus TOPIS API, detects their merge stop, and renders a shared route corridor with live bus markers moving simultaneously.
- **Second-Level Countdown & Position Interpolation (`BusApiClient`)**:
  - Polls Seoul Bus TOPIS API (`ws.bus.go.kr`) for the configured `arsId` and two `busRouteId`s and ticks `MM:SS` countdowns and bus positions smoothly every frame.

---

## Configuration

Create `src/com/obtuse/busboard/Secrets.java` with your `data.go.kr` Seoul Bus API key, then configure `arsId` and route IDs in the in-app Settings drawer:
```java
private static final String SERVICE_KEY = "YOUR_API_KEY";
```
