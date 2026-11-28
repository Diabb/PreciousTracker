# Guide de Contribution à PreciousTracker

Merci de votre intérêt pour **PreciousTracker** ! Voici les consignes techniques et de confidentialité du projet.

---

## 🛠️ Stack & Style de Code

- **Cible :** Wear OS (`minSdk = 34`, `targetSdk = 35`, `compileSdk = 37`), JDK 21 pour les tests unitaires.
- **Normes Kotlin :** Respect des conventions Kotlin officielles, UDF stricte (`Route` stateful + `Screen` stateless `@Immutable` avec `collectAsStateWithLifecycle()`).
- **Formatage automatique :** Exécutez `./gradlew ktlintFormat` avant de commiter.
- **Analyse statique :** `./gradlew detekt` (`maxIssues: 0`) et `./gradlew :app:lintDebug` doivent passer sans erreur.
- **Architecture détaillée :** Consultez [AGENTS.md](AGENTS.md).

---

## 💬 Style des Commits

Privilégiez des messages clairs et concis (en anglais ou français selon le lot, ex. **Conventional Commits** : `feat:`, `fix:`, `perf:`, `refactor:`, `test:`, `ci:`, `docs:`, `chore:`).

Ne commitez **jamais** :
- De fichiers de clés (`*.keystore`, `*.jks`) ou `local.properties`.
- De fichiers d'état volatils d'Android Studio (`.idea/workspace.xml`, `.idea/deploymentTargetSelector.xml`, etc.).

---

## 🔒 Confidentialité des métadonnées Git

Aucune adresse email personnelle ne doit figurer dans les commits. Configurez votre identité Git avec votre adresse `noreply` GitHub :

```bash
git config user.email "<id>+<login>@users.noreply.github.com"
```

La CI rejette automatiquement tout commit utilisant une adresse email personnelle.

---

## 🧪 Validation avant Pull Request

Assurez-vous que l'ensemble des vérifications suivantes passe localement :

```bash
./gradlew ktlintCheck
./gradlew detekt
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
./gradlew :app:assembleStaging
```
