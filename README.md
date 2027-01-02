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
        <img src="docs/screenshots/phone_tracker.png" width="155" alt="Téléphone — Suivi actif" /><br />
        <sub><b>Suivi</b> — Anneau OLED, marge de pause & série</sub>
      </td>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_history.png" width="155" alt="Téléphone — Historique et statistiques" /><br />
        <sub><b>Historique</b> — 7j/30j/90j, 6 statistiques & calendrier</sub>
      </td>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_stats_geek.png" width="155" alt="Téléphone — Mode geek (Stats avancées)" /><br />
        <sub><b>Mode geek</b> — Télémétrie, matrice 90 j & habitudes 24h</sub>
      </td>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_medical.png" width="155" alt="Téléphone — Suivi médical" /><br />
        <sub><b>Médical</b> — Phase OMS, courbe & frise +90j</sub>
      </td>
    </tr>
    <tr>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_settings.png" width="155" alt="Téléphone — Réglages" /><br />
        <sub><b>Réglages</b> — Objectif, thèmes, Noir pur OLED & mode geek</sub>
      </td>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_day_detail.png" width="155" alt="Téléphone — Détail d'une journée" /><br />
        <sub><b>Détail du jour</b> — Frise 24h, sessions & actions</sub>
      </td>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_add_session.png" width="155" alt="Téléphone — Ajout manuel d'une session" /><br />
        <sub><b>Ajout de port</b> — Plage 24h, durées rapides & créneaux libres</sub>
      </td>
      <td align="center" width="25%">
        <img src="docs/screenshots/phone_add_sperm_test.png" width="155" alt="Téléphone — Nouveau spermogramme" /><br />
        <sub><b>Nouveau test</b> — Concentration, mobilité, abstinence & notes</sub>
      </td>
    </tr>
  </table>
</div>

---

## Statut du projet

- **Dernière version :** [Télécharger l'APK signé](https://github.com/Diabb/PreciousTracker/releases/latest) ([toutes les releases](https://github.com/Diabb/PreciousTracker/releases)) — `2.8.0`
- **Cibles :** mono-repo Gradle 3 modules — `:shared` (Kotlin JVM pur), `:wear` Wear OS 5+ (`minSdk = 34`, `targetSdk = 36`, `compileSdk = 37.1`) et `:phone` Android (`minSdk = 29`, `targetSdk = 36`, `compileSdk = 37.1`)
- **Stack :** Kotlin 2.4, Jetpack Wear Compose Material 3 (`1.7.2`), Material 3, Jetpack Glance (`1.2.0`), Navigation 3, Room (`precious_v2.db` sur montre), stockage JSON atomique (sur téléphone), DataStore, Hilt, WorkManager, ProtoLayout Material 3 & Complications.

> **Note de migration v0.4.x → v2.0.0 :** La v2 repose sur une nouvelle architecture et une nouvelle base de données (`precious_v2.db`). La mise à jour depuis la `v0.4.0` repart sur un historique vierge (les exports CSV v0.4 ne sont pas importables directement en v2).

---

## Fonctionnalités clés

### Expérience commune (montre & téléphone)

- **Cadran Anneau Unique OLED** : inscription calligraphique *Tengwar Annatar Italic* originale sur fond noir absolu (`#000000`), progression thermique du bronze vers l'or incandescent, heure de fin estimée (12h/24h système), célébration à l'objectif et alerte de dépassement continu (`> 24h`).
- **Suivi de session fiable** : démarrer, mettre en pause, reprendre et terminer en un geste, avec continuité automatique des sessions à cheval sur minuit (rattachées à leur jour de début).
- **Suivi médical intégré** : enregistrement, édition et suppression des spermogrammes (concentration, mobilité `±1 %`, abstinence `1–30 j`), phase OMS (`Initiation` / `1/2 < 1 M/mL` / `Confirmé`), échéance `+90 jours` ajustable par pas de `±7 jours`.
- **Rappels discrets** : alertes optionnelles avec actions directes (rappel matin, rappel d'oubli le soir, objectif atteint, pause prolongée `> 2h`), recalées après redémarrage ou changement de fuseau horaire et masquées sur écran verrouillé.
- **Portabilité & confidentialité** : export/import complet **JSON** (rotation des 5 derniers exports), suppression totale optionnelle, **zéro permission `INTERNET`**, zéro traceur, `android:allowBackup="false"`. Voir [PRIVACY.md](PRIVACY.md).

### Montre Wear OS (`:wear`)

- **Autonomie totale au poignet** : contrôle rapide, geste à une main (**One-Handed Gesture**), **Tuile** interactive à anneau 360°, **Complication** de cadran (`SHORT_TEXT` / `RANGED_VALUE`) et mode **Ambient (AOD)** optimisé.
- **Historique & cadran 24h** : série (*streak*), graphique 7 jours, accordéons mensuels, ajout manuel et **retrait d'une plage horaire** (ex. oubli de pause) au tactile ou à la couronne rotative.

### Téléphone Android (`:phone`)

- **Téléphone seul ou compagnon local** : utilisable **sans montre** (stockage JSON atomique local) ou relié à la montre en local via Bluetooth/Data Layer — jamais de cloud.
- **Statistiques & historique M3 Expressive** : fenêtres **7j / 30j / 90j**, barres cliquables, grille de **6 statistiques**, évolution mensuelle, profil de port, calendrier mensuel interactif et suivi de conformité **90j** sur chaque spermogramme.
- **Widgets & mise à jour montre** : widgets **Jetpack Glance `2×2` et `4×2`** hors-ligne sur l'écran d'accueil, et transfert hors-ligne de l'APK montre depuis le téléphone (voir [docs/SIDELOAD_WATCH_WIFI.md](docs/SIDELOAD_WATCH_WIFI.md)).

---

## Installation & Développement

### Mises à jour via Obtainium (recommandé)

L'application ne demandant aucune permission `INTERNET`, [Obtainium](https://github.com/ImranR98/Obtainium) permet de suivre et d'installer automatiquement les nouvelles releases GitHub signées :

1. **URL de l'application :** `https://github.com/Diabb/PreciousTracker`
2. **Expression régulière de filtre d'APK :**
   - **Téléphone Android :** `^PreciousTracker-mobile-v.*\.apk$`
   - **Montre Wear OS :** `^PreciousTracker-wear-v.*\.apk$`
3. **Version :** détection standard via le tag GitHub (`v2.10.0`).

> Les artefacts release conservent volontairement le préfixe `PreciousTracker-mobile-v*` (ainsi que leurs fichiers `.sha256`) pour ne pas casser les filtres Obtainium existants.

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
./gradlew :shared:test :shared:koverHtmlReport :shared:koverVerify :wear:testDebugUnitTest :phone:testDebugUnitTest :wear:koverHtmlReportDebug :wear:koverVerifyDebug :phone:koverHtmlReportDebug :phone:koverVerifyDebug detekt ktlintCheck :wear:lintDebug :phone:lintDebug :wear:compileDebugAndroidTestKotlin :phone:compileDebugAndroidTestKotlin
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

Le tag de version doit correspondre exactement à `versionName` dans `wear/build.gradle.kts` et `phone/build.gradle.kts` (ex. `2.8.0` → tag `v2.8.0`) ; le workflow refuse toute publication dont les valeurs diffèrent.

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
