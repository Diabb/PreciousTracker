# Journal des Modifications (CHANGELOG)

Toutes les modifications notables apportées au projet **PreciousTracker** sont documentées dans ce fichier.

Le format est basé sur [Keep a Changelog](https://keepachangelog.com/fr/1.0.0/),
et ce projet adhère au [Semantic Versioning](https://semver.org/lang/fr/).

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
