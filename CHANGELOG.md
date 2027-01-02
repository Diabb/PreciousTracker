# Journal des Modifications (CHANGELOG)

Toutes les modifications notables apportées au projet **PreciousTracker** sont documentées dans ce fichier.

Le format est basé sur [Keep a Changelog](https://keepachangelog.com/fr/1.0.0/),
et ce projet adhère au [Semantic Versioning](https://semver.org/lang/fr/).

---

## [2.11.0] - 2027-01-02

### Nouveautés & Améliorations
- **Notification de suivi permanente opt-in et configurable (`:phone`)** : désactivée par défaut et sans service au premier plan (`setUsesChronometer(true)` sur canal silencieux `IMPORTANCE_LOW`), placée dans une carte dédiée **Notification téléphone** utilisable hors-ligne. Contenu configurable (objectif du jour, progression % / restant, fin estimée avec `BigTextStyle`), boutons d'action (Pause / Reprendre, Terminer, Démarrer quand prêt), maintien optionnel en veille (`IDLE`) et visibilité écran verrouillé configurable (`VISIBILITY_PRIVATE` par défaut). Ajout de `ACTION_PAUSE` dans `MobileReminderReceiver` (#124).

### Corrections
- **Exclusion du jour actuel incomplet dans les moyennes (`:shared`, `:phone`)** : alignement de `averageDailyMillis`, `averageActiveDayMillis`, de la comparaison mensuelle et du profil par jour de semaine sur la règle `!isToday || goalReached`, avec ajustement du dénominateur (`days - 1` quand aujourd'hui est incomplet) et du sous-titre *Moy. / j actif* sur `evaluatedDays` (#125).

---

## [2.10.0] - 2027-01-02

### Nouveautés & Améliorations
- **Actions rapides notifications téléphone & lancement app montre (`:phone`, `:wear`)** : actions *Démarrer / Reprendre / Terminer* sur les notifications téléphone (`MobileReminderScheduler` + `MobileReminderReceiver` via `CompanionRepository.sendCommand`), et ajout de `WearableExtender().setHintContentIntentLaunchesActivity(true)` côté Wear OS pour lancer directement l'app au tap sur une notification tout en préservant les intents sans `FLAG_ACTIVITY_NEW_TASK` (#119).
- **Sessions nocturnes à cheval sur deux jours (`:phone`, `:wear`)** : correction du `NO_OVERLAP` au retrait de temps sur téléphone (`targetDateEpochDay = null`), carte `CarryoverSessionCard` en lecture seule sur Wear OS (`Compté le dd/MM`), arc clippé à `00:00` dans `WearRangeDial`, et suppression cohérente couvrant simultanément le débordement `J-1` et les sessions de `J` (#117).
- **Accessibilité, audit UI/UX & clôture de #108 (`:phone`, `:wear`)** :
  - Permission `POST_NOTIFICATIONS` différée à l'activation d'un rappel avec dialogue explicatif EN/FR sur téléphone et suppression du code mort de lancement (#116).
  - État de chargement initial explicite (`isLoadedFlow` + `PreciousLoadingCard`) évitant le flash d'état vide dans Historique et Médical (#116).
  - Cibles tactiles `48 dp` sur `PreciousWideWidget`, contraste WCAG AA renforcé sur `Alabaster` (labels estompés sans alpha), `LavaConfirm` Wear (`#C63A10`, `4.86:1`), anneau or `Alabaster` relevé (~`3.0:1+`) et micro-textes widgets `9.sp` → `10.sp` (#116, #118, #120).
  - Résumés TalkBack sur la matrice 90 j et la probabilité horaire 24 h, section *Moy. mobiles et ratios* repliable dans `StatisticalTelemetryCard` (UX-10), `NextTestCard` Wear active sans résultat de référence (UX-07), `heightIn(min = 54.dp)` sur les CTA `TrackerScreen`, calendrier aligné sur `WeekFields.of(locale).firstDayOfWeek` (UX-12), `medical_phase_confirmed` Wear aligné sur `2/2 <1 M/mL` et `uppercase(locale)` dans `PreciousSectionLabel` (#116, #118).

### Architecture & Refactoring
- **`OneRingTokens` partagé (`:shared`)** : extraction de l'inscription Tengwar, des géométries plein-cercle, des constantes de blur/feather et de la palette sombre *forged-metal* dans `shared/.../domain/OneRingTokens.kt` (#121).
- **Découpage des écrans téléphone (`:phone`)** : extraction de `SettingsSections.kt`, `TrackerComponents.kt` et `MedicalComponents.kt` à partir de `SettingsScreen.kt` (`1 026` → `462 l.`), `TrackerScreen.kt` (`956` → `454 l.`) et `MedicalScreen.kt` (`861` → `293 l.`) sans changement de comportement (#122).

---

## [2.9.0] - 2026-12-31

### Nouveautés & Améliorations
- **Anneau or forgé en thème clair `Alabaster` (`:phone`)** : remplacement des teintes rouille/marron sombre de l'anneau et des braises en mode clair par un dégradé or forgé / ambre lumineux tout en conservant le fond crème (#114).
- **Accessibilité & UX audit (`:phone`, `:wear`, refs #108)** :
  - `AddSpermTestScreen` (Wear) : `initialConcentration: Double? = null` avec bouton `Save` désactivé tant qu'aucune valeur n'est saisie (#109).
  - `HistoryBarChartCard` (téléphone) : nœuds `Role.Button` par barre (≤ 7 j) exposant date, durée et statut à TalkBack (#111).
  - `MedicalScreen` (téléphone) : bouton de suppression explicite (48 dp) + `CustomAccessibilityAction` TalkBack, retrait du doublon `contentDescription` sur le swipe et migration hors de `confirmValueChange` (#109).
  - Cibles tactiles ≥ 48 dp sur le sélecteur de thème, les chips rétroactifs et le bandeau du graphique (#109), FAB Historique masqué sur l'onglet *Stats* (#109), libellés KPI sur 2 lignes (#112), légende des seuils OMS `1 & 15 M/mL` EN/FR (#112) et `uppercase(locale)` explicite (#111).
- **Transfert APK montre fiabilisé (`:phone`, `:wear`)** : `PARTIAL_WAKE_LOCK` borné (`WAKE_LOCK`), logs d'avancement et nettoyage automatique de `staged.apk`, `pending.apk.tmp` et `pending.apk` sur échecs terminaux `PackageInstaller` (#105).
- **Wear OS Material 3 Expressive & polish UI (`:wear`, `:phone`)** : `EdgeButton` scrollable sur `WatchUpdateActivity`, previews `@WearPreviewFontScales`, ADR-10 (#106), format de durée compact `5h36` aligné sur le Tracker et la Tile Wear (#102), polish UI/UX téléphone (#97, #99, #100).

### Maintenance & Documentation
- **Icônes de variantes (`:phone`, `:wear`)** : fonds d'icône distincts pour `debug` (bleu ardoise) et `staging` (émeraude/sarcelle) (#110).
- **Captures, prototype & guides** : galerie téléphone `README.md` en grille 2×4 avec 5 captures rafraîchies et 3 nouvelles vues (#113), prototype modulaire `docs/prototype/` (#98, #104), doc et exemples sideload mis à jour avec `PreciousTracker-wear-vX.Y.Z.apk` (#107).

---

## [2.8.0] - 2026-12-31

### Nouveautés & Améliorations
- **Bascule sécurisée vers le téléphone seul & retour montre (`:shared`, `:wear`, `:phone`)** : raccourci hors-ligne sur *Suivi*, bandeau de retour montre détectée à proximité, détection de session ouverte sur la montre (`WatchAppInfo.hasOpenSession`), détection des conflits (y compris retouches internes multi-segments) avec dialogue de résolution et remplacement atomique en transaction Room (`replaceSessionIds`) (#88).
- **Lisibilité thème clair `Alabaster` & option *Noir pur (OLED)* (`:phone`)** : contraste WCAG AA sur `Alabaster`, anneau et effets de célébration adaptés au fond clair (`BlendMode.SrcOver`), barres système synchronisées via `LaunchedEffect(useDark)`, sélecteur compact à 3 thèmes (`Système` | `Obsidian` | `Alabaster`) accompagné d'un interrupteur **Noir pur (OLED)** applicable au mode sombre (#89, #90, #94).
- **Marge de pause (24h) réaliste & UX Tracker (`:shared`, `:phone`)** : calcul basé sur le temps réel sans port depuis `00:00` (y compris sessions nocturnes), affichage de l'échéance avant démarrage, et suppression de la Snackbar de 4 s sur les actions réussies (*Démarrer / Pause / Reprendre / Terminer*) (#92).
- **Alarmes exactes téléphone & transfert APK montre (`:phone`, `:wear`)** : `SCHEDULE_EXACT_ALARM` avec repli sûr vers `setAndAllowWhileIdle`, invitation dédiée dans *Réglages > Rappels* (Android 12+), et fiabilisation du canal `ChannelClient` APK (vidage tampon avant fermeture, `SupervisorJob` détaché côté montre, timeout 5 min) (#87, #90).

### Maintenance & Documentation
- **Ressources & captures** : suppression de la ressource inutilisée `watch_update_confirm_body` (#91) et actualisation des captures téléphone (sans barres système, avec ajout du **Mode geek**) dans `README.md` (#95).

---

## [2.7.0] - 2026-12-30

### Nouveautés & Améliorations
- **Mise à jour montre hors-ligne fiabilisée** : transfert téléphone → montre renforcé (accusé de réception `/precious/update/status/v1`, annulation, comparaison sémantique de version, inspection APK avant envoi, bouton vers les releases GitHub sans permission `INTERNET`) (#85).
- **Refonte UI & thème Alabaster (`:phone` & `:wear`)** : onglet *Stats* dans l'Historique, widget `1×1` compact et optimisations batterie (#81).
- **Reprise rétroactive atomique** : commande `WatchCommand.ResumeAt` pour reprendre une session à une heure passée sans désynchronisation (#83).
- **Permissions de notifications téléphone** : demande `POST_NOTIFICATIONS` dès le premier lancement sur `:phone` (#78).

### Build, Outillage & Documentation
- **Signature release Android Studio** : `checkReleaseSigning` accepte désormais les propriétés `android.injected.signing.*` en repli des variables d'environnement `KEYSTORE_*` (#84).
- **Scripts ADB Wi-Fi** : invite interactive du port sans fil, gestion propre de `stderr` sous PowerShell et ciblage de la variante installée (#77).
- **Documentation & captures** : captures téléphone Android ajoutées, captures montre actualisées et fonctionnalités clés réorganisées par module (#79, #80).

---

## [2.6.1] - 2026-12-27

### Corrections
- **Crash au démarrage sur téléphone (`:phone` release)** : alignement explicite de `work-runtime-ktx` (`2.12.0`) sur `:phone` afin d'éviter qu'une version transitive plus ancienne tirée par `glance-appwidget` ne perde le constructeur `androidx.work.impl.WorkDatabase_Impl.<init>()` lors de l'optimisation R8 (`InitializationProvider`).

---

## [2.6.0] - 2026-12-27

### Nouveautés & Design
- **Widgets Android hors-ligne** : ajout des widgets Jetpack Glance **2×2** et **4×2** avec fondu Tengwar, action de démarrage/pause directe, cible tactile `48.dp` et chargement fiable à froid (`ensureSnapshotLoaded()`) (#74).
- **Refonte Material 3 Expressive (`:phone` & `:wear`)** : dock flottant, refonte de l'écran *Tracker* (tuiles KPI neutres avant premier snapshot, cible d'actualisation `48.dp`), fondu Tengwar adouci sur montre et téléphone, Historique segmenté avec barres cliquables, frise Médical et Réglages M3E (#72, #73).
- **Statistiques avancées (90j / mensuel / profil)** : statistiques OMS sur **90 jours**, évolution mensuelle et profil de port dans `:shared` et `:phone` (#70).
- **Historique mensuel Wear OS & finitions téléphone** : accordéons mensuels sur la montre, validation/effets/accessibilité sur le téléphone, célébration d'objectif à froid et horloge live dans l'éditeur de session (#68).
- **Mise à jour montre hors-ligne** : transfert d'APK téléphone → montre en local via `ChannelClient` (`/precious/update/apk/v1`) et installation via `PackageInstaller` (#71).

### Fiabilité & Refactoring
- **Renommage des modules Gradle** : `:app` → `:wear` et `:mobile` → `:phone` (les packages Kotlin, `namespace` et `applicationId` restent inchangés) (#75).
- **Durcissement autonomie & audit** : isolation du snapshot autonome, mutations à froid, rappels du soir J+1, gestion de l'annulation des coroutines, découpage de `HistoryScreen`, ajout de `ProjectInvariantsTest` et relèvement des seuils Kover (`:shared` ≥ 85 %, `:wear`/`:phone` ≥ 64 %) (#67, #69).

---

## [2.5.0] - 2026-12-25

### Nouveautés & Design
- **Historique téléphone enrichi** : grille de 6 cartes statistiques, calendrier mensuel interactif avec pied de carte sélectionné (2e tap ou tap sur le pied pour ouvrir le détail), sélection des barres par estompage et label d'objectif isolé en marge droite (#59, #65, #66).
- **Parité montre / téléphone** : espacement vertical (`12.dp`) et hauteur d'en-tête (`48.dp`) uniformisés sur les 4 onglets `:mobile`, axe X du graphique 7 jours harmonisé avec la montre (initiale + numéro du jour), et **marge au-dessus de la ligne d'objectif sur la montre** (`rawRatio` non borné à `1.0`) pour visualiser les dépassements.
- **Suivi médical (montre & téléphone)** : édition des spermogrammes (avec préservation des notes sur la montre), phase OMS (`Initiation` / `1/2 < 1 M/mL` / `Confirmé`), badges courts (`< 1`, `1–15`, `> 15`), couleur rouge sur `> 15`, carte téléphone compacte en 3 colonnes, graphique de concentration étiqueté (`1`/`15`, dates, dernière valeur) et en-tête `Résultats` + carte `NextTestCard` centrée sur la montre (#55–#64).
- **Suivi quotidien & réglages téléphone** : statut de montre connectée compact dans le header (masqué en mode téléphone seul), cartes de rappels avec séparateurs fins et pilules horaires aérées (`48.dp` tactiles), palier de mobilité `1 %`, carte de pause contextuelle, pagination/dates d'historique uniformisées, aperçu d'impact dans l'éditeur de plages et rappels locaux actifs aussi en mode compagnon (#55–#64).
- **Architecture & qualité** : `SplashScreen` mobile, Navigation 3 multi-backstack, `SnackbarHost` centralisé, typographie `tnum` uniforme, nettoyage des specs/docs obsolètes et suppression de `DataClient` cloud confirmée (#66).

### Build & Dépendances
- Mises à jour `activity-compose 1.13.1`, `ksp 2.3.16` et activation de `org.gradle.tooling.parallel=true`.

---

## [2.4.0] - 2026-12-23

### Nouveautés
- **Application compagnon Android optionnelle (`:mobile`)** : mono-repo 3 modules (`:shared`, `:app`, `:mobile`) avec sync locale Wear OS Data Layer (`CapabilityClient`, `MessageClient`, `ChannelClient`) filtrée sur `node.isNearby == true`, sans `DataClient` cloud ni permission `INTERNET` (#52).
- **Mode téléphone seul autonome** : stockage JSON atomique local (`LocalSnapshotStore` + `LocalTrackingController`, sans Room), rappels locaux `AlarmManager` (`VISIBILITY_PRIVATE`), migration unique téléphone → montre et retour explicite au mode local (#53).

### Build
- Mise à jour `gradle-wrapper` de `9.9.3` à `9.9.4` (#47).

---

## [2.3.0] - 2026-12-13

### ✨ Nouveautés & Design
- **Cadran 24h Anneau Unique & retrait d'une plage de port** : ajout d'un flux de retrait d'une plage horaire sur une journée (ex. oubli de pause) et unification de l'ajout manuel sur un cadran 24h Anneau Unique interactif (tactile + couronne/lunette rotative, pas `±1m`/`±5m`/`±15m`, `OneRingRangeRenderer`, `WearRangeDial`, `RemoveWearTimeScreen`).
- **Hub *Plus* en Wear Compose M3** : migration de `MoreScreen` vers `TransformingLazyColumn` + `SurfaceTransformation` + `ListHeader`.

### 🐛 Corrections & Fiabilité
- **Tâches récentes Wear OS** : configuration de `MainActivity` en `singleTask` avec `taskAffinity="${applicationId}"` pour une relance propre depuis les Récents.
- **Couronne / lunette rotative sur le cadran 24h** : déplacement de `.onRotaryScrollEvent` avant `.requestFocusOnHierarchyActive().focusable()` dans `WearRangeDial` (pour intercepter les événements rotatifs sous Wear Compose / Navigation 3) et calibrage `1 cran = 1 pas` sur les lunettes crantées basse résolution (`android.hardware.rotaryencoder.lowres`).

### 🎨 Conformité & Contenu
- **Avertissement export non chiffré** : mention ajoutée dans la section *Sauvegarde* des réglages (EN/FR) pour rappeler que les exports JSON contiennent des données de santé stockées non chiffrées sur la montre.
- **Pluriels EN/FR, accessibilité TalkBack & hygiène** : passage de `dial_a11y_step`, `history_streak_days`, `notif_goal_body` et des durées TalkBack (`a11y_duration_hours` / `a11y_duration_minutes`) en `<plurals>` (EN/FR), documentation des règles métier du cadran 24h, synchronisation des docs/Baseline Profile et suppression de code/dépendance inutilisés.

### 🔧 Tests & Qualité
- **Tests instrumentés sur émulateur Wear OS en CI** : nouveau job `instrumented-tests` dans `.github/workflows/ci.yml` exécutant `:app:connectedDebugAndroidTest` sur un émulateur Wear OS (API 34, cible `android-wear`, profil `wearos_large_round`, KVM activé, `android-emulator-runner` v2.38.0 épinglé par SHA).
- **Zéro warning Lint & compilateur** : séparation de `rememberPauseBreathingPhase()` / `Modifier.pauseBreathing()` (`TrackerEffects`), migration des tests UI vers `createComposeRule` v2 et ajout de tests de non-régression rotatifs `performRotaryScrollInput`.

### ⚙️ Build
- **targetSdk 36 & mises à jour mineures** : alignement du `targetSdk` de 35 à 36 (`compileSdk` 37.1 inchangé), `MaxMetaspaceSize=1536m` et montées mineures (`ksp 2.3.15`, `ktlint 15.0.1`, `androidx.test:core`/`runner 1.7.0`, `androidx.test.ext:junit 1.3.0`).

---

## [2.2.1] - 2026-12-12

### 🎨 Conformité & Contenu
- **Inscription Tengwar originale & licence *Tengwar Annatar* v1.20** : remplacement de l'inscription du cadran par une devise originale (*« PreciousTracker · One Ring to keep them warm, and in the daily routine bind them »*), mise à jour de `tngani.ttf` vers la version officielle `1.20`, inclusion de la distribution complète non modifiée (10 fichiers) dans `third_party/tengwar-annatar/` conformément à la licence freeware non commerciale de Johan Winge, régénération des captures d'écran et incrément du cache Tuile (`v6`).

### 🔧 Tests & Qualité
- **Ordre de teardown JUnit déterministe** : ajout de `@get:Rule(order = 0/1)` dans les tests de `ViewModel` et annulation propre du `TestScope` DataStore dans `PreciousTestRule.after()` afin d'éliminer tout risque de concurrence sur `Dispatchers.resetMain()` en CI.

---

## [2.2.0] - 2026-12-12

### ✨ Nouveautés & Design
- **Cadran Anneau Unique (Tengwar)** : nouvel indicateur circulaire (`OneRingProgressIndicator` / `OneRingRenderer`) gravant une inscription calligraphique en police Tengwar Annatar (`tngani.ttf`) sur fond OLED noir absolu `#000000`, avec progression thermique du cuivre-bronze vers les braises et l'or incandescent chauffé à blanc, fondu progressif sur les 2–3 runes suivantes (`SweepGradient` alpha) et mode Ambient (AOD) anti burn-in sans flou.
- **Célébration « Anneau forgé », respiration en pause & libellés** : effet one-shot au franchissement de l'objectif (halo doré sur l'arc 280°, onde concentrique, 22 braises vers l'intérieur + haptique signature court-court-long via `VibratorManager`, différé jusqu'au réveil en cas de franchissement en Ambient), respiration douce de l'anneau en pause en phase dessin (`TrackerEffects`, coupée en Ambient et en mode animations réduites), et renommage du rappel du soir en **« Rappel d'oubli »** (`Missed wear alert`).
- **Tuile Wear OS 360°** : anneau Tengwar continu `360°` sur toute la lunette avec pilule d'heure de fin estimée et bouton pilule `compactButton` centré.
- **Icône adaptative & Splash Screen Wear OS** : nouvelle icône adaptative Anneau Unique doré à gravures Tengwar lumineuses (`drawable-xxxhdpi` transparent + fond dégradé Brun Expresso ambré + silhouette monochrome) et icône de démarrage conforme aux directives `48 dp` Wear OS.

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
- Unification des harnesses de tests via `PreciousTestRule`, centralisation `robolectric.properties` (`sdk=34`), tests UI Compose Robolectric (`TrackerScreenTest`, `FeatureScreensTest`), tests `ReceiversTest`, Tuile, Complication et Workers (**107 tests** 100 % hors-ligne), test instrumenté smoke (`SmokeInstrumentedTest`), rapport de couverture Kover en CI, factorisation CI via `.github/actions/setup-android`, groupe Dependabot `compose-wear`, garde-fou `bundleStaging`, validation `keytool -list` du keystore release et vérification `tag == versionName` dans `release.yml`.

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
- **Documentation contributeur** : section « Confidentialité des métadonnées git » dans CONTRIBUTING.md.

---

## [0.3.0] - 2026-08-25

### 🚀 Nouveautés & Évolutions Majeures
- **Refonte de l'algorithme `WearDay`** : Clôture définitive du cycle à l'atteinte de l'objectif, distinction nette entre Pause et Arrêt volontaire, continuité minuit sans réinitialisation à 00:00.
- **Migration Room v1 → v2** : ajout de la colonne `isManual` (sessions saisies manuellement), migration réelle préservant l'historique, index unique `index_single_active_session` sur les sessions actives.
- **Intégration de Jetpack DataStore Preferences** : Stockage asynchrone sécurisé des préférences utilisateur (`GoalPreferences`).
- **Tuile Interactive Wear OS (ProtoLayout Material 3)** & **Complication Dynamique** (`RANGED_VALUE`, `SHORT_TEXT`).
- **Exportation CSV RFC 4180** : Ajout du BOM UTF-8 (`\uFEFF`), désamorçage des injections de formules et limitation du cache d'export à 5 fichiers max.
