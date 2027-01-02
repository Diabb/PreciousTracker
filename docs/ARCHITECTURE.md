# Architecture & Guide de Compréhension — PreciousTracker

Document d'architecture **pérenne** destiné à toute personne (développeur humain ou assistant IA) souhaitant comprendre rapidement le fonctionnement, les flux et les garde-fous de **PreciousTracker** sans brider son évolution future.

> Pour les consignes opérationnelles synthétiques chargées en priorité par les assistants IA, voir [AGENTS.md](../AGENTS.md).

---

## Lecture rapide (par où commencer)

Pour se forger une carte mentale exacte du projet en quelques minutes :

1. **Contrat & configuration :** [AGENTS.md](../AGENTS.md), [`wear/build.gradle.kts`](../wear/build.gradle.kts), [`gradle/libs.versions.toml`](../gradle/libs.versions.toml).
2. **Points d'entrée système :** [`AndroidManifest.xml`](../wear/src/main/AndroidManifest.xml) et [`MainActivity.kt`](../wear/src/main/java/com/diabb/precioustracker/MainActivity.kt).
3. **Cœur métier & persistance :** [`WearEngine.kt`](../wear/src/main/java/com/diabb/precioustracker/core/domain/WearEngine.kt), [`TrackingController.kt`](../wear/src/main/java/com/diabb/precioustracker/core/domain/TrackingController.kt), [`PreciousDatabase.kt`](../wear/src/main/java/com/diabb/precioustracker/core/data/PreciousDatabase.kt), [`PreferencesStore.kt`](../wear/src/main/java/com/diabb/precioustracker/core/data/PreferencesStore.kt).
4. **Navigation :** [`Routes.kt`](../wear/src/main/java/com/diabb/precioustracker/navigation/Routes.kt) (clés typées Navigation 3).
5. **Surfaces OS :** [`PreciousTileService.kt`](../wear/src/main/java/com/diabb/precioustracker/surfaces/tile/PreciousTileService.kt), [`PreciousComplicationService.kt`](../wear/src/main/java/com/diabb/precioustracker/surfaces/complication/PreciousComplicationService.kt), [`WorkReminderCoordinator.kt`](../wear/src/main/java/com/diabb/precioustracker/surfaces/notifications/WorkReminderCoordinator.kt).
6. **Qualité & CI :** [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) et [`PreciousTestRule.kt`](../wear/src/test/java/com/diabb/precioustracker/PreciousTestRule.kt).

---

## 1. Produit, Form Factor & Contraintes Dures

- **Produit :** Application **Wear OS autonome** (`com.google.android.wearable.standalone = true`) de suivi quotidien du port de l'anneau de contraception thermique et des résultats de spermogrammes, avec **application compagnon Android optionnelle** (`:phone`).
- **Plateforme :** Mono-repo Gradle 3 modules :
  - `:shared` — Kotlin JVM pur (contrats filaires `@Serializable`, `BackupPayloadV1`, `GzipCodec`, constantes et analytique pure `SnapshotAnalytics`).
  - `:wear` — Wear OS autonome (`minSdk = 34`, `targetSdk = 36`, `compileSdk = 37.1`, Wear Compose Material 3, Hilt, Room, DataStore, WorkManager, ProtoLayout / Tiles, Watch Face Complications, Jetpack Navigation 3).
  - `:phone` — Compagnon Android optionnel (`minSdk = 29`, `targetSdk = 36`, `compileSdk = 37.1`, Material 3, Hilt, Navigation 3, stockage JSON atomique `filesDir/companion_state_v1.json`, sans Room ; mode autonome téléphone seul ou cache companion synchronisé — voir **ADR-08**).
