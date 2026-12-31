# AGENTS.md — Consignes IA & Garde-fous (PreciousTracker)

Règles concises chargées à chaque session. Pour la carte d'architecture complète (ordre de lecture, diagrammes Mermaid, points d'entrée, flux, **invariants durs vs choix évolutifs** et ADR), consulter [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## 1. Contraintes non négociables
- **Wear OS autonome & confidentiel (ADR-07 / ADR-08) :** `standalone = true` sur `:wear`, **zéro permission `INTERNET`**, zéro SDK réseau/analytics, `android:allowBackup="false"` sur `:wear` et `:phone`, notifications en `VISIBILITY_PRIVATE`. La sync compagnon optionnelle utilise exclusivement `play-services-wearable` en local (`CapabilityClient`, `MessageClient.sendRequest`, `ChannelClient`) filtré sur `node.isNearby == true` — **`DataClient` cloud interdit**. **Jamais deux maîtres simultanés** : `:phone` fonctionne en `AutonomousLocal` (JSON atomique via `LocalSnapshotStore` + `LocalTrackingController`, sans Room) ou en cache companion sticky après migration.
- **Langues :** parité stricte Anglais (`values/strings.xml`) et Français (`values-fr/strings.xml`), filtrées via `localeFilters += listOf("en", "fr")`, **zéro emoji** dans les textes UI et notifications.
- **Cohabitation montre :** `debug` et `staging` conservent `applicationIdSuffix = ".debug"` pour cohabiter sans risque avec `release` (`com.diabb.precioustracker`). Privilégier `staging` pour mesurer les performances réelles (R8 + Baseline Profile + profilable). **Ne jamais distribuer un build `staging` publiquement** (signé clé debug — voir `CONTRIBUTING.md`).

## 2. Règles d'ingénierie clés
- **Flux & état :** UDF stricte (`XxxRoute` stateful Hilt + `XxxScreen` stateless `@Immutable`). Toute mutation passe par `TrackingController` (`syncAfterMutation()` vs `syncRemindersOnly()`), avec `withContext(NonCancellable)` avant fermeture d'écran sous Navigation 3.
- **Wear Compose M3 :** associer `ScreenScaffold(scrollState = ...)` et `EdgeButton` scrollable aux `TransformingLazyColumn` ; monter les `AlertDialog` conditionnellement (`if (showDialog)`) avec `PreciousDialogConfirmButton` / `PreciousDialogDismissButton` ; envelopper `TimePicker` / `DatePicker` dans `PreciousPickerScaffold` ; protéger les suppressions de cartes par `SwipeToReveal`.
- **Base de données & R8 :** toute future `Migration` recréant `wear_sessions` doit recréer les triggers SQLite de `PreciousDatabase.onCreate`. Ne pas ajouter de règles `-keep` redondantes dans `wear/proguard-rules.pro` (vérifier via `./gradlew :wear:analyzeStagingR8Config`).
- **Tests hors-ligne :** Robolectric tourne 100 % hors-ligne sur SDK 34 (`syncRobolectricSdk` + `robolectricSdk34` dans `gradle/libs.versions.toml`) ; mettre à jour cette coordonnée lors d'une montée de version Robolectric si la révision attendue change.
- **Diagnostic & correctifs :** face à un bug ou un échec CI, regarder au-delà du seul message signalé — vérifier l'ensemble du diff concerné (occurrences similaires, conventions locales, effets de bord et cas limites métier) pour éviter les allers-retours.

## 3. Vérification obligatoire
```bash
./gradlew :shared:test :shared:koverHtmlReport :shared:koverVerify :wear:testDebugUnitTest :phone:testDebugUnitTest :wear:koverHtmlReportDebug :wear:koverVerifyDebug :phone:koverHtmlReportDebug :phone:koverVerifyDebug detekt ktlintCheck :wear:lintDebug :phone:lintDebug :wear:compileDebugAndroidTestKotlin :phone:compileDebugAndroidTestKotlin :wear:assembleDebug :phone:assembleDebug :wear:assembleStaging :phone:assembleStaging
```
