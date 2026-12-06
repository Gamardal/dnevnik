# Дневник+ (Native Android Kotlin, Native iOS Swift & GitHub CI)

Современное приложение для электронного дневника с поддержкой регионов РФ, авторизацией через **Госуслуги (ЕСИА)**, расписанием, оценками с **причиной и важностью (весом)** и скачиванием файлов домашних заданий.

## Структура репозитория

- [`android-kotlin/`](android-kotlin/) — нативное приложение для **Android** (**Kotlin + Jetpack Compose + Material 3**)
- [`ios-swift/`](ios-swift/) — нативное приложение для **iOS** (**Swift + SwiftUI + WebKit + QuickLook**)
- [`.github/workflows/build-native.yml`](.github/workflows/build-native.yml) — **GitHub Actions CI/CD** для автоматической сборки `app-debug.apk` (Android) и `DnevnikPlus-iOS-unsigned.ipa` (iOS)
- [`src/`](src/) — кроссплатформенная версия на React Native (Expo)

## Возможности

- **Выбор региона и платформы**: ФГИС «Моя школа», Дневник.ру, Сетевой город (СГО / NetSchool), БАРС.Образование, МЭШ (Москва), Школьный портал МО + **Демо-режим**.
- **Авторизация через Госуслуги (ЕСИА)**: встроенный WebView (`android.webkit.WebView` на Android, `WKWebView` на iOS) с перехватом cookies/токена.
- **Расписание уроков**: дни недели, время, кабинет, преподаватель, тема урока, оценки за урок и превью ДЗ.
- **Оценки — за что и по важности**: лента оценок с причиной и коэффициентом важности (`×1` – `×5`), а также вкладка «По предметам» со средневзвешенным баллом и расчётом количества пятёрок до `4.50`.
- **Домашние задания и файлы**: фильтры, отметка выполнения, скачивание и открытие файлов (`FileProvider` на Android, `QuickLook` на iOS).

## Сборка через GitHub Actions

При каждом `push` в ветку `main` или `master` (или вручную во вкладке **Actions → Build Native Android & iOS → Run workflow**) GitHub автоматически собирает:
- `DnevnikPlus-Android-APK` (`app-debug.apk`)
- `DnevnikPlus-iOS-IPA` (`DnevnikPlus-iOS-unsigned.ipa`)

Артефакты доступны для скачивания на странице запуска workflow в разделе **Artifacts**.
