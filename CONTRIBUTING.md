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

## 🔒 Confidentialité des métadonnées git

Aucune adresse email personnelle ne doit figurer dans les métadonnées des commits (moissonnable par des bots si le dépôt devient public). Configurez votre identité git avec l'adresse noreply GitHub :

```bash
git config user.email "5625277+Diabb@users.noreply.github.com"
```

La CI rejette tout commit signé avec une adresse autre que `@users.noreply.github.com` ou `@mistral.ai`.

---

## 🧪 Tests & Validation

Avant de soumettre une Pull Request, assurez-vous que toutes les commandes suivantes s'exécutent avec succès :

```bash
./gradlew ktlintCheck            # 0 erreur
./gradlew detekt                 # 0 violation (maxIssues: 0)
./gradlew :app:testDebugUnitTest # 100% de succès
./gradlew :app:assembleDebug     # Build réussi
```
