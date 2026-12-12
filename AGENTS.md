# AGENTS.md — Instructions Techniques & Architecture (PreciousTracker v2)

Ce document sert de référence pour les développeurs et assistants IA intervenant sur **PreciousTracker**.

## 1. Vue d'ensemble
- **Produit :** Application Wear OS autonome (`standalone = true`) de suivi quotidien de la contraception thermique par anneau et des spermogrammes.
- **Confidentialité stricte :** **Zéro permission `INTERNET`**, zéro SDK analytics/crash cloud, `android:allowBackup="false"`, notifications en `VISIBILITY_PRIVATE`. Ne jamais introduire de dépendance réseau.
- **Langues supportées :** Anglais (`values/strings.xml`) et Français (`values-fr/strings.xml`), filtrées via `localeFilters += listOf("en", "fr")`. Toute nouvelle chaîne UI doit être ajoutée dans **les deux** fichiers (zéro emoji dans les textes et notifications).

## 2. Architecture des packages (`com.diabb.precioustracker`)
- `core/data/` : Room (`PreciousDatabase` v2 → `"precious_v2.db"`, `MIGRATION_1_2` ajoutant `abstinenceDays` sur `sperm_tests`, triggers SQLite garantissant une seule session `ACTIVE`/`PAUSED`) + `PreferencesStore` (DataStore `"precious_v2_prefs"`).
- `core/domain/` :
  - `WearEngine` : moteur pur sans état Android (calcul de progression journalière rattachée à la date de début de session, suivi continu au passage de minuit, séries *streak*, barres 7 jours, détection de chevauchement `hasOverlap`, échéance médicale `+90j`, heure d'arrêt prévue).
  - `DurationFormat` & `Models` : formatage des durées et des heures au format système 12h/24h (`formatTimeOfDay`, `formatLocalTime`, `formatEstimatedEnd`), seuils de concentration (`SpermConcentrationThreshold`).
  - `TrackingController` : façade métier unique coordonnant DAO, préférences, rappels (`ReminderCoordinator`) et rafraîchissement Tuile/Complication (`SurfaceSync`).
- `core/backup/` : `BackupManager` et `BackupFileStore` (export/import JSON transactionnel incluant `abstinenceDays` et `notes`, écriture atomique `MediaStore` `IS_PENDING` + dossier privé `exports/`, rotation à 5 fichiers, lecture bornée à `2 Mo`).
- `core/designsystem/` : Thème OLED (`PreciousColors`, `PreciousTypography`, `PreciousMotion`), `OneRingProgressIndicator` & `OneRingRenderer` (inscription du Noir Parler en police Tengwar Annatar `R.font.tngani` sur arc `130°`/`280°` ou cercle complet `360°` pour la Tuile, progression thermique cuivre/braises/or incandescent, cache `Paint`/`Path`/`SweepGradient` + cache GPU `rememberGraphicsLayer(Offscreen)` et mode Ambient sans flou), `PreciousDialogButtons` et `PreciousPickerScaffold`.
- `feature/` : Écrans Wear Compose Material 3 découpés en `XxxRoute` (stateful Hilt) et `XxxScreen` (stateless `@Immutable` + `@WearPreviewDevices`) :
  - `tracker/` (cadran Anneau Unique sur fond noir pur `#000000` + `ScreenScaffold(timeText = {})` + pastille fin estimée + pilule *Terminer* + `OneHandedGesture` + mode Ambient avec anti burn-in et déduplication des ticks par minute),
  - `history/` (liste 30 jours avec requête fenêtrée adaptative 60j+, graphique 7j, détail jour avec `SwipeToReveal`, saisie manuelle via `PreciousPickerScaffold`),
  - `hub/` (`MoreScreen`),
  - `medical/` (spermogrammes avec seuils et abstinence, `SwipeToReveal`, ajustement `±7j` avec aperçu de date),
  - `settings/` (objectif, rappels dont soir sans port + flux 3 états `POST_NOTIFICATIONS`, export/import JSON, réinitialisation).
- `navigation/` : Clés typées `@Serializable` (`NavKey`) propulsées par Jetpack **Navigation 3** (`NavDisplay` + `rememberSwipeDismissableSceneStrategy` + décorateurs `SaveableStateHolder` et `ViewModelStore`).
- `surfaces/` : `PreciousTileService` (ProtoLayout M3 avec anneau Tengwar continu 360° rendu en WebP opaque `InlineImageResource`, `Timeline` multi-minutes jusqu'à 9 min et bouton pilule `compactButton`), `PreciousComplicationService` (`TimeDifferenceComplicationText` + `DynamicFloat` temps réel en port), `NotificationDispatcher` (notifications ponctuelles en `VISIBILITY_PRIVATE` sans notification permanente), `NotificationActionReceiver` (actions *Démarrer* / *Reprendre* / *Terminer*), `WorkReminderCoordinator`, `SystemTimeChangeReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`) et `ReminderWorkers`.

## 3. Règles Wear Compose Material 3 & R8
- Toujours associer `ScreenScaffold(scrollState = ...)` et `EdgeButton` muni de `Modifier.scrollable(columnState, Orientation.Vertical, reverseDirection = true, overscrollEffect = rememberOverscrollEffect())` sur les écrans à `TransformingLazyColumn`.
- Monter les `AlertDialog` conditionnellement (`if (showDialog)`) et utiliser `PreciousDialogConfirmButton` / `PreciousDialogDismissButton` (`core/designsystem/PreciousDialogButtons.kt`, boutons circulaires symétriques `56 dp` distingués par rôle primaire/destructeur).
- Envelopper les écrans `TimePicker` / `DatePicker` dans `PreciousPickerScaffold` (masque le `TimeText` global pour éviter le chevauchement avec l'en-tête du picker, affiche le repère d'étape courbé et intercepte le geste retour sur API 34–35).
- Protéger les suppressions sur les cartes de liste par `SwipeToReveal` destructif (avec `CustomAccessibilityAction` et fermeture automatique au scroll/dialogue) plutôt qu'un tap direct sur toute la carte.
- Ne **pas** ajouter de règles `-keep` manuelles redondantes dans `app/proguard-rules.pro` pour Room, Hilt ou `kotlinx.serialization` (leurs règles consommateurs suffisent avec AGP 9.5 `optimization { enable = true }`). Vérifier via `./gradlew :app:analyzeStagingR8Config`.

## 4. Variantes de Build & Déploiement Montre
- `debug` et `staging` utilisent `applicationIdSuffix = ".debug"` (`com.diabb.precioustracker.debug`) afin de cohabiter sans risque avec l'application `release` (`com.diabb.precioustracker`) installée sur la montre.
- Privilégier `staging` (`./gradlew :app:assembleStaging`) pour valider les performances réelles (R8 activé, Baseline Profile compilé depuis `app/src/main/baseline-prof.txt` + `androidx.profileinstaller`, non-debuggable, profilable).

## 5. Build, Tests Hors-ligne & CI
- Le cache de build Gradle est activé (`org.gradle.caching=true` dans `gradle.properties`) et les 3 jobs GitHub Actions s'exécutent en parallèle.
- Les tests Robolectric (y compris les tests UI Compose) tournent **100 % hors-ligne** sur SDK 34 (`app/src/test/resources/robolectric.properties`) : la tâche `syncRobolectricSdk` copie le JAR `android-all-instrumented` résolu par Gradle (`robolectricSdk34` dans `gradle/libs.versions.toml`) et injecte `-Drobolectric.offline=true`. Lors d'une montée de version de Robolectric, mettre à jour cette coordonnée si la révision attendue change.
- Les triggers SQLite de `PreciousDatabase` étant créés dans `onCreate`, toute future `Migration` qui recréerait `wear_sessions` doit recréer ces triggers.

## 6. Commandes de vérification obligatoires
```bash
./gradlew :app:testDebugUnitTest :app:detekt :app:ktlintCheck :app:lintDebug :app:assembleStaging
```
