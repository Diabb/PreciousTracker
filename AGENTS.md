# AGENTS.md — Instructions Techniques & Architecture (PreciousTracker v2)

Ce document sert de référence pour les développeurs et assistants IA intervenant sur **PreciousTracker**.

## 1. Vue d'ensemble
- **Produit :** Application Wear OS autonome (`standalone = true`) de suivi quotidien de la contraception thermique par anneau et des spermogrammes.
- **Confidentialité stricte :** **Zéro permission `INTERNET`**, zéro SDK analytics/crash cloud, `android:allowBackup="false"`, notifications en `VISIBILITY_PRIVATE`. Ne jamais introduire de dépendance réseau.
- **Langues supportées :** Anglais (`values/strings.xml`) et Français (`values-fr/strings.xml`), filtrées via `localeFilters += listOf("en", "fr")`. Toute nouvelle chaîne UI doit être ajoutée dans **les deux** fichiers (zéro emoji dans les textes et notifications).

## 2. Architecture des packages (`com.diabb.precioustracker`)
- `core/data/` : Room (`PreciousDatabase` → `"precious_v2.db"`, triggers SQLite garantissant une seule session `ACTIVE`/`PAUSED`) + `PreferencesStore` (DataStore `"precious_v2_prefs"`).
- `core/domain/` :
  - `WearEngine` : moteur pur sans état Android (calcul de progression journalière rattachée à la date de début de session, suivi continu au passage de minuit, séries *streak*, barres 7 jours, détection de chevauchement `hasOverlap`, échéance médicale `+90j`).
  - `TrackingController` : façade métier unique coordonnant DAO, préférences, rappels (`ReminderCoordinator`) et rafraîchissement Tuile/Complication (`SurfaceSync`).
- `core/backup/` : `BackupManager` et `BackupFileStore` (export/import JSON transactionnel, écriture atomique `MediaStore` `IS_PENDING` + dossier privé `exports/`, rotation à 5 fichiers, lecture bornée à `2 Mo`).
- `core/designsystem/` : Thème OLED (`PreciousColors`, `PreciousTypography`, `PreciousMotion`), `PreciousDial` et `ElvishRunes` (rendu mis en cache GPU via `drawWithCache`).
- `feature/` : Écrans Wear Compose Material 3 découpés en `XxxRoute` (stateful Hilt) et `XxxScreen` (stateless `@Immutable` + `@WearPreviewDevices`) :
  - `tracker/` (cadran principal + `OneHandedGesture` + mode Ambient),
  - `history/` (liste 30 jours, graphique 7j, détail jour, saisie manuelle),
  - `hub/` (`MoreScreen`),
  - `medical/` (spermogrammes, ajustement `±7j`),
  - `settings/` (objectif, rappels + flux 3 états `POST_NOTIFICATIONS`, export/import JSON, réinitialisation).
- `navigation/` : Clés typées `@Serializable` (`NavKey`) propulsées par Jetpack **Navigation 3** (`NavDisplay` + `rememberSwipeDismissableSceneStrategy` + décorateurs `SaveableStateHolder` et `ViewModelStore`).
- `surfaces/` : `PreciousTileService` (ProtoLayout M3), `PreciousComplicationService`, `NotificationDispatcher`, `WorkReminderCoordinator`, `SystemTimeChangeReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`) et `ReminderWorkers`.

## 3. Règles Wear Compose Material 3 & R8
- Toujours associer `ScreenScaffold(scrollState = ...)` et `EdgeButton` muni de `Modifier.scrollable(columnState, Orientation.Vertical, reverseDirection = true, overscrollEffect = rememberOverscrollEffect())` sur les écrans à `TransformingLazyColumn`.
- Monter les `AlertDialog` conditionnellement (`if (showDialog)`) et utiliser `PreciousDialogConfirmButton` / `PreciousDialogDismissButton` (`core/designsystem/PreciousDialogButtons.kt`, boutons circulaires symétriques `56 dp` distingués par rôle primaire/destructeur).
- Ne **pas** ajouter de règles `-keep` manuelles redondantes dans `app/proguard-rules.pro` pour Room, Hilt ou `kotlinx.serialization` (leurs règles consommateurs suffisent avec AGP 9.5 `optimization { enable = true }`). Vérifier via `./gradlew :app:analyzeStagingR8Config`.

## 4. Variantes de Build & Déploiement Montre
- `debug` et `staging` utilisent `applicationIdSuffix = ".debug"` (`com.diabb.precioustracker.debug`) afin de cohabiter sans risque avec l'application `release` (`com.diabb.precioustracker`) installée sur la montre.
- Privilégier `staging` (`./gradlew :app:assembleStaging`) pour valider les performances réelles (R8 activé, non-debuggable, profilable).

## 5. Build, Tests Hors-ligne & CI
- Le cache de build Gradle est activé (`org.gradle.caching=true` dans `gradle.properties`) et les 3 jobs GitHub Actions s'exécutent en parallèle.
- Les tests Robolectric tournent **100 % hors-ligne** : la tâche `syncRobolectricSdk` copie les JAR `android-all-instrumented` résolus par Gradle (`robolectricSdk34` et `robolectricSdk35` dans `gradle/libs.versions.toml`) et injecte `-Drobolectric.offline=true`. Lors d'une montée de version de Robolectric, mettre à jour ces deux coordonnées si la révision attendue change.
- Les triggers SQLite de `PreciousDatabase` étant créés dans `onCreate`, toute future `Migration` qui recréerait `wear_sessions` doit recréer ces triggers.

## 6. Commandes de vérification obligatoires
```bash
./gradlew :app:testDebugUnitTest :app:detekt :app:ktlintCheck :app:lintDebug :app:assembleStaging
```