- **Confidentialité non négociable :**
  - **Zéro permission `INTERNET`** sur `:wear` et `:phone`, et zéro dépendance réseau, analytics ou crash reporting cloud (`DataClient` cloud exclu — voir **ADR-07**).
  - `android:allowBackup="false"` et règles `data_extraction_rules.xml` restrictives.
  - Notifications en `VISIBILITY_PRIVATE` par défaut (notification de suivi persistante configurable et opt-in sur `:phone`, désactivée par défaut, sans service au premier plan ; visibilité écran verrouillé activable explicitement par l'utilisateur).
- **Internationalisation :** Anglais (`values/strings.xml`) et Français (`values-fr/strings.xml`) filtrés via `localeFilters += listOf("en", "fr")`. Parité stricte entre les deux langues et **zéro emoji** dans les chaînes UI et notifications.

---

## 2. Topologie des Couches & Packages

Tous les sources résident sous `wear/src/main/java/com/diabb/precioustracker/`.

```mermaid
flowchart TD
    subgraph UI["UI & Navigation"]
        Main["MainActivity + Navigation 3 (Routes)"]
        Features["feature/* (tracker, history, hub, medical, settings)"]
        DS["core/designsystem (Theme, OneRing, Dialogs, PickerScaffold)"]
    end

    subgraph OS["Surfaces Wear OS (surfaces/*)"]
        Tile["PreciousTileService"]
        Comp["PreciousComplicationService"]
        Notif["NotificationDispatcher + NotificationActionReceiver"]
        Workers["WorkReminderCoordinator + ReminderWorkers + SystemTimeChangeReceiver"]
    end

    subgraph Domain["Cœur Métier (core/domain)"]
        Controller["TrackingController (façade unique)"]
        Engine["WearEngine (moteur pur sans Android)"]
        Contracts["ReminderCoordinator / SurfaceSync / TimeSource"]
    end

    subgraph Storage["Persistance & Sauvegarde"]
        Data["core/data (Room PreciousDatabase + DataStore PreferencesStore)"]
        Backup["core/backup (BackupManager + BackupFileStore)"]
    end

    subgraph Shared["Module :shared (Kotlin JVM pur)"]
        SharedDomain["DomainValidation, DurationFormat, SnapshotAnalytics, WearTimeRemoval"]
        SharedProto["WearProtocol, BackupPayloadV1, GzipCodec"]
    end

    subgraph Mobile["Application :phone (Compagnon / Autonome)"]
        MobileUI["MainActivity (Nav 3 multi-backstack) + feature/*"]
        MobileRepo["CompanionRepository + DataLayerWatchBridge + LocalTrackingController"]
        MobileStore["LocalSnapshotStore (JSON atomique) + MobileModeStore"]
        MobileRem["MobileReminderScheduler + MobileReminderReceiver"]
    end

    Main --> Features
    Features --> DS
    Features --> Controller
    Features --> Engine
    Features --> Backup

    Tile --> Controller
    Tile --> DS
    Comp --> Controller
    Notif --> Controller
    Workers --> Controller

    Controller --> Engine
    Controller --> Data
    Controller --> Contracts
    Engine --> SharedDomain
    Contracts -. implémenté par .-> Workers
    Contracts -. implémenté par .-> Tile
    Contracts -. implémenté par .-> Comp
    Backup --> Data
    Backup --> Controller
    Backup --> SharedDomain

    MobileUI --> MobileRepo
    MobileRepo --> MobileStore
    MobileRepo --> SharedDomain
    MobileRepo --> SharedProto
    MobileRepo --> MobileRem
    MobileRepo -. "Data Layer local-only (isNearby)" .-> Controller
```

### Responsabilités par module et package

| Package | Rôle | Dépendances notables |
|---|---|---|
| `:shared` (`shared/domain`, `shared/protocol`, `shared/backup`) | Contrats filaires `@Serializable`, `BackupPayloadV1`, `GzipCodec`, `DomainConstants`, `DomainValidation`, `DurationFormat`, `SnapshotAnalytics`, `WearTimeRemoval`. | Kotlin stdlib, `kotlinx.serialization`, `java.time` |
| `core/data/` (`:wear`) | Source de vérité locale montre : Room (`PreciousDatabase` v2 → `precious_v2.db`, entités `WearSessionEntity`, `WearSegmentEntity`, `SpermTestEntity`, `Daos`, `Converters`) et DataStore (`PreferencesStore` → `precious_v2_prefs`). | Room, DataStore |
| `core/domain/` (`:wear`) | Adaptation et orchestration : `WearEngine` (délègue les calculs à `SnapshotAnalytics` / `WearTimeRemoval` de `:shared`), `TrackingController` (façade unique de lecture/écriture), `Models`, `Clock` (`TimeSource`), interfaces `ReminderCoordinator` et `SurfaceSync`. | `:shared`, `core/data` |
| `core/backup/` (`:wear`) | Export/import JSON transactionnel (`BackupManager`) et persistance fichiers (`BackupFileStore` : `MediaStore IS_PENDING` + copie privée `exports/`, rotation 5 fichiers, lecture bornée `2 Mio`). | `:shared`, `core/data`, `core/domain` |
| `core/designsystem/` (`:wear`) | Système visuel OLED (`PreciousTheme`, `PreciousColors`, `PreciousTypography`, `PreciousMotion`, `TrackerEffects`), composants partagés (`OneRingProgressIndicator` / `OneRingRenderer`, `OneRingRangeRenderer`, `PreciousDialogButtons`, `PreciousPickerScaffold`). | Wear Compose M3 |
| `core/di/` (`:wear`) | Câblage Hilt (`CoreModule`) reliant base Room, `TimeSource`, `WorkReminderCoordinator` et `WearSurfaceSync`. | Hilt |
| `navigation/` (`:wear`) | Clés typées `@Serializable` (`NavKey`) pour Navigation 3 (`HomeRoute`, `DayDetailNavKey`, `AddSessionNavKey`, `RemoveWearTimeNavKey`, `MedicalNavKey`, `AddSpermTestNavKey`, `SettingsNavKey`). | Navigation 3 |
| `feature/*` (`:wear`) | Écrans découpés en `XxxRoute` (stateful Hilt + `collectAsStateWithLifecycle`) et `XxxScreen` (stateless `@Immutable` + `@WearPreviewDevices`) : `tracker`, `history` (dont le cadran 24h `WearRangeDial` pour `AddSessionScreen` / `RemoveWearTimeScreen`), `hub`, `medical`, `settings`. | `core/domain`, `core/designsystem`, `core/backup` |
| `surfaces/*` (`:wear`) | Intégrations système Wear OS : Tuile (`tile/`), Complication (`complication/`), Notifications & Receivers (`notifications/`), Workers périodiques/ponctuels (`worker/`), Data Layer compagnon (`companion/` : `WatchCommandHandler`, `WatchWearableListenerService`). | ProtoLayout, Wear Tiles, WatchFace Complications, WorkManager, Wearable Data Layer |
| `:phone` (`core/*`, `feature/*`, `navigation/`) | Compagnon / autonome téléphone : `LocalSnapshotStore` (JSON atomique sans Room), `LocalTrackingController`, `CompanionRepository`, `DataLayerWatchBridge` (`isNearby`), `MobileReminderScheduler` / `MobileReminderReceiver`, `MainActivity` (Navigation 3 multi-backstack, `core-splashscreen`, demande unique `POST_NOTIFICATIONS` au premier lancement sur Android 13+), `feature/*` (`tracker`, `history` avec onglets M3E `7j`/`30j`/`90j`, grille de 6 stats, évolution mensuelle, profil de port et calendrier mensuel interactif, `medical`, `settings` avec mise à jour montre hors-ligne, `widget` Jetpack Glance 2×2 et 4×2). | Material 3, Jetpack Glance, Hilt, Navigation 3, Wearable Data Layer, `:shared` |

---

## 3. Points d'Entrée & Surfaces Système

| Composant | Type Android | Déclencheur | Rôle principal |
|---|---|---|---|
| `PreciousApp` | `Application` (`HiltAndroidApp`, `Configuration.Provider`) | Démarrage du processus | Initialise Hilt, configure `WorkManager` via `HiltWorkerFactory`, crée les canaux de notification. |
| `MainActivity` | `ComponentActivity` (`LAUNCHER`) | Tap icône, Tuile, Complication, Notification | Héberge `AppScaffold`, `NavDisplay` (Navigation 3 + `SwipeDismissableSceneStrategy`), `HorizontalPager` racine (Tracker / Historique / Plus) et le mode Ambient. |
| `PreciousTileService` | `TileService` (`BIND_TILE_PROVIDER`) | Carrousel de tuiles Wear OS / clic action | Rend l'anneau 360° en WebP opaque (`InlineImageResource`), génère une `Timeline` multi-minutes (jusqu'à 9 min) et gère les actions directes (démarrer/pause/reprendre/terminer). |
| `PreciousComplicationService` | `SuspendingComplicationDataSourceService` | Cadran Wear OS (`SHORT_TEXT`, `RANGED_VALUE`) | Expose la progression temps réel via `TimeDifferenceComplicationText` et `DynamicFloat` sans réveil fréquent. |
| `NotificationActionReceiver` | `BroadcastReceiver` (non exporté) | Bouton d'action sur notification | Exécute *Démarrer*, *Reprendre* ou *Terminer* en arrière-plan via `goAsync()` puis synchronise rappels et surfaces. |
| `SystemTimeChangeReceiver` | `BroadcastReceiver` (non exporté) | `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED` | Invalide le cache de planification et replanifie rappels + rafraîchit Tuile/Complication. |
| `ReminderWorkers` | `CoroutineWorker` (Hilt) | `WorkManager` (`WorkReminderCoordinator`) | Déclenche les alertes ponctuelles : objectif atteint, pause prolongée, rappel matin, rappel d'oubli (soir). |

