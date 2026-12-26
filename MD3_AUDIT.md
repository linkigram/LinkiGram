# LinkiGram You • аудит Material 3 Expressive

## Метод и границы

Статический проход по Java и Kotlin в TMessagesProj/src/main нашёл 2263 файла с зависимостями UI, графики или базовых экранов. Из них 773 содержат собственный onDraw или dispatchDraw, 701 содержит вызовы с фиксированным размером текста, 593 содержат восьмизначные hex-константы. Категории пересекаются. Константы могут относиться к контенту и запасному оформлению. По ним нельзя установить визуальный дефект.

Порядок миграции — режим и палитра, общие средства отрисовки, навигация, строки списков и формы, специализированные поверхности, проверка. В конце приведены 421 кандидат в экраны и диалоги по именам классов и наследованию. Вложенные состояния, динамические экраны плагинов и обработчики внутри одного файла требуют отдельного обхода во время исполнения. В таблице отмечен путь интеграции, визуальная приёмка остаётся открытой.

## Компоненты и отклонения

| Область | Изменения | Проверить на устройстве |
| --- | --- | --- |
| Общая тема | ClientTheme и MaterialYou, роли HCT и контейнеров, Monet, AMOLED, пользовательские цвета, 15 стилей текста, 6 пружин, состояния кнопок, 58 Symbols Rounded | Переключение с открытым стеком экранов, собственные темы чатов, контраст произвольных пользовательских цветов |
| Навигация | ActionBar, SimpleActionBar, вкладки, боковая панель, переходы и системный жест назад | Большой экран, отдельный Navigation Rail, отмена жеста, две панели |
| Чаты, папки, архив | Строки, подписи, индикаторы, FAB, поле ввода, заголовок, пузырьки, меню | RTL, цитаты, медиагруппы, голосовые, выбор сообщений, компактный режим |
| Настройки и профили | Единый переключатель вместо конфликтующих флагов, общие ячейки, поиск, MaterialButton и Chip в LinkiGram, типографика профилей и контактов | Многострочные описания и локальные фиксированные высоты, специальные шапки групп |
| Формы, уведомления | Общие Switch, RadioButton, CheckBoxSquare, слайдеры, диалоги, нижние панели, Bulletin, Tooltip, UndoView, поля и индикаторы | Специализированные шкалы, редакторы, выбор медиа, нестандартные меню и группы кнопок |
| Плеер | Палитра, мини-плеер, заголовки, тексты песен и физика анимаций | Синхронизация, обложки, панель очереди, субтитры и перемотка |
| Вход, статистика, пустые состояния, звонки | Типографика, общие поля, списки, состояния загрузки и ошибок | Вход по коду, графики, видеозвонки и тёмные оверлеи |
| Истории, медиапросмотр, вложения | Подписи, действия, выбор и пустые состояния, общие контролы | Контраст на фото и видео, жесты, полноэкранная камера и редакторы |

Управление оформлением проходит через ClientTheme.Mode.YOU. При выключении возвращаются обычные компоненты и настройки декоративных эффектов. Цвета контента, аватары, логотипы, пользовательские темы и специфические анимированные значки имеют свои правила. Полная замена специализированных компонентов, локальной геометрии и анимаций не подтверждена.

## Проверки

- Tools/test_client_theme.py проверяет палитры, переключения, контраст, восстановление настроек и раздельные светлые и тёмные роли, включая AMOLED.
- Перед сборкой проверен синтаксис 90 изменённых Java-файлов и XML. Результат сборки относится к запуску LinkiGram recode APK для соответствующего коммита.
- На машине во время аудита не было доступного эмулятора и подключённых ADB-устройств. Нужен визуальный проход по двум режимам на 360/412/600/840 dp с масштабом шрифта 100/130/200 %, дневной и ночной темой, Monet и AMOLED. Для оценки плавности нужны замеры кадров при 60/90/120/144 Гц.
- Serena MCP открыла корень LinkiGram с сервером C++. Для Java использованы поиск связей по исходникам, проверка JDK и анализ зависимостей через Context Mode. Полного графа ссылок LSP нет.

## Источники

