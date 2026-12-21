# Structure du Projet PreciousTracker

> Structure réelle du dépôt (fidèle au code). Documents de planification companion liés :
> [COMPANION_APP_INSTRUCTIONS.md](./COMPANION_APP_INSTRUCTIONS.md),
> [PLAN_IMPLEMENTATION.md](./PLAN_IMPLEMENTATION.md),
> [WEAR_INSTALLER_ANALYSIS.md](./WEAR_INSTALLER_ANALYSIS.md).

## Vue d'ensemble

```
PreciousTracker/
├── app/                                    # Module principal (Wear OS)
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/diabb/precioustracker/
│   │   │   │   ├── core/                   # 📦 Couches cœur
│   │   │   │   │   ├── backup/             # Export/Import JSON
│   │   │   │   │   │   ├── BackupManager.kt
│   │   │   │   │   │   └── BackupFileStore.kt
│   │   │   │   │   ├── data/               # Persistance locale
│   │   │   │   │   │   ├── Entities.kt     # Room entities
│   │   │   │   │   │   ├── Daos.kt         # Data Access Objects
│   │   │   │   │   │   ├── PreciousDatabase.kt
│   │   │   │   │   │   ├── PreferencesStore.kt  # DataStore settings
│   │   │   │   │   │   └── Converters.kt
│   │   │   │   │   ├── domain/             # Logique métier pure
│   │   │   │   │   │   ├── Models.kt       # AppSettings, SessionSummary, etc.
│   │   │   │   │   │   ├── WearEngine.kt   # Moteur de calcul pur
│   │   │   │   │   │   ├── TrackingController.kt  # Façade unique
│   │   │   │   │   │   ├── Clock.kt        # TimeSource injectable
│   │   │   │   │   │   ├── SurfaceSync.kt
│   │   │   │   │   │   ├── ReminderCoordinator.kt
│   │   │   │   │   │   └── DurationFormat.kt
│   │   │   │   │   ├── designsystem/       # UI theme Wear Compose
│   │   │   │   │   │   ├── PreciousTheme.kt
│   │   │   │   │   │   ├── PreciousColors.kt
│   │   │   │   │   │   ├── PreciousTypography.kt
│   │   │   │   │   │   ├── PreciousMotion.kt
│   │   │   │   │   │   ├── OneRingProgressIndicator.kt
│   │   │   │   │   │   ├── OneRingRangeRenderer.kt
│   │   │   │   │   │   ├── PreciousDialogButtons.kt
│   │   │   │   │   │   ├── PreciousPickerScaffold.kt
│   │   │   │   │   │   └── TrackerEffects.kt
│   │   │   │   │   └── di/                 # Hilt modules
│   │   │   │   │       └── CoreModule.kt
│   │   │   │   ├── feature/                # 🎬 Écrans UI (par feature)
│   │   │   │   │   ├── tracker/            # Écran principal de suivi
│   │   │   │   │   │   ├── TrackerScreen.kt
│   │   │   │   │   │   └── TrackerViewModel.kt
│   │   │   │   │   ├── history/            # Historique & sessions
│   │   │   │   │   │   ├── HistoryScreen.kt
│   │   │   │   │   │   ├── HistoryViewModel.kt
│   │   │   │   │   │   ├── AddSessionScreen.kt
│   │   │   │   │   │   ├── RemoveWearTimeScreen.kt
│   │   │   │   │   │   ├── WearRangeDial.kt
│   │   │   │   │   │   └── WearRangeDialLogic.kt
│   │   │   │   │   ├── medical/            # Suivi spermogrammes
│   │   │   │   │   │   ├── MedicalScreen.kt
│   │   │   │   │   │   ├── MedicalViewModel.kt
│   │   │   │   │   │   └── AddSpermTestScreen.kt
│   │   │   │   │   ├── settings/           # Réglages
│   │   │   │   │   │   ├── SettingsScreen.kt
│   │   │   │   │   │   ├── SettingsViewModel.kt
│   │   │   │   │   │   ├── SettingsComponents.kt
│   │   │   │   │   │   ├── SettingsDialogs.kt
│   │   │   │   │   │   ├── SettingsFeedback.kt
│   │   │   │   │   │   └── SettingsSections.kt
│   │   │   │   │   ├── hub/                # Menu "Plus"
│   │   │   │   │   │   └── MoreScreen.kt
│   │   │   │   │   └── TestTags.kt
│   │   │   │   ├── navigation/             # 🧭 Navigation 3
│   │   │   │   │   └── Routes.kt           # Clés typées @Serializable
│   │   │   │   ├── surfaces/               # 📡 Intégrations système Wear OS
│   │   │   │   │   ├── tile/               # Tuile Wear OS
│   │   │   │   │   │   └── PreciousTileService.kt
│   │   │   │   │   ├── complication/       # Complication cadran
│   │   │   │   │   │   └── PreciousComplicationService.kt
│   │   │   │   │   ├── notifications/      # Notifications & receivers
│   │   │   │   │   │   ├── NotificationDispatcher.kt
│   │   │   │   │   │   ├── NotificationActionReceiver.kt
│   │   │   │   │   │   ├── SystemTimeChangeReceiver.kt
│   │   │   │   │   │   └── WorkReminderCoordinator.kt
│   │   │   │   │   └── worker/             # WorkManager
│   │   │   │   │       └── ReminderWorkers.kt
│   │   │   │   ├── MainActivity.kt         # Point d'entrée principal
│   │   │   │   └── PreciousApp.kt          # Application Hilt
│   │   │   └── res/                        # 🎨 Ressources
│   │   │       ├── values/                 # Strings EN
│   │   │       │   ├── strings.xml
│   │   │       │   ├── dimens.xml
│   │   │       │   └── styles.xml
│   │   │       ├── values-fr/              # Strings FR
│   │   │       │   └── strings.xml
│   │   │       ├── drawable/               # Icônes vectorielles
│   │   │       │   ├── ic_*.xml
│   │   │       │   ├── splash_icon.xml
│   │   │       │   └── tile_preview.xml
│   │   │       ├── drawable-xxxhdpi/       # Icône adaptative foreground
│   │   │       │   └── ic_launcher_foreground.png
│   │   │       ├── font/                   # Police Tengwar (tngani.ttf)
│   │   │       ├── mipmap-anydpi/          # Icônes launcher
│   │   │       │   ├── ic_launcher.xml
│   │   │       │   └── ic_launcher_round.xml
│   │   │       └── xml/                    # Configuration XML
│   │   │           └── data_extraction_rules.xml
│   │   │   ├── baseline-prof.txt           # Baseline Profile AOT
│   │   │   └── AndroidManifest.xml         # standalone=true, permissions
│   │   │
│   │   ├── test/                           # 🧪 Tests unitaires (Robolectric)
│   │   │   ├── java/com/diabb/precioustracker/
│   │   │   │   ├── core/
│   │   │   │   │   ├── backup/
│   │   │   │   │   ├── data/
│   │   │   │   │   └── domain/
│   │   │   │   ├── feature/
│   │   │   │   │   ├── history/
│   │   │   │   │   ├── medical/
│   │   │   │   │   ├── settings/
│   │   │   │   │   └── tracker/
│   │   │   │   ├── surfaces/
│   │   │   │   │   ├── complication/
│   │   │   │   │   ├── notifications/
│   │   │   │   │   ├── tile/
│   │   │   │   │   └── worker/
│   │   │   │   ├── FakeTimeSource.kt
│   │   │   │   ├── MainActivityLaunchConfigTest.kt
│   │   │   │   ├── MainDispatcherRule.kt
│   │   │   │   └── PreciousTestRule.kt
│   │   │   └── resources/
│   │   │       └── robolectric.properties
│   │   │
│   │   └── androidTest/                    # 📱 Tests instrumentés
│   │       └── java/com/diabb/precioustracker/
│   │           └── SmokeInstrumentedTest.kt
│   │
│   ├── schemas/                            # Schémas Room exportés (1.json, 2.json)
│   ├── proguard-rules.pro                  # Règles R8 (vide, consumer rules AAR)
│   └── build.gradle.kts                    # Config module app
│
├── gradle/
│   └── libs.versions.toml                  # 🎚️ Version catalog
├── build.gradle.kts                        # Config root
├── settings.gradle.kts                     # Modules Gradle
├── gradle.properties
├── gradlew / gradlew.bat
│
├── docs/
│   ├── ARCHITECTURE.md                     # 📖 Doc architecture détaillée
│   ├── V2_BLUEPRINT.md                     # 🏗️ Blueprint v2 (archivé)
│   └── screenshots/                        # 📸 Captures d'écran
│
├── .github/
│   ├── actions/
│   │   └── setup-android/
│   │       └── action.yml                  # Action composite setup SDK/JDK
│   ├── workflows/
│   │   ├── ci.yml                          # 🔄 CI (tests, lint, build, émulateur)
│   │   └── release.yml                     # 🚀 Release automatisée
│   └── dependabot.yml                      # Mises à jour dépendances
│
├── config/
│   └── detekt/                             # 🔍 Config detekt
│       └── detekt.yml
│
├── third_party/
│   └── tengwar-annatar/                    # 📝 Police tierce
│       ├── *.ttf
│       ├── readme.txt
│       └── tngandoc.pdf
│
├── COMPANION_APP_INSTRUCTIONS.md           # Planification companion (Data Layer)
├── PLAN_IMPLEMENTATION.md                  # Plan d'implémentation companion (7 phases)
├── WEAR_INSTALLER_ANALYSIS.md              # Analyse distribution Wear Installer
├── PROJECT_STRUCTURE.md                    # Ce fichier
├── AGENTS.md                               # Consignes IA
├── README.md                               # 📖 Documentation principale
├── PRIVACY.md                              # 🔒 Politique confidentialité
├── SECURITY.md                             # 🔐 Sécurité
├── CONTRIBUTING.md                         # 🤝 Guide contribution
├── CHANGELOG.md                            # 📝 Historique versions
└── LICENSE                                 # MIT
```

