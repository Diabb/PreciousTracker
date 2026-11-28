# PreciousTracker

**PreciousTracker** est un compagnon Wear OS autonome, sobre et **100 % hors-ligne** conçu pour le suivi quotidien de la contraception thermique masculine par anneau.

Pensée comme un instrument horloger intime sur fond noir OLED absolu, l'application permet de consigner son temps de port, de suivre ses résultats médicaux et de garder le contrôle total de ses données directement au poignet.

Pour en savoir plus sur la démarche et les aspects pratiques, consultez la [ressource dédiée sur Notion](https://samflam.notion.site/Otoko-Contraception-Autonome-93fd30b3034d465096fc939959ce01d8).

---

## Statut du projet

- **Version actuelle :** `2.0.0`
- **Cible :** Montres Wear OS 5+ (`minSdk = 34`, `targetSdk = 35`, `compileSdk = 37` — Samsung Galaxy Watch, Pixel Watch, OnePlus Watch, etc.)
- **Stack :** Kotlin 2.2, Jetpack Wear Compose Material 3 (`1.7.2`), Navigation 3, Room (`precious_v2.db`), DataStore, Hilt, WorkManager, ProtoLayout Material 3 & Complications.

> **Note de migration v0.4.x → v2.0.0 :** La v2 repose sur une nouvelle architecture et une nouvelle base de données (`precious_v2.db`). La mise à jour depuis la `v0.4.0` repart sur un historique vierge (les exports CSV v0.4 ne sont pas importables directement en v2).

---

## Fonctionnalités clés

- **Cadran horloger OLED & Runes progressives** : Cadran périmétrique gravé sur fond noir `#000000` (ambre actif `#E6A14A` basculant en sauge minérale `#72C894` une fois l'objectif atteint), estimation de l'heure de fin, alerte de dépassement `> 24h` et mode **Ambient** filaire basse consommation.
- **Contrôle rapide au poignet** : Démarrer / Pause / Reprendre via `EdgeButton`, geste à une main (**One-Handed Gesture**), Tuile interactive Wear OS et Complication de cadran (`SHORT_TEXT` et `RANGED_VALUE`).
- **Historique & Saisie manuelle** : Série de jours consécutifs (*streak*), graphique des 7 derniers jours, découpage automatique à minuit et ajout manuel de sessions (y compris les nuits à cheval sur minuit).
- **Suivi médical intégré** : Enregistrement des spermogrammes (concentration en M/mL et mobilité en %), calcul automatique de la prochaine échéance (`+90 jours`) ajustable par pas de `±7 jours`.
- **Rappels discrets** : Alertes optionnelles (objectif atteint, pause prolongée `> 2h`, rappel matinal personnalisable), recalées automatiquement après redémarrage ou changement de fuseau horaire, avec visibilité protégée sur écran verrouillé (`VISIBILITY_PRIVATE`).
- **Sauvegarde & Portabilité** : Export/Import complet au format **JSON** (sessions multi-segments, spermogrammes et réglages) et rapport quotidien **CSV** (RFC 4180 + BOM UTF-8), rotation automatique des 5 derniers exports et suppression complète optionnelle.
- **Confidentialité absolue** : Zéro permission `INTERNET`, zéro télémétrie/analytics, `android:allowBackup="false"`. Voir [PRIVACY.md](PRIVACY.md).

---

## Installation & Développement

### Prérequis

- Android Studio (version récente avec JBR 21)
- JDK 21 (pour l'exécution des tests unitaires Robolectric)
- Android SDK `37`
- Une montre Wear OS 5+ (`API 34+`) ou un émulateur Wear OS

### Cloner et compiler

```bash
git clone https://github.com/Diabb/PreciousTracker.git
cd PreciousTracker
./gradlew :app:assembleDebug
```

Les variantes disponibles :
- **`debug`** (`com.diabb.precioustracker.debug`) : installable côte à côte avec la version Release sans écraser vos données réelles.
- **`staging`** (`com.diabb.precioustracker.debug`) : build optimisée/obfusquée **R8** signée avec la clé debug et profilable (`./gradlew :app:assembleStaging`), idéale pour mesurer les performances réelles sur montre.
- **`release`** (`com.diabb.precioustracker`) : build de production R8 signée avec votre keystore privé.

### Qualité du code & Tests

```bash
./gradlew ktlintCheck            # Style Kotlin
./gradlew detekt                 # Analyse statique (0 tolérance)
./gradlew :app:lintDebug         # Android Lint
./gradlew :app:testDebugUnitTest # Suite de tests unitaires (Room, Moteur, Backup, ViewModels, Workers)
```

---

## Sauvegarde & Restauration (Montre / ADB)

Depuis **Réglages > Sauvegarde** sur la montre :
- **Exporter JSON / CSV** écrit dans `Documents/PreciousTracker/` (via `MediaStore`) ainsi qu'une copie locale dans `Android/data/<package>/files/exports/` (avec rotation automatique des 5 fichiers les plus récents).
- **Importer JSON / CSV** restaure automatiquement la sauvegarde valide la plus récente de manière idempotente et sans doublons/chevauchements.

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
  -dname "CN=PreciousTracker, OU=Personal, O=Diabb, C=FR"
```

> Conservez précieusement ce fichier hors du dépôt Git (`*.keystore` est ignoré). Sa perte empêche toute mise à jour ultérieure de l'application sans désinstallation.

### Compiler une Release localement

```bash
export KEYSTORE_PATH=/chemin/vers/precious-tracker-release.keystore
export KEYSTORE_PASSWORD=<votre_mot_de_passe>
export KEY_ALIAS=precious-tracker
export KEY_PASSWORD=<votre_mot_de_passe>

./gradlew :app:assembleRelease
```

L'APK signé est généré dans `app/build/outputs/apk/release/app-release.apk`.

### Secrets GitHub Actions requis pour les Releases

- `KEYSTORE_BASE64` : keystore encodé en Base64 (`base64 -w 0 precious-tracker-release.keystore`)
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

---

## Documentation associée

- [CHANGELOG.md](CHANGELOG.md) — Historique des versions
- [PRIVACY.md](PRIVACY.md) — Politique de confidentialité
- [SECURITY.md](SECURITY.md) — Sécurité & signalement de vulnérabilités
- [CONTRIBUTING.md](CONTRIBUTING.md) — Guide de contribution
- [AGENTS.md](AGENTS.md) — Architecture & consignes techniques

---

## Licence

Ce projet est distribué sous licence **MIT**. Consultez [LICENSE](LICENSE) pour plus de détails.