[Material 3](https://m3.material.io/), [примеры Google для Android](https://blog.google/products/android/material-3-expressive-android-wearos-launch/), [Material Components Android 1.14.0](https://github.com/material-components/material-components-android/tree/1.14.0), [Motion](https://github.com/material-components/material-components-android/blob/master/docs/theming/Motion.md), [Material Symbols](https://developers.google.com/fonts/docs/material_symbols). Значения типографики и пружин сверены с ресурсами AAR 1.14.0. Векторы Google конвертированы из SVG, лицензия включена в assets.

## Реестр

Пути без префикса относятся к java/org/telegram/ui. Прямое подключение означает обращение к MaterialYou, ClientTheme, MaterialSymbols или M3ListItems. Общие компоненты определены по ссылкам на базовые экраны и элементы управления. Для остальных отмечены обращения к Theme и ThemeBind. Последняя колонка перечисляет участки для ручной проверки.

| Файл | Подключение | Проверить |
| --- | --- | --- |
| java/app/exteraless/appicons/AppIconsActivity.java | общие компоненты | Canvas |
| java/app/exteraless/backup/EtgBackupUi.java | общие компоненты |  |
| java/app/exteraless/chats/SmartChatCenterActivity.java | общие компоненты |  |
| java/app/exteraless/chats/TextStyleDialog.java | общие компоненты |  |
| java/app/exteraless/components/QRCodeSheet.java | общие компоненты | размеры |
| java/app/exteraless/crash/CrashReportDialog.java | общие компоненты | размеры |
| java/app/exteraless/drawer/DrawerAccountPickerView.java | общие компоненты | размеры, ARGB, Canvas |
| java/app/exteraless/drawer/DrawerContainer.java | прямое | Canvas |
| java/app/exteraless/drawer/MainMenuHelper.java | общие компоненты |  |
| java/app/exteraless/icons/IconPacksActivity.java | общие компоненты |  |
| java/app/exteraless/icons/IconPacksEditorActivity.java | общие компоненты | размеры, Canvas |
| java/app/exteraless/icons/InstallIconPackBottomSheet.java | общие компоненты | размеры |
| java/app/exteraless/pillstack/PillStackSettingsActivity.java | общие компоненты |  |
| java/app/exteraless/player/PlayerPlaylistsSheet.java | общие компоненты | размеры |
| java/app/exteraless/player/PlayerQueueSheet.java | общие компоненты | размеры, Canvas |
| java/app/exteraless/player/PlayerSheet.java | прямое | размеры, ARGB, Canvas |
| java/app/exteraless/player/VoicePlayerSheet.java | общие компоненты |  |
| java/app/exteraless/settings/DialogsMenuSettingsActivity.java | общие компоненты |  |
| java/app/exteraless/settings/InlineResultsActivity.java | общие компоненты |  |
| java/app/exteraless/settings/MotionActivity.java | общие компоненты | размеры, Canvas |
| java/app/exteraless/settings/OpenExteraAppearanceActivity.java | прямое | размеры |
| java/app/exteraless/settings/OpenExteraAppNavigationActivity.java | общие компоненты |  |
| java/app/exteraless/settings/OpenExteraAyuMomentsActivity.java | общие компоненты |  |
| java/app/exteraless/settings/OpenExteraChatsActivity.java | общие компоненты | размеры |
| java/app/exteraless/settings/OpenExteraCloudActivity.java | общие компоненты | размеры |
| java/app/exteraless/settings/OpenExteraGeneralActivity.java | общие компоненты | размеры |
| java/app/exteraless/settings/OpenExteraGlyphActivity.java | общие компоненты |  |
| java/app/exteraless/settings/OpenExteraOtherActivity.java | общие компоненты |  |
| java/app/exteraless/settings/OpenExteraSettingsActivity.java | прямое | размеры, ARGB, Canvas |
| java/app/exteraless/settings/QuickPrivacyModesActivity.java | общие компоненты |  |
| java/app/exteraless/settings/TabStyleActivity.java | общие компоненты | ARGB |
| java/app/exteraless/settings/TextAnimationSettingsActivity.java | нужна проверка |  |
| java/app/exteraless/settings/YouCustomizationActivity.java | прямое | размеры |
| java/app/exteraless/shortcuts/QuickToggleActivity.java | нужна проверка |  |
| java/app/exteraless/speech/VoskSettingsActivity.java | общие компоненты |  |
| java/org/telegram/messenger/FeedReports.java | общие компоненты |  |
| java/org/telegram/messenger/MediaDataController.java | общие компоненты |  |
| java/org/telegram/messenger/MessagesController.java | общие компоненты | ARGB |
| java/org/telegram/messenger/SendMessagesHelper.java | общие компоненты | размеры, ARGB |
| ActionIntroActivity.java | общие компоненты | размеры, Canvas |
| ArchivedStickersActivity.java | общие компоненты |  |
| ArchiveSettingsActivity.java | общие компоненты |  |
| AudioRecorderSettingsActivity.java | общие компоненты |  |
| AutoDeleteMessagesActivity.java | общие компоненты |  |
| BasePermissionsActivity.java | общие компоненты |  |
| BlurSettingsBottomSheet.java | общие компоненты | размеры |
| BoostsActivity.java | общие компоненты | размеры, ARGB, Canvas |
| BotProfileWidgetActivity.java | общие компоненты | размеры, Canvas |
| BubbleActivity.java | общие компоненты |  |
| CacheChatsExceptionsFragment.java | общие компоненты |  |
| CacheControlActivity.java | общие компоненты | размеры, ARGB, Canvas |
| CachedMediaLayout.java | общие компоненты | размеры, Canvas |
| CalendarActivity.java | общие компоненты | размеры, Canvas |
| CallLogActivity.java | общие компоненты | размеры, Canvas |
| CameraScanActivity.java | общие компоненты | размеры, ARGB, Canvas |
| ChangeBioActivity.java | общие компоненты | размеры |
| ChangeNameActivity.java | общие компоненты | размеры |
| ChangeUsernameActivity.java | общие компоненты | размеры, Canvas |
| ChannelAdminLogActivity.java | общие компоненты | размеры, ARGB |
| ChannelColorActivity.java | общие компоненты | размеры, ARGB, Canvas |
| ChannelCreateActivity.java | общие компоненты | размеры, ARGB, Canvas |
| ChannelWallpaperActivity.java | общие компоненты | ARGB, Canvas |
| ChatActivity.java | прямое | размеры, ARGB, Canvas |
| ChatEditActivity.java | общие компоненты | размеры, ARGB, Canvas |
| ChatEditTypeActivity.java | общие компоненты | размеры, Canvas |
| ChatLinkActivity.java | общие компоненты | размеры |
| ChatReactionsEditActivity.java | общие компоненты |  |
| ChatRightsEditActivity.java | общие компоненты | размеры, ARGB |
| ChatsWidgetConfigActivity.java | нужна проверка |  |
| ChatUsersActivity.java | общие компоненты |  |
| ChooseChannelFragment.java | общие компоненты |  |
| ContactAddActivity.java | общие компоненты | размеры, ARGB, Canvas |
| ContactsActivity.java | общие компоненты | размеры |
| ContactsWidgetConfigActivity.java | нужна проверка |  |
| CountrySelectActivity.java | общие компоненты |  |
| CreateGroupCallSheet.java | общие компоненты | ARGB |
| DataAutoDownloadActivity.java | общие компоненты | размеры |
| DataSettingsActivity.java | общие компоненты | ARGB |
| DataUsage2Activity.java | общие компоненты | размеры, ARGB, Canvas |
| DataUsageActivity.java | общие компоненты | Canvas |
| DebugRecordingCanvasReplayFragment.java | общие компоненты | ARGB, Canvas |
| DebugSettingsActivity.java | общие компоненты |  |
| DefaultThemesPreviewCell.java | общие компоненты |  |
| DialogCacheBottomSheet.java | общие компоненты |  |
| DialogOrContactPickerActivity.java | общие компоненты | Canvas |
| DialogsActivity.java | прямое | размеры, ARGB, Canvas |
| DocumentSelectActivity.java | общие компоненты | размеры, ARGB, Canvas |
| EditWidgetActivity.java | общие компоненты | Canvas |
| EmptyBaseFragment.java | общие компоненты |  |
| EnableTopicsActivity.java | общие компоненты |  |
| ExternalActionActivity.java | общие компоненты | ARGB |
| FeaturedStickersActivity.java | общие компоненты |  |
| FeedWidgetConfigActivity.java | нужна проверка |  |
| FilterChatlistActivity.java | общие компоненты | размеры, ARGB, Canvas |
| FilterCreateActivity.java | общие компоненты | размеры, Canvas |
| FiltersSetupActivity.java | общие компоненты | размеры, ARGB, Canvas |
| FragmentUsernameBottomSheet.java | общие компоненты | размеры |
| GradientHeaderActivity.java | общие компоненты | размеры, Canvas |
| GroupCallActivity.java | общие компоненты | размеры, ARGB, Canvas |
| GroupCallSheet.java | общие компоненты | размеры, ARGB |
| GroupColorActivity.java | общие компоненты | Canvas |
| GroupCreateActivity.java | общие компоненты | Canvas |
| GroupCreateFinalActivity.java | общие компоненты | ARGB, Canvas |
| GroupInviteActivity.java | общие компоненты |  |
| GroupStickersActivity.java | общие компоненты | размеры, Canvas |
| HeaderSettingsActivity.java | общие компоненты |  |
| IdenticonActivity.java | общие компоненты | размеры |
| IntroActivity.java | общие компоненты | размеры, Canvas |
| InviteContactsActivity.java | общие компоненты | Canvas |
| LanguageSelectActivity.java | общие компоненты |  |
| LaunchActivity.java | прямое | ARGB, Canvas |
| LinkEditActivity.java | общие компоненты | размеры, Canvas |
| LiteModeSettingsActivity.java | общие компоненты | размеры, Canvas |
| LocationActivity.java | общие компоненты | размеры, ARGB, Canvas |
| LoginActivity.java | прямое | размеры, ARGB, Canvas |
| LogoutActivity.java | общие компоненты |  |
| MainTabsActivity.java | прямое | размеры, Canvas |
| ManageLinksActivity.java | общие компоненты | размеры, Canvas |
| MemberRequestsActivity.java | общие компоненты |  |
| MessageStatisticActivity.java | общие компоненты | размеры, Canvas |
| MultiContactsSelectorBottomSheet.java | общие компоненты | Canvas |
| NestedRecyclerCoordinatorTestActivity.java | общие компоненты | размеры, ARGB |
| NewContactBottomSheet.java | общие компоненты | размеры, Canvas |
| NewsActivity.java | общие компоненты | размеры, Canvas |
| NotificationPermissionDialog.java | общие компоненты | размеры, Canvas |
| NotificationsCustomSettingsActivity.java | общие компоненты | размеры, ARGB |
| NotificationsSettingsActivity.java | общие компоненты |  |
| NotificationsSoundActivity.java | общие компоненты | размеры, Canvas |
| OAuthSheet.java | общие компоненты | размеры |
| PasscodeActivity.java | общие компоненты | размеры |
| PasskeysActivity.java | общие компоненты | Canvas |
| PassportActivity.java | общие компоненты | размеры, Canvas |
| PaymentFormActivity.java | общие компоненты | размеры, ARGB, Canvas |
| PeerColorActivity.java | общие компоненты | размеры, ARGB, Canvas |
| PhotoAlbumPickerActivity.java | общие компоненты | размеры, ARGB, Canvas |
| PhotoCropActivity.java | общие компоненты | ARGB, Canvas |
| PhotoPickerActivity.java | общие компоненты | размеры, ARGB, Canvas |
| PhotoPickerSearchActivity.java | общие компоненты | Canvas |
| PhotoViewer.java | прямое | размеры, ARGB, Canvas |
| PollCreateActivity.java | общие компоненты | размеры, ARGB |
| PollItemMenu.java | общие компоненты | размеры, ARGB, Canvas |
| PopupNotificationActivity.java | общие компоненты | размеры, ARGB |
| PostSuggestionsEditActivity.java | общие компоненты |  |
| PremiumPreviewFragment.java | общие компоненты | размеры, ARGB, Canvas |
| PrivacyControlActivity.java | общие компоненты | Canvas |
| PrivacySettingsActivity.java | общие компоненты |  |
| PrivacyUsersActivity.java | общие компоненты |  |
| ProfileActivity.java | прямое | размеры, ARGB, Canvas |
| ProfileActivity2.java | общие компоненты | размеры, ARGB, Canvas |
| ProfileNotificationsActivity.java | общие компоненты | ARGB |
| ProxyListActivity.java | общие компоненты | размеры, Canvas |
| ProxySettingsActivity.java | общие компоненты | размеры, Canvas |
| ReactionsDoubleTapManageActivity.java | общие компоненты | размеры, Canvas |
| ReportBottomSheet.java | общие компоненты | размеры, ARGB, Canvas |
| RestrictedLanguagesSelectActivity.java | общие компоненты |  |
| RevenueSharingAdsInfoBottomSheet.java | общие компоненты | размеры |
| RoundVideoSettingsActivity.java | общие компоненты |  |
| RtmpStreamActivity.java | общие компоненты | размеры, ARGB, Canvas |
| SaveToGallerySettingsActivity.java | общие компоненты | размеры, Canvas |
| SearchAdsInfoBottomSheet.java | общие компоненты | размеры |
| SelectAnimatedEmojiDialog.java | общие компоненты | размеры, ARGB, Canvas |
| SelectChatUserSheet.java | общие компоненты | размеры, Canvas |
| SelectStoriesBottomSheet.java | общие компоненты |  |
| SessionBottomSheet.java | общие компоненты | размеры, Canvas |
| SessionsActivity.java | общие компоненты | размеры |
| SettingsActivity.java | прямое | размеры, ARGB, Canvas |
| ShareActivity.java | нужна проверка |  |
| StakedDiceSheet.java | общие компоненты | размеры, ARGB |
| StatisticActivity.java | прямое | размеры, Canvas |
| StickersActivity.java | общие компоненты |  |
| SuggestClearDatabaseBottomSheet.java | общие компоненты | размеры |
| TestActivity.java | общие компоненты | ARGB |
| ThemeActivity.java | прямое | размеры, ARGB, Canvas |
| ThemePreviewActivity.java | общие компоненты | размеры, ARGB, Canvas |
| ThemeSetUrlActivity.java | общие компоненты | размеры, Canvas |
| TooManyCommunitiesActivity.java | общие компоненты | размеры, Canvas |
| TopicCreateFragment.java | общие компоненты | Canvas |
| TopicsFragment.java | общие компоненты | размеры, Canvas |
| TopicsNotifySettingsFragments.java | общие компоненты |  |
| TwoStepVerificationActivity.java | общие компоненты | размеры |
| TwoStepVerificationSetupActivity.java | общие компоненты | размеры, Canvas |
| UserInfoActivity.java | общие компоненты | размеры |
| UsersSelectActivity.java | общие компоненты | размеры, Canvas |
| ViewPagerActivity.java | общие компоненты | Canvas |
| VoIPFeedbackActivity.java | нужна проверка |  |
| VoIPFragment.java | прямое | размеры, ARGB, Canvas |
| VoIPPermissionActivity.java | нужна проверка |  |
| WallpapersListActivity.java | общие компоненты | ARGB, Canvas |
| WearAuthSheet.java | общие компоненты |  |
| WebviewActivity.java | общие компоненты |  |
| WidgetConformanceActivity.java | нужна проверка | размеры, ARGB |
| java/tw/nekomimi/nekogram/DatacenterActivity.java | общие компоненты | размеры, Canvas |
| java/app/exteraless/ai/ui/AiModelPicker.java | общие компоненты | размеры |
| java/app/exteraless/ai/ui/AiProvidersActivity.java | общие компоненты |  |
| java/app/exteraless/ai/ui/AiResponseSheet.java | общие компоненты | размеры |
| java/app/exteraless/ai/ui/AiSettingsActivity.java | общие компоненты | размеры |
| java/app/exteraless/feed/ui/FeedActivity.java | общие компоненты |  |
| java/app/exteraless/feed/ui/FeedCategoryEditActivity.java | общие компоненты |  |
| java/app/exteraless/feed/ui/FeedChannelsActivity.java | общие компоненты |  |
| java/app/exteraless/icons/picker/ReplaceIconBottomSheet.java | общие компоненты | размеры |
| java/app/exteraless/icons/ui/NewIconPackBottomSheet.java | общие компоненты |  |
| java/app/exteraless/plugins/ui/PluginActivityLogActivity.java | общие компоненты |  |
| java/app/exteraless/plugins/ui/PluginInstallBottomSheet.java | общие компоненты | размеры |
| java/app/exteraless/plugins/ui/PluginsActivity.java | общие компоненты |  |
| java/app/exteraless/plugins/ui/PluginSettingsActivity.java | общие компоненты | размеры |
| java/app/exteraless/plugins/ui/PluginsInfoActivity.java | общие компоненты |  |
| java/app/exteraless/settings/utils/SettingsRegistry.java | общие компоненты |  |
| java/app/nimarkogram/messenger/nfc/LinkiShareActivity.java | общие компоненты | размеры |
| java/app/nimarkogram/messenger/updater/LinkiUpdateSheet.java | общие компоненты | размеры |
| java/com/exteragram/messenger/plugins/PythonPluginsEngine.java | общие компоненты |  |
| java/com/exteragram/messenger/preferences/BasePreferencesActivity.java | общие компоненты |  |
| java/com/radolyn/ayugram/ui/AyuMessageHistory.java | общие компоненты | размеры, Canvas |
| java/com/radolyn/ayugram/ui/AyuViewDeleted.java | общие компоненты | размеры, Canvas |
| java/org/telegram/messenger/browser/Browser.java | общие компоненты |  |
| java/org/telegram/messenger/car/HomeScreen.java | нужна проверка |  |
| ActionBar/AlertDialog.java | прямое | размеры, ARGB, Canvas |
| ActionBar/AlertDialogDecor.java | общие компоненты |  |
| ActionBar/BaseFragment.java | общие компоненты |  |
| ActionBar/BottomSheet.java | прямое | размеры, ARGB, Canvas |
| ActionBar/BottomSheetTabDialog.java | общие компоненты | Canvas |
| ActionBar/BottomSheetTabs.java | общие компоненты | ARGB, Canvas |
| ActionBar/DarkAlertDialog.java | общие компоненты | ARGB |
| ActionBar/INavigationLayout.java | общие компоненты |  |
| Adapters/DialogsAdapter.java | общие компоненты | размеры |
| bots/AffiliateProgramFragment.java | общие компоненты | размеры, ARGB, Canvas |
| bots/BotBiometrySettings.java | общие компоненты |  |
| bots/BotShareSheet.java | общие компоненты |  |
| bots/BotVerifySheet.java | общие компоненты | размеры |
| bots/BotWebViewAttachedSheet.java | общие компоненты | размеры, ARGB, Canvas |
| bots/BotWebViewMenuContainer.java | общие компоненты | ARGB, Canvas |
| bots/BotWebViewSheet.java | общие компоненты | размеры, ARGB, Canvas |
| bots/ChannelAffiliateProgramsFragment.java | общие компоненты | размеры, ARGB, Canvas |
| bots/SetupEmojiStatusSheet.java | общие компоненты | ARGB |
| bots/SuggestedAffiliateProgramsFragment.java | общие компоненты |  |
| Business/AwayMessagesActivity.java | общие компоненты |  |
| Business/BusinessIntroActivity.java | общие компоненты |  |
| Business/BusinessLinksActivity.java | общие компоненты | размеры, Canvas |
| Business/ChatbotsActivity.java | общие компоненты | размеры |
| Business/ChatbotSheet.java | общие компоненты | размеры |
| Business/GreetMessagesActivity.java | общие компоненты |  |
| Business/LocationActivity.java | общие компоненты | размеры, Canvas |
| Business/OpeningHoursActivity.java | общие компоненты |  |
| Business/OpeningHoursDayActivity.java | общие компоненты |  |
| Business/QuickRepliesActivity.java | общие компоненты | размеры, Canvas |
| Business/TimezoneSelector.java | общие компоненты | размеры |
| Cells/ChatActionCell.java | прямое | размеры, ARGB, Canvas |
| community/CommunityCreateActivity.java | общие компоненты | размеры, Canvas |
| community/CommunityEditActivity.java | общие компоненты | размеры, ARGB, Canvas |
| community/CommunityPendingRequestsActivity.java | общие компоненты |  |
| community/CommunitySheet.java | общие компоненты | Canvas |
| Components/AudioPlayerAlert.java | прямое | размеры, ARGB, Canvas |
| Components/AvatarConstructorFragment.java | общие компоненты | размеры, ARGB, Canvas |
| Components/BottomSheetWithRecyclerListView.java | общие компоненты | Canvas |
| Components/CastMediaRouteButton.java | общие компоненты | ARGB, Canvas |
| Components/ChatActivityEnterView.java | прямое | размеры, ARGB, Canvas |
| Components/ChatAttachAlert.java | прямое | размеры, ARGB, Canvas |
| Components/ChatAttachAlertPhotoLayout.java | прямое | размеры, ARGB, Canvas |
| Components/ChatThemeBottomSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Components/ClearHistoryAlert.java | общие компоненты | размеры, ARGB, Canvas |
| Components/CreateGroupCallBottomSheet.java | общие компоненты | размеры, Canvas |
| Components/CreateRtmpStreamBottomSheet.java | общие компоненты | размеры |
| Components/DeleteMessagesBottomSheet.java | общие компоненты |  |
| Components/DownloadsInfoBottomSheet.java | общие компоненты | размеры |
| Components/EmbedBottomSheet.java | общие компоненты | размеры, ARGB |
| Components/EmojiPacksAlert.java | общие компоненты | размеры, ARGB, Canvas |
| Components/FiltersListBottomSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Components/FolderBottomSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Components/GigagroupConvertAlert.java | общие компоненты | размеры |
| Components/GroupCallRecordAlert.java | общие компоненты | размеры, ARGB, Canvas |
| Components/GuardBotReplaceSheet.java | общие компоненты | размеры |
| Components/HashtagActivity.java | общие компоненты | размеры |
| Components/ImageUpdater.java | общие компоненты |  |
| Components/ImportingAlert.java | общие компоненты | размеры |
| Components/InviteLinkBottomSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Components/InviteMembersBottomSheet.java | общие компоненты | Canvas |
| Components/JoinCallAlert.java | общие компоненты | размеры, Canvas |
| Components/JoinCallByUrlAlert.java | общие компоненты | размеры |
| Components/JoinGroupAlert.java | общие компоненты | размеры |
| Components/MediaActivity.java | общие компоненты |  |
| Components/MemberRequestsBottomSheet.java | общие компоненты |  |
| Components/OverlayActionBarLayoutDialog.java | общие компоненты | ARGB |
| Components/PasscodeViewDialog.java | общие компоненты |  |
| Components/PermanentLinkBottomSheet.java | общие компоненты | размеры |
| Components/PhonebookShareAlert.java | общие компоненты | размеры, ARGB, Canvas |
| Components/PollVotesAlert.java | общие компоненты | размеры, Canvas |
| Components/ProximitySheet.java | общие компоненты | размеры |
| Components/QRCodeBottomSheet.java | общие компоненты | размеры |
| Components/ReportAlert.java | общие компоненты | размеры |
| Components/SenderSelectPopup.java | общие компоненты | размеры, ARGB |
| Components/ShareAlert.java | общие компоненты | размеры, ARGB, Canvas |
| Components/SharedMediaLayout.java | общие компоненты | размеры, ARGB, Canvas |
| Components/SharingLocationsAlert.java | общие компоненты | размеры, Canvas |
| Components/SpoilersShowcase.java | общие компоненты | Canvas |
| Components/StarAppsSheet.java | нужна проверка |  |
| Components/StickerMasksAlert.java | общие компоненты | размеры, ARGB, Canvas |
| Components/StickersAlert.java | общие компоненты | размеры, ARGB, Canvas |
| Components/StickersArchiveAlert.java | общие компоненты | размеры, ARGB |
| Components/SuggestEmojiView.java | общие компоненты | ARGB, Canvas |
| Components/ThanosEffect.java | нужна проверка |  |
| Components/ThemeEditorView.java | общие компоненты | размеры, ARGB, Canvas |
| Components/TranslateAlert2.java | общие компоненты | размеры, ARGB, Canvas |
| Components/TrendingStickersAlert.java | общие компоненты | ARGB, Canvas |
| Components/UniversalAdapter.java | прямое | размеры, ARGB |
| Components/UniversalFragment.java | общие компоненты |  |
| Components/UpdateAppAlertDialog.java | общие компоненты | размеры, Canvas |
| Components/UsersAlertBase.java | общие компоненты | размеры, ARGB, Canvas |
| Dictation/SpeechPrivacySheet.java | общие компоненты | размеры, ARGB, Canvas |
| Dictation/SpeechSettingsActivity.java | общие компоненты | размеры, Canvas |
| Gifts/AcquiredGiftsSheet.java | общие компоненты |  |
| Gifts/ActiveAuctionsSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Gifts/AuctionBidSheet.java | общие компоненты | размеры, Canvas |
| Gifts/AuctionJoinSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Gifts/AuctionWearingSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Gifts/GiftMessageBottomSheet.java | общие компоненты | размеры |
| Gifts/GiftRecipientSheet.java | общие компоненты | размеры, ARGB |
| Gifts/GiftSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Gifts/OnchainGiftConfirmSheet.java | общие компоненты |  |
| Gifts/OnchainOfferSheet.java | общие компоненты | размеры |
| Gifts/OnchainSellPriceSheet.java | общие компоненты | размеры |
| Gifts/ProfileGiftsContainer.java | общие компоненты | размеры, Canvas |
| Gifts/ResaleGiftsFragment.java | общие компоненты | размеры, ARGB |
| Gifts/SelectGiftsBottomSheet.java | общие компоненты |  |
| Gifts/SendGiftSheet.java | общие компоненты | размеры, ARGB, Canvas |
| iv/RichAIComposeSheet.java | общие компоненты |  |
| iv/RichEditor.java | общие компоненты | размеры, ARGB, Canvas |
| QrShare/QrShareActivity.java | общие компоненты | ARGB, Canvas |
| Stars/BotStarsActivity.java | общие компоненты | размеры |
| Stars/CraftGiftSheet.java | общие компоненты |  |
| Stars/ExplainStarsSheet.java | общие компоненты | размеры |
| Stars/GiftOfferSheet.java | общие компоненты | размеры |
| Stars/MessageSuggestionOfferSheet.java | общие компоненты | размеры |
| Stars/SellGiftEnterPriceSheet.java | общие компоненты | размеры |
| Stars/StarGiftPreviewSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Stars/StarGiftSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Stars/StarsController.java | общие компоненты |  |
| Stars/StarsIntroActivity.java | общие компоненты | размеры, ARGB, Canvas |
| Stars/StarsReactionsSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Stories/HighlightMessageSheet.java | общие компоненты | размеры, ARGB |
| Stories/StealthModeAlert.java | общие компоненты | размеры |
| TON/TONIntroActivity.java | общие компоненты | размеры, ARGB |
| Wallet/NavBottomSheet.java | общие компоненты | Canvas |
| Wallet/NewBottomSheet.java | общие компоненты |  |
| Wallet/OnchainGiftTransaction.java | нужна проверка |  |
| Wallet/ProfileWalletCardDialog.java | общие компоненты | размеры, Canvas |
| Wallet/WalletActivity.java | общие компоненты | размеры, ARGB, Canvas |
| Wallet/WalletImportFragment.java | общие компоненты | размеры |
| Wallet/WalletKeysBackupFragment.java | общие компоненты | размеры |
| Wallet/WalletSecretPhraseFragment.java | общие компоненты | размеры |
| Wallet/WalletSendEnterAmount.java | общие компоненты | размеры, Canvas |
| Wallet/WalletSendSelectSender.java | общие компоненты | размеры, Canvas |
| Wallet/WalletTestPhraseFragment.java | общие компоненты | размеры |
| Wallet/WalletTonConnectSessionsFragment.java | общие компоненты | размеры, ARGB |
| web/BookmarksFragment.java | общие компоненты | размеры |
| web/HistoryFragment.java | общие компоненты | размеры |
| web/WebBrowserSettings.java | общие компоненты | размеры, Canvas |
| java/tw/nekomimi/nekogram/filters/RegexChatFiltersListActivity.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/filters/RegexFilterEditActivity.java | общие компоненты | размеры |
| java/tw/nekomimi/nekogram/filters/RegexFiltersSettingActivity.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/filters/RegexSharedFiltersListActivity.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/filters/ShadowBanListActivity.java | общие компоненты | размеры, Canvas |
| java/tw/nekomimi/nekogram/helpers/ChatsHelper.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/parts/MessageTrans.kt | нужна проверка |  |
| java/tw/nekomimi/nekogram/settings/BaseNekoSettingsActivity.java | общие компоненты | Canvas |
| java/tw/nekomimi/nekogram/settings/BaseNekoXSettingsActivity.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/settings/GhostModeActivity.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/settings/NekoAboutActivity.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/settings/NekoChatSettingsActivity.java | общие компоненты | Canvas |
| java/tw/nekomimi/nekogram/settings/NekoEmojiSettingsActivity.java | общие компоненты | размеры |
| java/tw/nekomimi/nekogram/settings/NekoExperimentalSettingsActivity.java | общие компоненты | размеры |
| java/tw/nekomimi/nekogram/settings/NekoGeneralSettingsActivity.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/settings/NekoPasscodeSettingsActivity.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/settings/NekoSettingsActivity.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/settings/NekoTranslatorSettingsActivity.java | общие компоненты | Canvas |
| java/tw/nekomimi/nekogram/ui/BookmarkManagerActivity.java | общие компоненты | размеры, Canvas |
| java/tw/nekomimi/nekogram/ui/BookmarksActivity.java | общие компоненты | размеры, Canvas |
| java/tw/nekomimi/nekogram/ui/BottomBuilder.kt | общие компоненты | размеры |
| java/tw/nekomimi/nekogram/ui/MessageDetailsActivity.java | общие компоненты | ARGB |
| java/tw/nekomimi/nekogram/ui/NekoDelegateFragment.java | общие компоненты | Canvas |
| java/tw/nekomimi/nekogram/ui/PinnedReactionsActivity.java | общие компоненты | размеры, Canvas |
| java/tw/nekomimi/nekogram/utils/AlertUtil.kt | общие компоненты |  |
| java/tw/nekomimi/nekogram/utils/ProxyUtil.kt | общие компоненты |  |
| java/tw/nekomimi/nekogram/utils/StickersUtil.kt | общие компоненты |  |
| java/app/exteraless/pillstack/pills/weather/WeatherSettingsActivity.java | общие компоненты | Canvas |
| java/app/exteraless/plugins/ui/components/SafeModeBottomSheet.java | общие компоненты | размеры |
| java/app/nimarkogram/messenger/wsbypass/preferences/WsBypassPreferencesActivity.java | нужна проверка |  |
| java/com/exteragram/messenger/ai/ui/GenerateFromMessageBottomSheet.java | общие компоненты | размеры |
| java/com/exteragram/messenger/ai/ui/ResponseAlert.java | общие компоненты |  |
| community/sheet/CommunityAddOptionsSheet.java | общие компоненты |  |
| community/sheet/CommunityInviteOnlySheet.java | общие компоненты | размеры |
| Components/Paint/ColorPickerBottomSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Components/Premium/DoubledLimitsBottomSheet.java | общие компоненты | размеры, Canvas |
| Components/Premium/GiftPremiumBottomSheet.java | общие компоненты | Canvas |
| Components/Premium/LimitReachedBottomSheet.java | общие компоненты | размеры, Canvas |
| Components/Premium/PremiumFeatureBottomSheet.java | общие компоненты | размеры, Canvas |
| Components/Premium/PremiumNotAvailableBottomSheet.java | общие компоненты | размеры |
| Components/Premium/PremiumPreviewBottomSheet.java | общие компоненты | размеры, Canvas |
| Components/Reactions/ChatCustomReactionsEditActivity.java | общие компоненты | размеры, Canvas |
| Components/voip/PrivateVideoPreviewDialog.java | общие компоненты | размеры, ARGB, Canvas |
| Stories/recorder/EmojiBottomSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Stories/recorder/GallerySheet.java | общие компоненты | ARGB |
| Stories/recorder/StoryLinkSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Stories/recorder/StoryPrivacyBottomSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Stories/recorder/StoryThemeSheet.java | общие компоненты | размеры |
| Stories/recorder/TestCameraFragment.java | общие компоненты |  |
| java/tw/nekomimi/nekogram/ui/cells/HeaderCell.java | общие компоненты | размеры |
| java/app/exteraless/plugins/ui/components/templates/UniversalFragment.java | общие компоненты |  |
| java/com/exteragram/messenger/plugins/ui/components/InstallPluginBottomSheet.java | общие компоненты |  |
| Components/Paint/Views/StoryLinkPreviewDialog.java | общие компоненты | размеры, ARGB, Canvas |
| Components/poll/sheets/CountrySelectBottomSheet.java | общие компоненты | размеры, Canvas |
| Components/poll/sheets/PollStatisticsBottomSheet.java | общие компоненты |  |
| Components/Premium/boosts/BoostPagerBottomSheet.java | общие компоненты | Canvas |
| Components/Premium/boosts/BoostViaGiftsBottomSheet.java | общие компоненты |  |
| Components/Premium/boosts/DarkFragmentWrapper.java | общие компоненты |  |
| Components/Premium/boosts/GiftInfoBottomSheet.java | общие компоненты |  |
| Components/Premium/boosts/PremiumPreviewGiftLinkBottomSheet.java | общие компоненты |  |
| Components/Premium/boosts/PremiumPreviewGiftSentBottomSheet.java | общие компоненты | размеры, Canvas |
| Components/Premium/boosts/ReassignBoostBottomSheet.java | общие компоненты | размеры, ARGB, Canvas |
| Components/Premium/boosts/SelectorBottomSheet.java | общие компоненты |  |
| Components/Premium/boosts/UserSelectorBottomSheet.java | общие компоненты | размеры, Canvas |
| Components/Premium/boosts/adapters/BoostAdapter.java | общие компоненты |  |
| kotlin/app/exteraless/appearance/AppearanceConfig.kt | прямое |  |
