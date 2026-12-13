# Guide de Contribution à PreciousTracker

Merci de votre intérêt pour **PreciousTracker** ! Voici les consignes techniques et de confidentialité du projet.

---

## 🛠️ Stack & Style de Code

- **Cible :** Wear OS (`minSdk = 34`, `targetSdk = 36`, `compileSdk = 37.1`), JDK 21 pour les tests unitaires.
- **Normes Kotlin :** Respect des conventions Kotlin officielles, UDF stricte (`Route` stateful + `Screen` stateless `@Immutable` avec `collectAsStateWithLifecycle()`).
- **Formatage automatique :** Exécutez `./gradlew ktlintFormat` avant de commiter.
- **Analyse statique :** `./gradlew detekt` (`maxIssues: 0`) et `./gradlew :app:lintDebug` doivent passer sans erreur.
- **Architecture & flux :** Consultez [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (carte complète, invariants et ADR) et [AGENTS.md](AGENTS.md) (synthèse technique).
- **Diagnostics mémoire opt-in :** pour activer LeakCanary sur un build debug, utilisez `./gradlew :app:assembleDebug -PenableLeakCanary=true`. Désactivé par défaut pour préserver l'autonomie et la latence GC sur montre.

---

## 💬 Style des Commits

Privilégiez des messages clairs et concis (en anglais ou français selon le lot, ex. **Conventional Commits** : `feat:`, `fix:`, `perf:`, `refactor:`, `test:`, `ci:`, `docs:`, `chore:`).

Ne commitez **jamais** :
- De fichiers de clés (`*.keystore`, `*.jks`) ou `local.properties`.
- Le dossier local d'Android Studio (`.idea/`).

---

## 🔒 Confidentialité des métadonnées Git (conseil)

L'historique Git de ce dépôt est public. Si vous souhaitez ne pas exposer votre adresse email personnelle dans vos commits, pensez à configurer votre adresse `noreply` GitHub :

```bash
git config user.email "<id>+<login>@users.noreply.github.com"
```

---

## 🧪 Validation avant Pull Request

Assurez-vous que l'ensemble des vérifications suivantes passe localement :

```bash
./gradlew :app:testDebugUnitTest :app:koverHtmlReportDebug :app:koverVerifyDebug :app:detekt :app:ktlintCheck :app:lintDebug :app:compileDebugAndroidTestKotlin :app:assembleDebug :app:assembleStaging
```

La couverture minimale est fixée à **58 %** dans `app/build.gradle.kts`. Le rapport HTML se trouve dans `app/build/reports/kover/htmlDebug/`.

---

## ⚠️ Build Staging — Ne jamais distribuer publiquement

Le build type `staging` est signé avec la **clé de debug** (`signingConfig = debug`) et porte le suffixe `.debug` dans son `applicationId`. Il est destiné exclusivement aux tests de performance (R8, Baseline Profile, profilable) en local ou en CI.

**Ne publiez jamais un APK/AAB `staging` sur le Play Store, GitHub Releases, ou tout canal public.** Seuls les builds `release` (signés via `KEYSTORE_PATH` + secrets CI) sont destinés à la distribution.
