<div align="center">
  <img src="TMessagesProj/src/main/res/drawable-nodpi/linkigram_about_icon.png" width="160" alt="Значок LinkiGram с котом">
  <h1>LinkiGram 3.0</h1>
  <p>Неофициальный клиент Telegram для Android</p>
  <a href="https://t.me/linkirelease">@linkirelease</a> · <a href="#english">English</a>
</div>

В этой ветке разрабатывается LinkiGram 3.0 на базе Telegram для Android 13.3.1.
Клиент использует пакет `app.linkigram.messenger` и требует Android 7.0 или новее.

## Возможности

- **Оформление.** Темы Monet, Linki Glass, наборы значков с котом LinkiGram и настройки чатов.
- **Приватность.** Режим призрака и сохранение удалённых и отредактированных сообщений с исключениями по чатам.
- **Соединение.** Встроенный tg-ws-linki на базе Flowseal и другие параметры обхода блокировок.
- **Плеер.** Оформление Material 3, очередь, мини-плеер и синхронизированные тексты песен.
- **Плагины.** Поддержка `.plugin`, `.elyx` и `.eaf`, хуков Java и нативных библиотек.
  Плагины получают полный доступ к SDK. Plugin Guard локально проверяет доступный код перед установкой и запуском.
  В клиенте также есть безопасный режим и журнал активности плагинов.

## Установка

Подписанная сборка для ARM64 с кодом версии `202612115` доступна в артефакте `linkigram-recode-arm64` ниже.
APK с тем же релизным сертификатом можно установить поверх предыдущего LinkiGram
с сохранением данных. [Сборка 3.0](https://github.com/linkigram/LinkiGram/actions/runs/48811613234)

## Сборка из исходников

Понадобятся JDK 21, Python 3.11, Android SDK 37, Build Tools 36.0.0,
NDK 27.2.12479018, CMake 3.31.6 и NASM.

```bash
git clone --branch codex/linkigram-3.0-signed-build --recurse-submodules https://github.com/linkigram/LinkiGram.git
cd LinkiGram
```

Создайте `local.properties` в корне проекта. Для подключения к Telegram используйте
свои параметры приложения. [Получить API ID и API hash](https://my.telegram.org/auth)

```properties
sdk.dir=/path/to/android-sdk
TELEGRAM_APP_ID=<api_id>
TELEGRAM_APP_HASH=<api_hash>
CHAQUOPY_BUILD_PYTHON=/usr/bin/python3.11
```

```bash
NATIVE_TARGET=arm64-v8a ./gradlew :TMessagesProj:assembleDebug
```

Готовый APK находится в `TMessagesProj/build/outputs/apk/debug/`.
Для локальной сборки под эмулятор используйте `NATIVE_TARGET=x86_64`.
Чтобы включить оба ABI в один APK, задайте `NATIVE_TARGET=universal`.

Для своей релизной сборки положите ключ в `TMessagesProj/release.keystore`,
добавьте `KEYSTORE_PASS`, `ALIAS_NAME` и `ALIAS_PASS` в `local.properties`
и запустите `NATIVE_TARGET=arm64-v8a ./gradlew :TMessagesProj:assembleRelease`.
Для обновления официальной сборки LinkiGram нужен её релизный сертификат.
Опубликованные сборки подписывает существующий CI. [Workflow сборки](.github/workflows/linkigram-recode.yml)

## English

LinkiGram 3.0 is an unofficial Telegram client for Android based on Telegram
for Android 13.3.1. The application ID is `app.linkigram.messenger`.
The client requires Android 7.0 or later.

Features include Linki Glass, Monet themes, privacy controls, tg-ws-linki,
a Material 3 music player, and support for `.plugin`, `.elyx`, and `.eaf`.
Installed plugins have full SDK access. Plugin Guard scans readable code
locally before installation and startup.

Download the signed ARM64 APK (version code `202612115`) from the `linkigram-recode-arm64` artifact.
Using the same release certificate allows the APK to update an existing
LinkiGram installation in place. [3.0 build](https://github.com/linkigram/LinkiGram/actions/runs/48811613234)

For a local build, install JDK 21, Python 3.11 and the Android tools listed
above, clone the branch with submodules, configure `local.properties`, and
run `NATIVE_TARGET=arm64-v8a ./gradlew :TMessagesProj:assembleDebug`.

## Авторы и лицензия

- Основа клиента и открытые компоненты. [Telegram для Android](https://github.com/DrKLO/Telegram), [NagramX](https://github.com/risin42/NagramX), [Nagram](https://github.com/NextAlone/Nagram), [Nekogram](https://github.com/Nekogram/Nekogram)
- Другие проекты, компоненты и подходы которых использованы в клиенте. [AyuGram](https://github.com/AyuGram/AyuGram4A), [Cherrygram](https://github.com/arsLan4k1390/Cherrygram), [Dr4iv3rNope](https://github.com/Dr4iv3rNope/NotSoAndroidAyuGram), [exteraGram](https://github.com/exteraSquad/exteraGram), [Inugram](https://github.com/teidesu/inugram), [OctoGram](https://github.com/OctoGramApp/OctoGram)
- Авторы унаследованных элементов оформления. [@the8055u](https://t.me/the8055u), [@BlueprintDsgn](https://t.me/BlueprintDsgn)

Текст лицензии ветки и условия распространения исходного кода. [GPL-3.0](LICENSE)