---

## 4. Flux Clés Lecture / Écriture

### 4.1 Flux de mutation et synchronisation aval

Toutes les mutations utilisateur (UI, Tuile, bouton de notification) passent par `TrackingController`, qui constitue le **point unique de coordination** :

```mermaid
flowchart LR
    Trigger["UI / Tile / NotificationActionReceiver"] --> TC["TrackingController"]
    TC -->|"Transaction DAO ou DataStore"| Storage["Room / DataStore"]
    TC -->|"syncRemindersOnly()"| Rem["WorkReminderCoordinator -> WorkManager"]
    TC -->|"syncAfterMutation() -> requestRefresh()"| Surf["WearSurfaceSync -> Tile + Complication"]
```

- **`syncAfterMutation()`** : appelé lors des changements d'état de session ou d'objectif (replanifie les rappels **et** rafraîchit Tuile + Complication).
- **`syncRemindersOnly()`** : appelé pour les préférences de rappels uniquement (évite un rafraîchissement inutile de la Tuile et de la Complication).
- **Horloge injectable (`TimeSource`)** : toutes les lectures temporelles passent par `TimeSource` afin que `WearEngine`, `TrackingController`, les ViewModels et les Workers soient 100 % déterministes en test.

### 4.2 Flux de lecture (UDF)

