# Journal des Modifications (CHANGELOG)

Toutes les modifications notables apportées au projet **PreciousTracker** sont documentées dans ce fichier.

Le format est basé sur [Keep a Changelog](https://keepachangelog.com/fr/1.0.0/),
et ce projet adhère au [Semantic Versioning](https://semver.org/lang/fr/).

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

### 🧹 Corrections & Nettoyage
- Tri global déterministe des segments dans `WearDayCalculator` (sessions `COMPLETED` multi-segments).
- Rafraîchissement réactif de `nextTestDate` après ajustement.
- Demande de permission notification au premier lancement, rappel 7 h par défaut.
- Affichage du bouton START sur TrackerScreen lorsque l'objectif est atteint sans session active.
- Suppression du toggle mort « Suivi actif » (`isGoalTrackingActive`), du `FileProvider` mort et de `CsvShareIntentFactory`.
- Centralisation du thème (Success dynamique, Typography, Shapes) et des constantes (`PAUSE_WINDOW_HOURS`, `WORK_IMMEDIATE_CHECK`).

### 🧪 Tests
- Suites unitaires ajoutées pour `TrackerViewModel`, `SettingsViewModel`, `MedicalViewModel`, `ExportDataUseCase`, `Converters`, `TrackingDao`, `SpermTestDao`, `HistoryViewModel` et couverture des cas limites (tri global, objectif atteint, fenêtre 30 j).

---

## [0.3.0] - 2026-08-25

### 🚀 Nouveautés & Évolutions Majeures
- **Refonte de l'algorithme `WearDay`** : Clôture définitive du cycle à l'atteinte de l'objectif, distinction nette entre Pause et Arrêt volontaire, continuité minuit sans réinitialisation à 00:00.
- **Migration Room v1 → v2** : ajout de la colonne `isManual` (sessions saisies manuellement), migration réelle préservant l'historique, index unique `index_single_active_session` sur les sessions actives (créé dans `onCreate` et dans la migration).
- **Intégration de Jetpack DataStore Preferences** : Stockage asynchrone sécurisé des préférences utilisateur (`GoalPreferences`).
- **Tuile Interactive Wear OS (ProtoLayout Material 3)** : Visualisation du temps de port et contrôle rapide (Démarrer / Pause).
- **Complication Dynamique** : Support `RANGED_VALUE` et `SHORT_TEXT` avec chronomètre dynamique (`CountUpTimeReference`).
- **Exportation CSV RFC 4180** : Ajout du BOM UTF-8 (`\uFEFF`), désamorçage des injections de formules et limitation du cache d'export à 5 fichiers max.

### 🛡️ Assurance Qualité & CI/CD
- **Intégration de Turbine (1.2.0)** : Tests réactifs des flux Kotlin `Flow` et `StateFlow`.
- **Intégration de Detekt (1.23.8) & Ktlint (12.1.2)** : Analyse statique de qualité et formatage automatique Kotlin.
- **LeakCanary (2.14)** : Détection automatique des fuites mémoire en mode Debug.
- **GitHub Actions CI** : Workflow d'intégration continue sous JDK 21 (`.github/workflows/ci.yml`).
