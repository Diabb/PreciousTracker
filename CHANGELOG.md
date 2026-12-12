# Journal des Modifications (CHANGELOG)

Toutes les modifications notables apportées au projet **PreciousTracker** sont documentées dans ce fichier.

Le format est basé sur [Keep a Changelog](https://keepachangelog.com/fr/1.0.0/),
et ce projet adhère au [Semantic Versioning](https://semver.org/lang/fr/).

---

## [Non publié] - Audit v2.2.0

### 🔧 Build & CI
- **Validation renforcée du keystore release** : le task `checkReleaseSigning` exécute désormais `keytool -list` sur le keystore pour détecter un fichier corrompu ou un mot de passe incorrect avant le build, au lieu de seulement vérifier la présence du fichier.
- **Documentation build staging** : ajout dans `CONTRIBUTING.md` d'un avertissement explicite interdisant la distribution publique des builds `staging` (signés clé debug).
- **Garde-fou technique staging** : les tâches `bundleStaging`, `publishStaging` et variantes lèvent désormais une `GradleException` — seul `assembleStaging` reste autorisé (CI R8 check).
- **Couverture de code Kover** : plugin Kover 0.9.3 ajouté avec vérification CI (seuil 70% de couverture ligne) et upload du rapport HTML en artifact.
- **Cache Gradle CI** : les 3 jobs CI (`static-and-tests`, `lint-and-debug`, `build-r8`) cachent désormais `~/.gradle/caches` pour accélérer les builds.
- **Dependabot** : nouveau groupe `compose-wear` pour les mises à jour groupées Compose / Wear / Navigation 3 / Lifecycle.
- **Badge couverture** dans le README pointant vers la CI Kover.
- **ADR-001** (`docs/ADR-001-no-internet.md`) : justification formelle de l'invariant "zéro permission INTERNET".
- **Screenshot tests** (`ScreenshotTest`) : 5 captures d'écran de référence (tracker wearing/idle, history, hub, settings) via Compose `captureToImage()`.
- **Baseline Profile élargi** : ajout des classes de navigation secondaire, dialogues, pickers, backup et notifications.

### 🧪 Tests
- **Test instrumenté smoke on-device** : ajout d'un `androidTest` minimal (`SmokeInstrumentedTest`) vérifiant que `MainActivity` se lance sans crash sur Wear OS, avec les dépendances `androidx.test:runner` et `androidx.test:rules`.

### ♻️ Refactoring
- **`PreciousApp.appScope`** : remplacé le `by lazy` par une initialisation explicite dans `onCreate()` via `lateinit var`, pattern plus idiomatique pour un `CoroutineScope` application-level. Choix documenté dans `docs/ARCHITECTURE.md`.

---

## [2.2.0] - 2026-12-12

### ✨ Nouveautés & Design
- **Cadran Anneau Unique (Tengwar)** : nouvel indicateur circulaire (`OneRingProgressIndicator` / `OneRingRenderer`) gravant l'inscription du Noir Parler en police Tengwar Annatar (`tngani.ttf`) sur fond OLED noir absolu `#000000`, avec progression thermique du cuivre-bronze vers les braises et l'or incandescent chauffé à blanc, fondu progressif sur les 2–3 runes suivantes (`SweepGradient` alpha) et mode Ambient (AOD) anti burn-in sans flou.
- **Tuile Wear OS 360°** : anneau Tengwar continu `360°` sur toute la lunette avec pilule d'heure de fin estimée et bouton pilule `compactButton` centré.
- **Icône adaptative & Splash Screen Wear OS** : icône adaptative (foreground + background + monochrome) et icône de démarrage conforme aux directives `48 dp` Wear OS.

### ⚡ Performances & Autonomie
- **Rendu GPU mis en cache** : couche `rememberGraphicsLayer(Offscreen)`, cache de shaders quantifiés et réutilisation thread-safe du moteur de rendu WebP Tuile dans `OneRingRenderer`, plus préchargement asynchrone de la police `tngani.ttf` au démarrage (`PreciousApp`).
- **Always-On Display ciblé & phase dessin** : `rememberAmbientModeManager()` scopé au cadran `TrackerRoute` (évite de maintenir les écrans secondaires allumés en AOD) et décalage anti burn-in déplacé en phase dessin (`Modifier.offset { IntOffset(...) }`).
- **Tuile & Complication économes** : `Timeline` ProtoLayout multi-minutes (jusqu'à 9 tranches) avec anneau WebP opaque mis en cache (`v5`) et sémantique TalkBack, Complication temps réel via `TimeDifferenceComplicationText` + `DynamicFloat` (`UPDATE_PERIOD_SECONDS = 3600`), cache du `ComplicationDataSourceUpdateRequester` et des canaux de notification par locale, et suppression des rafraîchissements Tuile/Complication inutiles sur les toggles de rappels.
- **Historique, Listes & Écrans de saisie** : requête fenêtrée adaptative (`60 → 180 → 365 → tout`) dans `HistoryViewModel`, lecture directe de la date/objectif dans `AddSessionRoute` et `AddSpermTestRoute` (sans charger tout l'historique), `snapshotFlow` sur `SwipeToReveal` et `contentType` homogène sur les listes `TransformingLazyColumn`.
- **Packaging & AOT** : Baseline Profile embarqué (`baseline-prof.txt` + `androidx.profileinstaller`), suppression de `androidx.wear:wear` et des icônes vectorielles inutilisées, et exclusion des métadonnées superflues dans l'APK (~3,7 Mo en `staging`).

### 🐛 Corrections & Fiabilité
- **Enregistrement de spermogramme fiable** : persistance atomique sous `NonCancellable` avec événement `MedicalEvent.Saved` dans `MedicalViewModel` et protection anti double-tap dans `AddSpermTestRoute` et `AddSessionRoute`, empêchant toute annulation silencieuse lors de la fermeture de l'écran.
- **Rappels quotidiens, pause & réinitialisation** : replanification sûre après `clearAll()` (conservation des rappels matin/soir actifs), fenêtre anti-doublon (`120 s` + marge `2 s`) sur `MorningReminderWorker` / `EveningNoWearReminderWorker`, non-redéclenchement d'une alerte de pause déjà dépassée, et `withTimeout(8 s)` dans `NotificationActionReceiver` et `SystemTimeChangeReceiver`.
- **Alerte objectif atteint & Tuile 24 h** : marge de sécurité `+2 s` + déduplication à la seconde dans `WorkReminderCoordinator`, replanification automatique si `GoalReachedWorker` se réveille en avance, et suivi `continuousSince` dans `PreciousTileService` pour ne déclencher l'overtime 24 h que sur du port continu.
- **Durcissement stockage & UX** : écriture atomique par fichier temporaire dans `BackupFileStore`, `ReplaceFileCorruptionHandler` sur DataStore (`PreferencesStore`), garde anti-doublon sur le backstack Navigation 3, mobilité optionnelle (`--` / `0–100 %`) sur les spermogrammes, heure de fin intelligente et mémorisée sur la saisie manuelle, et respect de `rememberReducedMotion()` + `LiveRegionMode.Polite` sur les toasts.
- **Export / Import JSON d'une session active** : les segments ouverts au moment de l'export sont bornés à `exportedAtEpochMs` lors de l'import afin de conserver les heures déjà portées.

### 🔧 Tests & CI
- Unification des harnesses de tests via `PreciousTestRule`, centralisation `robolectric.properties` (`sdk=34`), tests UI Compose Robolectric (`TrackerScreenTest`, `FeatureScreensTest`), tests `ReceiversTest`, Tuile, Complication et Workers (**100 tests** 100 % hors-ligne), factorisation CI via `.github/actions/setup-android`, et garde-fous de vérification `tag == versionName` + exécution des tests unitaires dans `release.yml`.

---

## [2.1.2] - 2026-12-11

### 🐛 Corrections & Fiabilité
- **Recul d'horloge pendant une session** : bornage monotone de la reprise après pause (`resumePausedSession`) et de la clôture (`completeActiveSession`) dans `WearSessionDao` pour éviter tout chevauchement de segments ou `endedAt` incohérent.
- **Import de sauvegardes anciennes** : préservation des réglages locaux de rappel du soir (`eveningNotifEnabled`, `eveningHour`, `eveningMinute`) lorsqu'un backup JSON antérieur (v2.0.x) ne contient pas ces champs.
- **Tests unitaires** : ajout de 11 cas couvrant les changements d'heure `Europe/Paris` (jours de 23 h et 25 h), les changements de fuseau en cours de session, le recul d'horloge, les sessions continues > 48 h dans `computeStreak` et l'import de backups anciens/récents.

---

## [2.1.1] - 2026-12-11

### ✨ Améliorations
- **Notifications ponctuelles uniquement** : suppression de la notification permanente pendant le port (et nettoyage automatique de son ancien canal) afin de ne conserver que les notifications ponctuelles avec actions directes (*Démarrer* sur les rappels matin/soir, *Terminer* sur *Objectif atteint* et *Rappel de pause*).

### 🔧 Build & Dépendances
- Mise à jour de Gradle (`9.9.3`), Compose BOM (`2026.12.00`), Hilt (`2.61`) et MockK (`1.14.13`).

---

## [2.1.0] - 2026-12-10

### ✨ Améliorations
- **Accessibilité TalkBack (Historique)** : résumé sémantique consolidé sur le graphique des 7 derniers jours (`WeeklyBarsChart`), et annonce lisible de la durée (heures/minutes) et du statut d'objectif atteint/non atteint sur les lignes journalières (`DaySummaryRow`) et le total détaillé (`DayDetailScreen`).
- **Notification de port en cours & arrêt direct** : notification silencieuse (`VISIBILITY_PRIVATE`, chronomètre natif sans polling) pendant une session active ou en pause avec actions directes *Terminer* et *Pause / Reprendre*, ainsi que l'action *Terminer* directement sur les alertes *Objectif atteint* et *Rappel de pause*.
- **Ergonomie cadran, listes, pickers & dialogues** : pilule *Terminer* bordée sur le cadran principal, boutons `+ Ajouter` / `+ Nouveau test` en haut de *Historique* et *Suivi médical*, boutons de dialogues circulaires symétriques (`56 dp`, rôle primaire/destructeur), `SwipeToReveal` rouge destructif sur les sessions et spermogrammes, steppers `48 dp` avec pas adaptatif de concentration (`0,1` / `0,5` / `1,0`) et retours haptiques distincts, repère d'étape courbé + geste retour sur les `TimePicker` / `DatePicker` (`PreciousPickerScaffold`), et aperçu en direct de la date dans le dialogue d'ajustement `±7j`.
- **Spermogrammes : seuils & abstinence** : badge visuel de concentration sur chaque résultat (`Sous 1 M/mL`, `1–15 M/mL`, `Plus de 15 M/mL`), saisie optionnelle du nombre de jours d'abstinence (`1–30 j`), migration Room v1 → v2 (`MIGRATION_1_2`) et prise en charge complète dans l'export/import JSON (rétrocompatible).
- **Rappel « Soir sans port »** : nouveau rappel quotidien configurable (21h00 par défaut) qui ne notifie (`VISIBILITY_PRIVATE`) que si aucune session n'a été enregistrée dans la journée ni n'est en cours.
- **Heure d'arrêt prévue sur le cadran & la Tuile** : pastille dédiée avec icône horloge sur le cadran actif, repère lumineux en fin d'arc objectif sur `PreciousDial`, respect du format 12h/24h système et affichage de l'heure de fin estimée sur la Tuile Wear OS.
- **Sessions continues au passage de minuit** : une session en cours qui dépasse minuit reste comptée d'un seul bloc sur sa journée de début (cadran, objectif, notification, Tuile, Complication et historique) au lieu d'être coupée à `00:00`, avec mention `(+1j)` / `(+1d)` dans le détail d'une journée.

### 🐛 Corrections & Fiabilité
- **Sauvegarde JSON** : les notes des spermogrammes sont désormais exportées puis restaurées lors d'un import (elles étaient auparavant perdues), avec assainissement (trim + troncature à 1 000 caractères) à l'import.
- **Notifications & Architecture** : injection systématique des dispatchers Hilt (`@IoDispatcher` / `@DefaultDispatcher`) dans `NotificationActionReceiver`, `PreciousTileService`, `HistoryViewModel` et `MedicalViewModel`.
- **Alerte de dépassement > 24h** : désormais basée sur le port continu (segment ouvert courant) et non plus sur l'âge de la session — une pause remet le compteur à zéro. Libellé court en EN/FR et prise en charge complète sur la Tuile Wear OS.
- **Suivi médical & Hub** : rafraîchissement automatique du décompte `daysUntilNextTest` et de la date du jour au retour sur `MedicalRoute` et `MoreRoute` (`ON_START`).
- **Import JSON** : un import qui ne fait qu'appliquer des réglages renvoie un résultat distinct (`SettingsApplied`, « Réglages appliqués ») au lieu d'indiquer « Déjà à jour ».

---

## [2.0.1] - 2026-11-28

### ✨ Simplifications & Améliorations
- **Sauvegarde JSON uniquement** : suppression du format CSV (`CsvCodec`) et simplification de l'écran *Réglages* autour des boutons directs *Exporter JSON* et *Importer JSON*.
- **Lisibilité de l'historique** : affichage explicite des fenêtres temporelles dans *Historique* (*7 derniers jours* au-dessus du graphique à barres et *30 derniers jours* au-dessus de la liste des journées).

### 🐛 Corrections & Fiabilité
- **Rappels & changement d'heure** : recalage et réinitialisation complets des planifications WorkManager lors des changements d'heure, de fuseau horaire ou au démarrage (`SystemTimeChangeReceiver` + `MorningReminderWorker`).
- **Détail d'une journée & Tracker** : rafraîchissement réactif de la date courante et du fuseau sur `DayDetailRoute` et injection explicite du `@DefaultDispatcher` dans `TrackerViewModel`.
- **Confidentialité sauvegarde système** : ajout de `data_extraction_rules.xml` (`android:allowBackup="false"`).

### 🔧 Build & CI
- Mise à jour Kotlin (`2.4.21`), KSP (`2.3.14`), Robolectric (`4.18.1`, exécution 100 % hors-ligne), `ktlint-gradle` (`14.2.0`) et durcissement des workflows GitHub Actions.

---

## [2.0.0] - 2026-11-28

### ⚠️ Changement Majeur (Breaking Change)
- **Nouvelle base de données `precious_v2.db`** : refonte intégrale du modèle Room et du format de sauvegarde JSON/CSV. Les données et exports CSV issus des versions `0.3.x` / `0.4.x` ne sont pas migrés automatiquement.

### 🚀 Nouveautés & Refonte Horlogère Wear OS
- **Design System « Cadran Horloger » OLED (`#000000`)** : palette haute lisibilité (Ambre `#E6A14A` en cours de port, Sauge minérale `#72C894` à l'objectif atteint, Ocre `#D49A5E` en pause), chiffres tabulaires `tnum`, icône sculptée et cadran gravé de runes elfiques progressives mis en cache GPU (`drawWithCache`).
- **Jetpack Wear Compose Material 3 (`1.7.2`) & Navigation 3** :
  - `HorizontalPagerScaffold` fluide à 3 pages (*Tracker*, *Historique*, *Plus*) avec préchauffage des pages et calculs déportés hors du thread UI.
  - Navigation secondaire typée via `NavDisplay` + `SwipeDismissableSceneStrategy` et cycle de vie `ViewModel` isolé par entrée.
  - Support complet de la couronne rotative (`ScreenScaffold` + `TransformingLazyColumn` + `EdgeButton` scrollable), du mode **Ambient** filaire et du geste à une main (**One-Handed Gesture**).
- **Surfaces système Wear OS** :
  - Tuile interactive ProtoLayout Material 3 avec aperçu dédié et bascule directe Démarrer / Pause / Reprendre.
  - Service de complication `SHORT_TEXT` et `RANGED_VALUE`.
- **Historique & Suivi médical** :
  - Découpage précis des sessions à minuit, calcul de série (*streak*), histogramme sur 7 jours et saisie manuelle intelligente (gestion native des sessions nocturnes traversant minuit).
  - Suivi des spermogrammes (concentration M/mL, mobilité %) et échéance automatique `+90 jours` ajustable par pas de `±7 jours`.
- **Sauvegarde JSON & Rapport CSV durcis** :
  - Export/Import **JSON** complet et transactionnel (sessions multi-segments, spermogrammes, préférences) + export/import **CSV** RFC 4180 avec BOM UTF-8, protection anti-formules et support des décimales/séparateurs européens.
  - Écriture atomique `MediaStore` (`IS_PENDING`), découverte horodatée du fichier valide le plus récent, rotation automatique aux **5 derniers exports** par format et option de purge complète des fichiers d'export lors d'une réinitialisation.

### 🛡️ Sécurité, Confidentialité & Performance
- **100 % hors-ligne** : aucune permission `INTERNET`, `android:allowBackup="false"`, notifications en `VISIBILITY_PRIVATE`, plafond mémoire (`2 Mo`) à l'import de fichiers.
- **Rappels résilients** : gestion complète en 3 états de `POST_NOTIFICATIONS` (rationale, refus permanent vers les paramètres système, reprise auto au retour) et recalage automatique des travailleurs WorkManager sur `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET` et `TIMEZONE_CHANGED`.
- **Optimisation R8 (AGP 9.5)** : activation de `optimization { enable = true }` en `release` et nouvelle variante `staging` profilable côte à côte (`.debug`), sans règles `-keep` superflues.

---

## [0.4.0] - 2026-09-20

### 🚀 Nouveautés & Évolutions Majeures
- **Notifications riches** : actions inline « Démarrer / Reprendre / Voir historique » et ouverture de l'app au tap sur la notification (`contentIntent`).
- **Backfill manuel étendu** : sélecteur de date libre (« Autre jour ») pour l'ajout de sessions anciennes ; le backfill s'accumule avec le chrono actif dans le même `WearDay`.
- **Refonte visuelle complète des écrans** : hero allégé et boutons primaire/secondaire différenciés sur Tracker, indicateurs visuels d'objectif et frise horaire sur History, cartes de section sur Settings, compte à rebours visuel et empty state soigné sur Medical, steppers cohérents sur AddManual / AddSpermTest.
- **Feedback haptique** sur Démarrer / Reprendre / Arrêter.
- **Export CSV amélioré** : export vers stockage externe privé (accessible via adb), nom de fichier affiché et purge automatique des anciens exports.
- **Room v2** : ajout du schéma de migration et index unique `index_single_active_session` créé dans `onCreate` et dans la migration 1 → 2.

### 🛡️ Confidentialité & Sécurité
- **Garde-fou CI** : rejet automatique de tout commit signé avec un email personnel (`@users.noreply.github.com` requis) — `.github/workflows/ci.yml`.
- **Documentation contributeur** : section « Confidentialité des métadonnées git » dans CONTRIBUTING.md.

---

## [0.3.0] - 2026-08-25

### 🚀 Nouveautés & Évolutions Majeures
- **Refonte de l'algorithme `WearDay`** : Clôture définitive du cycle à l'atteinte de l'objectif, distinction nette entre Pause et Arrêt volontaire, continuité minuit sans réinitialisation à 00:00.
- **Migration Room v1 → v2** : ajout de la colonne `isManual` (sessions saisies manuellement), migration réelle préservant l'historique, index unique `index_single_active_session` sur les sessions actives.
- **Intégration de Jetpack DataStore Preferences** : Stockage asynchrone sécurisé des préférences utilisateur (`GoalPreferences`).
- **Tuile Interactive Wear OS (ProtoLayout Material 3)** & **Complication Dynamique** (`RANGED_VALUE`, `SHORT_TEXT`).
- **Exportation CSV RFC 4180** : Ajout du BOM UTF-8 (`\uFEFF`), désamorçage des injections de formules et limitation du cache d'export à 5 fichiers max.