- Les `ViewModel` combinent les `Flow` Room/DataStore (avec requêtes fenêtrées temporellement, ex. `observeSessionsEndingAfter` ou `observeSessionsOverlapping`), appliquent les calculs purs de `WearEngine`, et exposent un `StateFlow` d'état `@Immutable`.
- Les `XxxRoute` collectent via `collectAsStateWithLifecycle()` et délèguent le rendu pur aux `XxxScreen` stateless (prévisualisables hors Hilt).
- Les écrans de saisie (`AddSessionScreen`, `RemoveWearTimeScreen`, `AddSpermTestScreen`) exécutent la persistance dans `withContext(NonCancellable)` et n'émettent l'événement de fermeture (`Channel` `Saved`) qu'après écriture confirmée, afin d'éviter toute annulation par le `SwipeToDismiss` de Navigation 3.

### 4.3 Flux de sauvegarde et restauration JSON

1. **Export (`BackupManager` + `BackupFileStore`) :** sérialise sessions, segments, spermogrammes (incluant `abstinenceDays` et `note`) et réglages en JSON ; écrit atomiquement via `MediaStore` (`IS_PENDING = 1` → `0`) dans `Documents/PreciousTracker/` et maintient une copie locale dans `files/exports/` (écriture `.tmp` puis renommage) avec rotation aux 5 fichiers les plus récents.
2. **Import :** recherche la sauvegarde valide la plus récente (lecture bornée à `2 Mo`), valide les invariants temporels/chevauchements, puis applique une restauration transactionnelle idempotente avant de resynchroniser rappels et surfaces.

---

## 5. Invariants Durs vs. Choix Évolutifs

Cette distinction évite de casser des contrats critiques tout en laissant toute liberté de refonte sur l'expérience utilisateur.

