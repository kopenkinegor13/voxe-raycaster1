# LampSmart Pro v3 — Android

Android-приложение для управления умными лампами по протоколу **LampSmart Pro v3**
(Bluetooth Low Energy / GATT). Написано на Kotlin с Jetpack Compose (Material 3).

Репозиторий полностью переработан: прежний C++/OpenGL-код удалён, проект
представляет собой стандартный Gradle-модуль Android Studio.

---

## Возможности

- 🔍 **Сканирование BLE** — поиск ламп с префиксом имени `LSP-` и сервисом `0xFF01`
- 🔗 **Подключение GATT** — discovery сервиса, подписка на notify-поток статусов
- 💡 **Управление lamp-состоянием**:
  - питание (вкл/выкл)
  - яркость 0–100 %
  - цветовая температура 2000–6500 K
  - RGB-цвет
  - эффекты: дыхание, стробоскоп, радуга, камин, музыка
  - сцены 1–8
  - пинг и запрос состояния
- 📱 UI на Jetpack Compose + Material 3, одна Activity, MVVM
- 💾 Список сохранённых ламп (SharedPreferences)

---

## Протокол LampSmart Pro v3

Кадр команды — **5 байт**, записывается в characteristic `0xFF02`:

```
[CMD][P1][P2][P3][CHECKSUM]
CHECKSUM = 0x5A ^ CMD ^ P1 ^ P2 ^ P3   (XOR с magic-стартом — отличие от v2)
```

Кадр статуса приходит в `0xFF03` (notify), **6 байт**:

```
[0xA5][RESP][P1][P2][P3][CHECKSUM]
RESP: 0x81 ACK/NAK | 0x82 состояние | 0x83 RGB
```

GATT-таблица:

| Element            | UUID                                       |
|--------------------|--------------------------------------------|
| Service            | `0000ff01-0000-1000-8000-00805f9b34fb`     |
| Command char       | `0000ff02-0000-1000-8000-00805f9b34fb`     |
| Status char        | `0000ff03-0000-1000-8000-00805f9b34fb`     |
| CCCD               | `00002902-0000-1000-8000-00805f9b34fb`     |

Основные команды (`protocol/LampSmartProtocol.kt`):

| Opcode | Команда          | Параметры                          |
|--------|------------------|------------------------------------|
| 0x01   | PING             | —                                  |
| 0x02   | GET_STATE        | —                                  |
| 0x10   | SET_POWER        | P1: 0/1                            |
| 0x11   | SET_BRIGHTNESS   | P1: 0..255                         |
| 0x12   | SET_COLOR_TEMP   | P1: 0..255 (тёплый→холодный)       |
| 0x13   | SET_RGB          | P1,P2,P3: R,G,B                    |
| 0x20   | SET_EFFECT       | P1: эффект, P2: скорость           |
| 0x21   | SET_SCENE        | P1: 1..8                           |
| 0x30   | SYNC_TIME        | P1..P3: unix-time (24 бита BE)     |
| 0x3F   | FACTORY_RESET    | P1,P2 = 0xDE,0xAD (подтверждение)  |

---

## Структура проекта

```
app/src/main/java/ru/lampsmart/pro/
├── MainActivity.kt              # entry point, запрос разрешений BLE
├── protocol/
│   ├── LampSmartProtocol.kt     # UUID, opcode-ы, контрольная сумма v3
│   ├── CommandBuilder.kt        # кодирование команд
│   └── StatusParser.kt          # декодирование notify-кадров
├── ble/
│   ├── LampScanner.kt           # BLE-сканирование (Flow)
│   └── LampConnection.kt        # GATT-клиент, очередь команд
├── model/Lamp.kt                # LampState, эффекты, цвет. температура
├── data/LampRepository.kt       # сохранённые устройства
└── ui/
    ├── LampViewModel.kt         # MVVM: скан/подключение/управление
    └── screens/
        ├── DeviceListScreen.kt  # список и поиск ламп
        └── ControlScreen.kt     # пульт лампы
```

## Сборка

Требования: JDK 17, Android SDK 34 (или просто откройте папку в Android Studio).

```bash
./gradlew assembleDebug      # APK → app/build/outputs/apk/debug/
./gradlew test               # юнит-тесты протокола
```

Минимальная версия Android: **8.0 (API 26)** — из-за современного BLE API.
На Android 12+ запрашиваются `BLUETOOTH_SCAN`/`BLUETOOTH_CONNECT`.

## Технологии

- Kotlin 1.9, Jetpack Compose (Material 3)
- Coroutines + Flow, Lifecycle/ViewModel
- Android Bluetooth LE (GATT) без сторонних библиотек

## Лицензия

MIT
