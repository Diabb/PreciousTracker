# PreciousTracker

**Application Wear OS et téléphone Android autonome, sobre et 100 % hors-ligne pour le suivi quotidien de la contraception thermique masculine par anneau.**

![Wear OS 5+](https://img.shields.io/badge/Wear%20OS-5%2B%20(API%2034%2B)-E6A14A?style=flat-square)
![Android 10+](https://img.shields.io/badge/Android-10%2B%20(API%2029%2B)-72C894?style=flat-square)
![Offline Only](https://img.shields.io/badge/Confidentialit%C3%A9-100%25%20Hors--ligne-72C894?style=flat-square)
[![Release](https://img.shields.io/badge/Release-Derni%C3%A8re%20version-informational?style=flat-square)](https://github.com/Diabb/PreciousTracker/releases/latest)
![License MIT](https://img.shields.io/badge/Licence-MIT-lightgrey?style=flat-square)

---

## But de l'application

La **contraception thermique par anneau** demande une rigueur quotidienne : porter le dispositif pendant une durée cible régulière (généralement **15 heures par jour**), enchaîner les jours sans rupture de cycle, surveiller les éventuels dépassements prolongés et planifier un **spermogramme de contrôle tous les 90 jours**.

**PreciousTracker** répond à ce besoin avec trois principes directeurs :

1. **Autonome sur montre ou téléphone** : utilisable **au poignet seul** (`:wear` — démarrage, pause, saisie nocturne, Tuile Wear OS, Complication de cadran), **sur téléphone seul** (`:phone` — stockage JSON atomique, widgets Glance, rappels locaux), ou les deux reliés en local via Data Layer (sans cloud).
2. **Discrétion & Lisibilité horlogère** : cadran OLED noir absolu (`#000000`) serti d'une inscription calligraphique Tengwar originale à progression thermique (cuivre gravé → braises et or incandescent chauffé à blanc), avec notifications privées sur écran verrouillé (`VISIBILITY_PRIVATE`).
3. **Confidentialité absolue** : les données de santé intime n'ont rien à faire sur un serveur tiers. L'application ne demande **aucune permission `INTERNET`**, ne contient aucun traceur et stocke tout localement avec export/import **JSON**.

> *Avertissement : PreciousTracker est un carnet de suivi personnel. Il ne constitue pas un dispositif médical et ne remplace ni l'avis d'un professionnel de santé ni les spermogrammes de contrôle.*

---

## Captures d'écran

### Montre Wear OS

<div align="center">
  <table>
    <tr>
      <td align="center" width="33%">
        <img src="docs/screenshots/tracker_wearing.png" width="210" alt="Cadran en cours de port" /><br />
        <sub><b>Cadran actif</b> — Port en cours & heure de fin estimée</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/tracker_goal_reached.png" width="210" alt="Objectif atteint" /><br />
        <sub><b>Objectif atteint</b> — Anneau intégralement forgé en or incandescent</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/history.png" width="210" alt="Historique et série" /><br />
        <sub><b>Historique</b> — Série (<i>streak</i>) & graphique 7 jours</sub>
      </td>
    </tr>
    <tr>
      <td align="center" width="33%">
        <img src="docs/screenshots/medical.png" width="210" alt="Suivi médical" /><br />
        <sub><b>Suivi médical</b> — Échéance +90j & spermogrammes</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/more.png" width="210" alt="Menu Plus" /><br />
        <sub><b>Hub</b> — Accès rapide Médical & Réglages</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/settings.png" width="210" alt="Réglages" /><br />
        <sub><b>Réglages</b> — Objectif, rappels & sauvegardes</sub>
      </td>
    </tr>
  </table>
</div>

### Téléphone Android (autonome ou compagnon)

<div align="center">
  <table>
    <tr>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_tracker.png" width="185" alt="Téléphone — Suivi actif" /><br />
        <sub><b>Suivi</b> — Anneau OLED, marge de pause & série</sub>
      </td>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_history.png" width="185" alt="Téléphone — Historique et statistiques" /><br />
        <sub><b>Historique</b> — 7j/30j/90j, 6 statistiques & calendrier</sub>
      </td>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_medical.png" width="185" alt="Téléphone — Suivi médical" /><br />
        <sub><b>Médical</b> — Phase OMS, courbe & frise +90j</sub>
      </td>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_settings.png" width="185" alt="Téléphone — Réglages" /><br />
        <sub><b>Réglages</b> — Objectif, rappels, JSON & mode local</sub>
      </td>
    </tr>
  </table>
</div>

---

## Statut du projet

- **Dernière version :** [Télécharger l'APK signé](https://github.com/Diabb/PreciousTracker/releases/latest) ([toutes les releases](https://github.com/Diabb/PreciousTracker/releases)) — `2.6.1`
- **Cibles :** mono-repo Gradle 3 modules — `:shared` (Kotlin JVM pur), `:wear` Wear OS 5+ (`minSdk = 34`, `targetSdk = 36`, `compileSdk = 37.1`) et `:phone` Android (`minSdk = 29`, `targetSdk = 36`, `compileSdk = 37.1`)
- **Stack :** Kotlin 2.4, Jetpack Wear Compose Material 3 (`1.7.2`), Material 3, Jetpack Glance (`1.2.0`), Navigation 3, Room (`precious_v2.db` sur montre), stockage JSON atomique (sur téléphone), DataStore, Hilt, WorkManager, ProtoLayout Material 3 & Complications.

> **Note de migration v0.4.x → v2.0.0 :** La v2 repose sur une nouvelle architecture et une nouvelle base de données (`precious_v2.db`). La mise à jour depuis la `v0.4.0` repart sur un historique vierge (les exports CSV v0.4 ne sont pas importables directement en v2).

---

## Fonctionnalités clés

- **Cadran Anneau Unique OLED & Progression thermique** : Inscription calligraphique Tengwar originale sur fond noir absolu `#000000` — la partie restante est gravée en bronze/cuivre sombre (`#5A3B22`) tandis que la progression s'embrase en braises ardentes (`#D84300` / `#FF6D00`) et or incandescent chauffé à blanc (`#FFD54F` → `#FFF5CC`) jusqu'à l'objectif atteint (avec célébration one-shot + vibration signature, et respiration douce en pause) — avec pastille d'heure de fin estimée (12h/24h système), bouton direct *Terminer*, alerte de dépassement continu `> 24h` et mode **Ambient (AOD)** optimisé sans flou.
- **Contrôle rapide au poignet** : Démarrer / Pause / Reprendre via `EdgeButton`, geste à une main (**One-Handed Gesture**), Tuile interactive Wear OS à **anneau Tengwar continu 360°** et Complication de cadran (`SHORT_TEXT` et `RANGED_VALUE`).
- **Historique & Statistiques avancées** : Série de jours consécutifs (*streak*), accordéons mensuels et graphique 7 jours sur la montre (lettre et numéro du jour), et sur le téléphone : onglets **M3 Expressive** segmentés (**7j / 30j / 90j**, évolution mensuelle, profil de port, barres cliquables, grille de **6 statistiques** et **calendrier mensuel interactif**), suivi continu des sessions à cheval sur minuit (rattachées à leur jour de début), suppression sécurisée par glissement (`SwipeToReveal`), ajout manuel de sessions et **retrait d'une plage horaire** (ex. oubli de pause) via un **cadran 24h Anneau Unique** interactif sur la montre (tactile + couronne rotative, pas `±1m`/`±5m`/`±15m`).
- **Widgets & Mise à jour hors-ligne** : Widgets Android **Jetpack Glance 2×2 et 4×2** hors-ligne avec fondu Tengwar sur l'écran d'accueil du téléphone, et mise à jour de l'APK montre hors-ligne depuis le téléphone via `ChannelClient` et `PackageInstaller`.
- **Suivi médical intégré** : Enregistrement et **édition** des spermogrammes (concentration en M/mL avec seuils visuels `< 1`, `1–15`, `> 15 M/mL`, mobilité en % avec palier `1 %` et jours d'abstinence optionnels `1–30 j`), calcul automatique de la prochaine échéance (`+90 jours`) ajustable par pas de `±7 jours` avec aperçu en direct et suppression par glissement (`SwipeToReveal`).
- **Rappels discrets** : Alertes ponctuelles optionnelles avec actions directes — rappel matinal et **rappel d'oubli** le soir (21h00 par défaut) avec bouton *Démarrer*, objectif atteint et pause prolongée `> 2h` avec bouton *Terminer* — recalées automatiquement après redémarrage ou changement de fuseau horaire, avec visibilité protégée sur écran verrouillé (`VISIBILITY_PRIVATE`).
- **Sauvegarde & Portabilité** : Export/Import complet au format **JSON** (sessions multi-segments, spermogrammes avec abstinence et notes, réglages), rotation automatique des 5 derniers exports et suppression complète optionnelle.
- **Confidentialité absolue** : Zéro permission `INTERNET`, zéro télémétrie/analytics, `android:allowBackup="false"`. Voir [PRIVACY.md](PRIVACY.md).

---

## Installation & Développement

### Prérequis

- Android Studio (version récente avec JBR 21)
- JDK 21 (pour l'exécution des tests unitaires Robolectric)
- Android SDK `37.1`
- Une montre Wear OS 5+ (`API 34+`) **ou** un téléphone Android 10+ (`API 29+`) (émulateur ou appareil réel)

### Cloner et compiler

```bash
git clone https://github.com/Diabb/PreciousTracker.git
cd PreciousTracker
./gradlew :wear:assembleDebug :phone:assembleDebug
```

Les variantes disponibles (`:wear` et `:phone`) :
- **`debug`** (`com.diabb.precioustracker.debug`) : installable côte à côte avec la version Release sans écraser vos données réelles.
- **`staging`** (`com.diabb.precioustracker.debug`) : build optimisée/obfusquée **R8** signée avec la clé debug et profilable (`./gradlew :wear:assembleStaging :phone:assembleStaging`), idéale pour mesurer les performances réelles.
- **`release`** (`com.diabb.precioustracker`) : build de production R8 signée avec votre keystore privé.

### Qualité du code & Tests

```bash
./gradlew :shared:test :wear:testDebugUnitTest :phone:testDebugUnitTest :wear:koverHtmlReportDebug :wear:koverVerifyDebug :phone:koverHtmlReportDebug :phone:koverVerifyDebug detekt ktlintCheck :wear:lintDebug :phone:lintDebug :wear:compileDebugAndroidTestKotlin :phone:compileDebugAndroidTestKotlin
```

Le seuil minimal de couverture est fixé à **85 %** sur `:shared` et **64 %** sur `:wear` et `:phone` (`shared/build.gradle.kts`, `wear/build.gradle.kts`, `phone/build.gradle.kts`) ; les rapports HTML sont générés dans `shared/build/reports/kover/html/`, `wear/build/reports/kover/htmlDebug/` et `phone/build/reports/kover/htmlDebug/`.

Pour inclure les builds de vérification avant une PR, utilisez la [commande complète du guide de contribution](CONTRIBUTING.md#-validation-avant-pull-request).

---

## Sauvegarde & Restauration (Montre / ADB)

Depuis **Réglages > Sauvegarde** sur la montre :
- **Exporter JSON** écrit dans `Documents/PreciousTracker/` (via `MediaStore`) ainsi qu'une copie locale dans `Android/data/<package>/files/exports/` (avec rotation automatique des 5 fichiers les plus récents).
- **Importer JSON** restaure automatiquement la sauvegarde valide la plus récente de manière idempotente et sans doublons/chevauchements.

Récupérer vos exports sur ordinateur via `adb` :
```bash
adb pull /sdcard/Documents/PreciousTracker/ ./mes_sauvegardes/
```

---

## Distribution & Signature Release

Les releases GitHub sont compilées et signées automatiquement par GitHub Actions ([`.github/workflows/release.yml`](.github/workflows/release.yml)).

### Générer un keystore privé (une seule fois)

```bash
keytool -genkeypair -v \
  -keystore precious-tracker-release.keystore \
  -alias precious-tracker \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=PreciousTracker, OU=Personal, O=Example, C=FR"
```

> Conservez précieusement ce fichier hors du dépôt Git (`*.keystore` est ignoré). Sa perte empêche toute mise à jour ultérieure de l'application sans désinstallation.

### Compiler une Release localement

```bash
export KEYSTORE_PATH=/chemin/vers/precious-tracker-release.keystore
export KEYSTORE_PASSWORD=<votre_mot_de_passe>
export KEY_ALIAS=precious-tracker
export KEY_PASSWORD=<votre_mot_de_passe>

./gradlew :wear:assembleRelease :phone:assembleRelease
```

Les APKs signés sont générés dans `wear/build/outputs/apk/release/wear-release.apk` et `phone/build/outputs/apk/release/phone-release.apk`.

### Secrets GitHub Actions requis pour les Releases

- `KEYSTORE_BASE64` : keystore encodé en Base64 (`base64 -w 0 precious-tracker-release.keystore`)
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

Le tag de version doit correspondre exactement à `versionName` dans `wear/build.gradle.kts` et `phone/build.gradle.kts` (ex. `2.6.1` → tag `v2.6.1`) ; le workflow refuse toute publication dont les valeurs diffèrent.

---

## Documentation associée

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — Architecture, flux de données, invariants & ADR
- [AGENTS.md](AGENTS.md) — Consignes techniques synthétiques (développeurs & assistants IA)
- [CHANGELOG.md](CHANGELOG.md) — Historique des versions
- [PRIVACY.md](PRIVACY.md) — Politique de confidentialité
- [SECURITY.md](SECURITY.md) — Sécurité & signalement de vulnérabilités
- [CONTRIBUTING.md](CONTRIBUTING.md) — Guide de contribution

---

## Licence & Crédits

- **Code source :** distribué sous licence **MIT**. Consultez [LICENSE](LICENSE) pour plus de détails.
- **Police Tengwar :** *Tengwar Annatar* (v1.20) par **Johan Winge** — distribuée gratuitement pour un usage non commercial (*freeware for non-commercial use*). Conformément à sa licence de redistribution, la distribution officielle complète et non modifiée (les 8 polices `.ttf`, la documentation `tngandoc.pdf` et [`readme.txt`](third_party/tengwar-annatar/readme.txt)) est incluse dans [`third_party/tengwar-annatar/`](third_party/tengwar-annatar/) ; seule `tngani.ttf` est embarquée dans l'APK. L'inscription affichée sur le cadran est un texte original (*« PreciousTracker · One Ring to keep them warm, and in the daily routine bind them »*).