| Catégorie | Invariants durs (à préserver impérativement) | Choix actuels évolutifs (libres d'être repensés) |
|---|---|---|
| **Confidentialité** | Zéro permission `INTERNET`, zéro SDK réseau/analytics, `allowBackup="false"`, notifications `VISIBILITY_PRIVATE`. | Libellés et organisation des sections de réglages. |
| **Intégrité des données** | Une seule session `ACTIVE`/`PAUSED` garantie par triggers SQLite (`PreciousDatabase.onCreate`, à recréer en cas de migration qui recrée `wear_sessions`). Chevauchements interdits (`WearEngine.hasOverlap`). | Nombre de jours affichés dans l'historique ou forme du graphique. |
| **Calcul métier** | Session rattachée à sa date locale de début (continuité au passage de minuit), `TimeSource` injectable, cohérence entre App, Tuile et Complication. | Granularité des affichages secondaires (ex. fin estimée). |
| **Sauvegarde JSON** | Rétrocompatibilité des imports JSON v2.x, écriture atomique, lecture bornée (`2 Mo`), import transactionnel sans doublon. | Nombre de sauvegardes conservées en rotation (actuellement 5). |
| **Cycle de vie & fiabilité** | Sauvegardes/suppressions critiques protégées par `NonCancellable` avant fermeture d'écran ; gestion de `BOOT_COMPLETED` / `TIME_SET` / `TIMEZONE_CHANGED`. | Découpage interne des ViewModels ou structure du `HorizontalPager`. |
| **Internationalisation** | Parité EN (`values/strings.xml`) et FR (`values-fr/strings.xml`), zéro emoji dans l'UI et les notifications, format horaire respectant le réglage système 12h/24h. | Formulations précises, ton éditorial et hiérarchie visuelle. |
| **Packaging & déploiement** | `debug` et `staging` conservent `applicationIdSuffix = ".debug"` pour cohabiter sans risque avec `release` sur la montre. | Thème visuel, rendu du cadran (`OneRingProgressIndicator`), agencement des cartes et dialogues. |

---

## 6. Décisions d'Architecture (ADR synthétiques)

- **ADR-01 — Room + triggers SQLite + DataStore :** Room stocke les données relationnelles (`wear_sessions` / `wear_segments` / `sperm_tests`) avec des triggers SQLite garantissant au niveau base qu'au plus une session active ou en pause existe ; DataStore stocke les préférences légères (`AppSettings`).
- **ADR-02 — Façade unique `TrackingController` :** centralise les écritures et garantit que chaque mutation déclenche la resynchronisation exacte nécessaire (`syncAfterMutation` vs `syncRemindersOnly`) sans duplication entre UI, Tuile et Receivers.
- **ADR-03 — Jetpack Navigation 3 avec clés `@Serializable` :** pile de navigation explicite (`NavDisplay` + `rememberSwipeDismissableSceneStrategy` + décorateurs `SaveableStateHolder` / `ViewModelStore`), avec `NonCancellable` sur les mutations de fermeture pour résister au geste retour natif Wear OS.
- **ADR-04 — Tuile ProtoLayout `Timeline` + Complication `DynamicFloat` :** limite la consommation batterie en déléguant l'avancement temporel au système Wear OS (timeline multi-minutes + image WebP opaque pour la Tuile ; expressions dynamiques et `TimeDifferenceComplicationText` pour la Complication).
- **ADR-05 — Variante `staging` profilable en `.debug` :** permet de valider R8 (`optimization { enable = true }`) et le Baseline Profile (`wear/src/main/baseline-prof.txt` + `profileinstaller`) directement sur la montre personnelle sans toucher aux données `release`.
- **ADR-06 — Suite Robolectric 100 % hors-ligne :** `syncRobolectricSdk` prépare localement le JAR SDK 34 (`robolectricSdk34` dans `libs.versions.toml`) et active `-Drobolectric.offline=true` afin que les tests unitaires et Compose UI soient reproductibles sans accès réseau en local comme en CI.
- **ADR-07 — Application Compagnon Android optionnelle via Data Layer local-only :**
  - **Topologie 3 modules :** `:shared` (Kotlin JVM pur) porte les contrats `@Serializable`, `BackupPayloadV1`, `GzipCodec` et `SnapshotAnalytics` ; `:wear` (Wear OS) reste la source de vérité en mode compagnon (`standalone = true`, Room + DataStore) ; `:phone` fonctionne hors-ligne depuis un cache atomique (`filesDir/companion_state_v1.json`, sans base Room — étendu en mode autonome téléphone seul par **ADR-08**).
  - **Transport local uniquement :** `CapabilityClient` (`precious_watch` / `precious_companion`), `MessageClient.sendRequest()` (`/precious/cmd/v1`, timeout `8_000 ms`, `serviceScope` non bloquant sans `runBlocking`) et `ChannelClient` (`/precious/snapshot/v1`, `/precious/backup/import/v1`, gzippé et borné à `2 Mio`, debounce montre `400 ms`), avec filtrage strict `node.isNearby == true` et contrôle préalable `GoogleApiAvailability`.
  - **Exclusion de `DataClient` cloud :** `DataClient` est explicitement proscrit car il sauvegarde automatiquement les `DataItem` et `Asset` sur le cloud Google. `:wear` et `:phone` conservent zéro permission `INTERNET` et `android:allowBackup="false"`.
  - **Protection R8 :** `res/raw/keep.xml` (`tools:keep="@array/android_wear_capabilities"`) dans `:wear` et `:phone` évite la suppression des capacités en `staging`/`release`.
- **ADR-08 — Mode autonome téléphone (maître conditionnel sticky, sans Room) :**
  - **Réutilisation sans nouvelle dépendance :** `:phone` réutilise `LocalSnapshotStore` (`companion_state_v1.json`, écriture atomique `.tmp` + `fd.sync()` + `renameTo` sous `Mutex`) et un flag sticky (`MobileModeStore` via `SharedPreferences`) au lieu d'ajouter Room/DataStore.
  - **Un seul maître à tout instant :** tant que `isCompanionMode == false`, `CompanionRepository` route les commandes vers `LocalTrackingController` (moteur local utilisant `SnapshotAnalytics` et `WearTimeRemoval` de `:shared`, avec `withContext(NonCancellable)`). Les rappels locaux via `MobileReminderScheduler` (`AlarmManager.setAndAllowWhileIdle`, `VISIBILITY_PRIVATE`, marge Doze `DAILY_RESCHEDULE_LEAD_SECONDS`) restent actifs en mode autonome **et** en mode compagnon afin d'alerter même si la montre est retirée ou en silencieux.
  - **Cycle de vie complet & perf :** migration unique téléphone → montre via `/precious/backup/import/v1` (refusée si session en cours), changement de montre via export/import JSON, et action explicite *« Passer en mode téléphone seul »* (zone danger) conservant le dernier snapshot local. `:phone` embarque également `phone/src/main/baseline-prof.txt` + `profileinstaller`.
- **ADR-09 — Mise à jour montre 100 % hors-ligne depuis le téléphone (`ChannelClient` + `PackageInstaller`) :**
  - **Confidentialité préservée :** zéro permission `INTERNET` sur `:wear` et `:phone`, zéro `DataClient` cloud. Le transfert d'APK s'effectue exclusivement en local via `ChannelClient` sur `/precious/update/apk/v1` (nœud `isNearby == true`, streaming par blocs de `16 Kio`, taille bornée à `32 Mio`, timeout `120 s`).
  - **Double vérification intégrité & version (`WatchUpdateValidation`) :** avant transfert (téléphone) puis avant notification (montre), comparaison du `packageName` (empêche le mélange `.debug` / `release`), de l'empreinte **SHA-256** du certificat de signature (`GET_SIGNING_CERTIFICATES`), de la taille et de la montée de version (`versionCode > current`).
  - **Installation utilisateur & cleanup :** la montre stocke l'APK de façon atomique (`cacheDir/updates/pending.apk.tmp` → `pending.apk`), émet une notification `VISIBILITY_PRIVATE`, puis `WatchUpdateActivity` déclenche `PackageInstaller.Session.commit()` avec un `PendingIntent` explicite vers `WatchUpdateResultReceiver`. Le cache est nettoyé automatiquement sur `STATUS_SUCCESS`, `ACTION_MY_PACKAGE_REPLACED` ou refus utilisateur.
  - **Permission `REQUEST_INSTALL_PACKAGES` (sideload) :** déclarée uniquement sur `:wear`. Sur One UI Watch où l'interrupteur système peut être masqué, les scripts `install-watch-wifi.sh` / `.ps1` exécutent `appops set <pkg> REQUEST_INSTALL_PACKAGES allow` en best-effort dès la première installation ADB. *Note Play Store :* si une publication Google Play est envisagée ultérieurement, isoler cette permission et l'activité d'installation dans un flavor `sideload` dédié.
- **ADR-10 — Référentiel Wear OS Material 3 Expressive sans dépendance Horologist :**
  - **Conception circulaire & adaptative :** cible `:wear` sur écran rond (validation dès `192 dp`, point de rupture `225 dp`, marges extérieures en pourcentages sur les écrans centrés, fond noir pur `Obsidian`), composants officiels `androidx.wear.compose.material3` (`ScreenScaffold`, `TransformingLazyColumn`, `EdgeButton`, `AlertDialog`, `oneHandedGesture`).
  - **Typographie & accessibilité :** Roboto Flex par défaut avec chiffres tabulaires (`tnum`), absence de mise à l'échelle pour les textes ≥ `20 sp`, vérification visuelle via `@WearPreviewDevices` et `@WearPreviewFontScales` (couvrant la plage ±6 % et les grandes échelles de police).
  - **Exclusion volontaire d'Horologist :** `:wear` utilise déjà Wear Compose `1.7.2` et `minSdk = 34`, au-delà des branches maintenues d'Horologist (`0.7.x` sur Wear Compose `1.5.x`, `0.8.x` sur `1.6.x`, `minSdk = 26`). Les besoins media/auth/cloud DataLayer sont hors périmètre (app autonome hors-ligne).

---

## 7. Boucle Build, Tests & Release

### Variantes de build

| Variante | Application ID | R8 | Usage |
|---|---|---|---|
| `debug` | `com.diabb.precioustracker.debug` | Non | Développement rapide, tests unitaires et UI Robolectric. |
| `staging` | `com.diabb.precioustracker.debug` | Oui + Baseline Profile | Validation performances réelles sur montre et téléphone (non-debuggable, profilable, cohabite avec `release`). |
| `release` | `com.diabb.precioustracker` | Oui + Baseline Profile | Production signée via keystore privé (garde-fou `checkReleaseSigning`). |

### Tests & vérifications locales

- **Conventions Gradle mutualisées :** `buildSrc/` (`PreciousBuildSupport.kt`) centralise la configuration Robolectric hors-ligne et les garde-fous `checkReleaseSigning` / `staging` pour `:wear` et `:phone`.
- **Harness de test :** [`PreciousTestRule.kt`](../wear/src/test/java/com/diabb/precioustracker/PreciousTestRule.kt) fournit un environnement isolé (base Room in-memory, `FakeTimeSource`, `PreferencesStore` isolé, stubs de rappels/surfaces) couvrant moteur, DAO/migrations, backup, ViewModels, Workers, Receivers, Tuile, Complication et écrans Compose.
- **Commande complète de vérification avant PR :**
  voir [`CONTRIBUTING.md`](../CONTRIBUTING.md#-validation-avant-pull-request).

- **Seuil de couverture :** minimum 85 % de lignes sur `:shared` et 64 % sur la variante `debug` (`:wear` et `:phone`) ; rapports HTML dans `shared/build/reports/kover/html/`, `wear/build/reports/kover/htmlDebug/` et `phone/build/reports/kover/htmlDebug/`.

- **Audit R8 :** `./gradlew :wear:analyzeStagingR8Config` (privilégier les règles consommateurs des bibliothèques ; éviter les `-keep` redondants dans `wear/proguard-rules.pro`).

### CI GitHub Actions

- **`.github/workflows/ci.yml`** exécute 4 jobs en parallèle sur push/PR (hors changements purement Markdown/`docs/**`) :
  1. `Quality & Unit Tests` (`ktlintCheck`, `detekt`, `:shared:test`, `:shared:koverHtmlReport`, `:shared:koverVerify`, `:wear:koverHtmlReportDebug`, `:wear:koverVerifyDebug`, `:phone:koverHtmlReportDebug`, `:phone:koverVerifyDebug`)
  2. `Lint & Debug APK` (`:wear:lintDebug`, `:phone:lintDebug`, `:wear:compileDebugAndroidTestKotlin`, `:phone:compileDebugAndroidTestKotlin`, `:wear:assembleDebug`, `:phone:assembleDebug`)
  3. `Staging R8 Check` (`:wear:assembleStaging`, `:phone:assembleStaging` sur PR et `main`)
  4. `Instrumented Tests (Wear OS Emulator)` (`:wear:connectedDebugAndroidTest` sur émulateur Wear OS API 34 sur PR et `main`)
- **`.github/workflows/release.yml`** compile, signe et publie les APKs `release` (`:wear` et `:phone`) sur tag de version.
