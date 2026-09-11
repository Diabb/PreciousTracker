# Guide de Contribution à PreciousTracker

Merci de votre intérêt pour **PreciousTracker** ! Voici quelques consignes pour contribuer de manière efficace et harmonieuse au projet.

---

## 🛠️ Style de Code & Conventions

- **Normes Kotlin** : Le code doit respecter les conventions Kotlin officielles (*Kotlin Coding Conventions*).
- **Formatage automatique** : Exécutez `./gradlew ktlintFormat` avant de commiter pour formater automatiquement vos fichiers.
- **Analyse statique** : Exécutez `./gradlew detekt` pour vérifier qu'aucune violation de qualité n'est introduite.

---

## 💬 Style des Commits (Conventional Commits)

Nous suivons la convention **Conventional Commits** :

- `feat:` Nouvelle fonctionnalité (ex: `feat: ajout du support de la couronne rotative`).
- `fix:` Correction de bug (ex: `fix: resolution du declenchement de notification d'objectif`).
- `refactor:` Refactorisation du code sans changement de comportement.
- `test:` Ajout ou modification de tests unitaires/UI.
- `ci:` Configuration des pipelines GitHub Actions / Gradle.
- `docs:` Documentation (`README`, `CHANGELOG`, KDoc).
- `chore:` Tâches de maintenance secondaires.

---

## 🧪 Tests & Validation

Avant de soumettre une Pull Request, assurez-vous que toutes les commandes suivantes s'exécutent avec succès :

```bash
./gradlew ktlintCheck            # 0 erreur
./gradlew detekt                 # 0 violation (maxIssues: 0)
./gradlew :app:testDebugUnitTest # 100% de succès
./gradlew :app:assembleDebug     # Build réussi
```