## Résumé architectural

| Couche | Responsabilité | Technologies |
|--------|---------------|--------------|
| **UI (feature/)** | Écrans Compose Wear OS | Wear Compose M3, Navigation 3 |
| **Domain (core/domain/)** | Logique métier pure, calculs | Kotlin, java.time |
| **Data (core/data/)** | Persistance locale | Room, DataStore |
| **Backup (core/backup/)** | Export/Import JSON | kotlinx.serialization |
| **Surfaces (surfaces/)** | Intégrations système | Tiles, Complications, WorkManager |
| **DI (core/di/)** | Injection dépendances | Hilt |
| **Design System (core/designsystem/)** | Thème visuel OLED | Wear Compose M3 |

## Points d'entrée principaux

| Fichier | Rôle |
|---------|------|
| `MainActivity.kt` | Activity launcher, héberge la navigation |
| `PreciousApp.kt` | Application Hilt, initialise WorkManager |
| `PreciousTileService.kt` | Fournisseur de tuile Wear OS |
| `PreciousComplicationService.kt` | Fournisseur de complication |
| `NotificationActionReceiver.kt` | Receiver pour actions notifications |
| `SystemTimeChangeReceiver.kt` | Receiver pour changements système |

## Commandes de build

```bash
# Build debug
./gradlew :app:assembleDebug

# Build staging (R8 + profilable)
./gradlew :app:assembleStaging

# Build release (nécessite keystore)
./gradlew :app:assembleRelease

# Tests complets
./gradlew :app:testDebugUnitTest :app:koverHtmlReportDebug :app:koverVerifyDebug

# Lint & qualité
./gradlew :app:detekt :app:ktlintCheck :app:lintDebug
```
