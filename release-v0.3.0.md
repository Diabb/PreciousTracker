# PreciousTracker v0.3.0 - Release Bêta 💍

**PreciousTracker** est votre compagnon de poignet pour un suivi simple, serein et précis de la contraception thermique masculine par anneau.

---

## 🚀 Principales Nouveautés & Évolutions

### ⏱️ Moteur Métier & Algorithme `WearDay`
- **Algorithme `WearDay` repensé** : Clôture définitive du cycle à l'atteinte de l'objectif, distinction nette entre Pause et Arrêt volontaire, continuité minuit sans réinitialisation à 00:00.
- **Durée de port réelle affichée** : Affichage honnête des heures/minutes effectives au-delà de l'objectif (ex: 16h), avec ratio de progression plafonné à 100%.

### 💾 Architecture & Persistance
- **Clean Architecture** (Data / Domain / Presentation) avec injection de dépendances Dagger Hilt.
- **Jetpack DataStore Preferences** (`GoalPreferences`) : Stockage réactif et asynchrone des réglages.
- **Base de données Room v1** : Schéma épuré (v1), suppression des anciennes migrations, index unique SQLite partiel `ON tracking_sessions ((1))` et filet de sécurité `fallbackToDestructiveMigration(dropAllTables = true)`.

### ⌚ Surfaces & Interface Wear OS
- **Tuile Interactive ProtoLayout Material 3** : Visualisation de la progression et contrôle rapide (Démarrer / Pause) directement sur l'écran d'accueil.
- **Complication Dynamique** : Types `RANGED_VALUE` et `SHORT_TEXT` avec chronomètre dynamique (`CountUpTimeReference`).
- **Mode Sombre AMOLED Exclusif** : Design épuré adapté aux écrans OLED de montre avec support de la couleur dynamique Material You (`dynamicColorScheme`).
- **Boutons de navigation indépendants** : Séparation des boutons Réglages et Historique en items distincts pour éliminer le rognage sur écran rond.

### 📤 Exportation & Sécurité
- **Export CSV RFC 4180** : Entête BOM UTF-8 (`\uFEFF`) pour la compatibilité Excel Windows, protection contre les injections de formules et limitation du cache d'export à 5 fichiers max.
- **Section Examens Médicalisés** : Inclusion automatique des résultats de spermogrammes dans le fichier d'export CSV.

### 🛡️ Qualité, Robustesse & CI/CD
- **Package officiel** : Renommé vers `com.diabb.precioustracker`.
- **Packaging & Signature Release** : Signature release dynamique via variables d'environnement, packaging d'ABIs natifs et règles ProGuard/R8 ciblées.
- **Journalisation sécurisée** : Intégration de Timber 5.0.1 avec `DebugTree` actif uniquement en build Debug.
- **Suite de Tests complète (111 unitaires + 20 d'accessibilité UI)** :
  - Tests unitaires Robolectric pour `GoalHelper`, `GoalScheduler`, `MaintenanceWorker`, `StartReminderWorker` et tous les Use Cases.
  - Tests d'accessibilité Compose instrumentés pour `TrackerScreen`, `HistoryScreen`, `SettingsScreen`, `MedicalScreen`, `AddManualSessionScreen` et `AddSpermTestScreen`.
- **GitHub Actions CI** : Validation automatisée sous JDK 21 (`ktlintCheck`, `detekt` strict `maxIssues: 0`, `testDebugUnitTest`, `lintDebug`, `assembleDebug`).
