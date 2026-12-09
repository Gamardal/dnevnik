<div align="center">
  <img src="assets/icon.png" alt="Дневник+" width="96" height="96" />
  <h1>Дневник+</h1>
  <p>
    Нативный мобильный клиент для электронного дневника (<strong>Android</strong> &amp; <strong>iOS</strong>)<br />
    с авторизацией через <strong>Госуслуги (ЕСИА)</strong>, точными средневзвешенными оценками, файлами уроков и виджетами.
  </p>

  <p>
    <a href="https://github.com/Gamardal/dnevnik/releases/latest">
      <img src="https://img.shields.io/github/v/release/Gamardal/dnevnik?label=Release&color=2563EB" alt="Release" />
    </a>
    <img src="https://img.shields.io/badge/Android-Kotlin%20%2B%20Compose-3DDC84?logo=android&logoColor=white" alt="Android" />
    <img src="https://img.shields.io/badge/iOS-Swift%20%2B%20SwiftUI-000000?logo=apple&logoColor=white" alt="iOS" />
    <img src="https://img.shields.io/badge/License-MIT-slate" alt="License" />
  </p>
</div>

---

## Возможности

- **Регионы РФ и Госуслуги (ЕСИА)** — вход через встроенный WebView с поддержкой Дневник.ру, ФГИС «Моя школа», Сетевого города (NetSchool), БАРС, МЭШ и Школьного портала МО, а также **Демо-режим** для ознакомления без аккаунта.
- **Умное расписание** — персональная фильтрация по подгруппам ученика, расписание звонков по дням недели (уровень группы и школы), номера кабинетов и компактная лента дней с месяцем. По нажатию на урок открывается карточка с темой, полным ДЗ и прикреплёнными файлами.
- **Оценки с реальными весами школы** — лента с причиной и важностью (`×1`–`×5`), вкладка «По предметам» с точным расчётом средневзвешенного балла и **интерактивным калькулятором** (можно подбирать нужные оценки до цели и редактировать существующие).
- **Домашние задания и вложения** — фильтры («Актуальные», «С файлами», «Выполнено», «Все»), сохранение отметок выполнения, индикация обязательности прикрепления файла и скачивание/просмотр материалов (`FileProvider` на Android, `QuickLook` на iOS).
- **Виджеты и уведомления** — тёмный адаптивный виджет рабочего стола на Android (независимый от системного масштаба шрифта, с кнопкой обновления и текущим уроком), уведомления о новых оценках и вечернее напоминание «Расписание на завтра» после 20:00.
  > **Примечание для iOS:** виджеты на iOS временно не работают при установке через TrollStore из-за ограничений App Group и прав расширений.
- **Офлайн-кэш и автообновление** — мгновенный запуск из локального кэша, проверка обновлений в GitHub Releases на Android и готовый источник [`altstore-source.json`](altstore-source.json) для AltStore / SideStore / TrollStore на iOS.

---

## Скриншоты

### Android (Kotlin + Jetpack Compose)

<table>
  <tr>
    <td align="center"><b>Расписание</b></td>
    <td align="center"><b>Детали урока</b></td>
    <td align="center"><b>Виджет</b></td>
    <td align="center"><b>Задания</b></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/schedule.png" width="190" alt="Расписание Android" /></td>
    <td><img src="docs/screenshots/lesson-detail.png" width="190" alt="Детали урока Android" /></td>
    <td><img src="docs/screenshots/widget.png" width="190" alt="Виджет Android" /></td>
    <td><img src="docs/screenshots/homework.png" width="190" alt="Задания Android" /></td>
  </tr>
  <tr>
    <td align="center"><b>Лента оценок</b></td>
    <td align="center"><b>По предметам</b></td>
    <td align="center"><b>Калькулятор оценок</b></td>
    <td align="center"><b>Профиль</b></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/grades.png" width="190" alt="Лента оценок Android" /></td>
    <td><img src="docs/screenshots/subjects.png" width="190" alt="По предметам Android" /></td>
    <td><img src="docs/screenshots/calculator.png" width="190" alt="Калькулятор оценок Android" /></td>
    <td><img src="docs/screenshots/profile.png" width="190" alt="Профиль Android" /></td>
  </tr>
</table>

### iOS (Swift + SwiftUI)

<table>
  <tr>
    <td align="center"><b>Расписание</b></td>
    <td align="center"><b>Детали урока</b></td>
    <td align="center"><b>Задания</b></td>
    <td align="center"><b>Профиль</b></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/ios-schedule.jpg" width="190" alt="Расписание iOS" /></td>
    <td><img src="docs/screenshots/ios-lesson-detail.jpg" width="190" alt="Детали урока iOS" /></td>
    <td><img src="docs/screenshots/ios-homework.jpg" width="190" alt="Задания iOS" /></td>
    <td><img src="docs/screenshots/ios-profile.jpg" width="190" alt="Профиль iOS" /></td>
  </tr>
</table>

<table>
  <tr>
    <td align="center"><b>Лента оценок</b></td>
    <td align="center"><b>По предметам</b></td>
    <td align="center"><b>Калькулятор оценок</b></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/ios-grades.jpg" width="190" alt="Лента оценок iOS" /></td>
    <td><img src="docs/screenshots/ios-subjects.jpg" width="190" alt="По предметам iOS" /></td>
    <td><img src="docs/screenshots/ios-calculator.jpg" width="190" alt="Калькулятор оценок iOS" /></td>
  </tr>
</table>

---

## Установка

### Android
1. Скачайте [`DnevnikPlus-Android.apk`](https://github.com/Gamardal/dnevnik/releases/latest/download/DnevnikPlus-Android.apk) из последнего релиза.
2. Установите APK на устройство. Новые версии приложение умеет проверять и скачивать само во вкладке **Профиль → Проверить обновления**.

### iOS (TrollStore / AltStore / SideStore)
- **TrollStore**: установите [`DnevnikPlus-iOS-unsigned.ipa`](https://github.com/Gamardal/dnevnik/releases/latest/download/DnevnikPlus-iOS-unsigned.ipa) напрямую. *(Примечание: виджеты на iOS временно не работают с TrollStore.)*
- **AltStore / SideStore**: добавьте источник обновлений в приложение:
  ```text
  https://raw.githubusercontent.com/Gamardal/dnevnik/main/altstore-source.json
  ```

---

## Структура репозитория

| Путь | Описание |
| --- | --- |
| [`android-kotlin/`](android-kotlin/) | Нативное приложение для Android (**Kotlin**, Jetpack Compose, Material 3, WorkManager, AppWidget) |
| [`ios-swift/`](ios-swift/) | Нативное приложение для iOS (**Swift**, SwiftUI, WebKit, QuickLook, WidgetKit) |
| [`altstore-source.json`](altstore-source.json) | Манифест источника обновлений для AltStore / SideStore |
| [`.github/workflows/build-native.yml`](.github/workflows/build-native.yml) | Сборка `DnevnikPlus-Android.apk` и `DnevnikPlus-iOS-unsigned.ipa` в GitHub Actions |
| [`src/`](src/) | Прототип на React Native (Expo) |

---

## Локальная сборка

### Android (JDK 17 + Android SDK)
```bash
cd android-kotlin
gradle assembleDebug --no-daemon
```
Готовый APK появится в `android-kotlin/app/build/outputs/apk/debug/app-debug.apk`.

### iOS (macOS + Xcode + XcodeGen)
```bash
cd ios-swift
xcodegen generate
xcodebuild -project DnevnikPlus.xcodeproj -scheme DnevnikPlus -configuration Release -sdk iphoneos CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO build
```
