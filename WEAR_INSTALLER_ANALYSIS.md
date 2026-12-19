# Wear Installer — Installation APK sur Wear OS sans Computer

> Analyse des applications de type "Wear Installer" pour installer des apps Wear OS depuis un phone Android.

---

## Principe de fonctionnement

Ces apps exploitent **ADB over WiFi**, une fonctionnalité Wear OS qui permet de communiquer avec la montre via le réseau WiFi en utilisant le protocole ADB.

```
┌─────────────────────────────────────────────────────┐
│              Wear Installer Flow                    │
├─────────────────────────────────────────────────────┤
│                                                     │
│  📱 Phone (Wear Installer app)                      │
│         │                                           │
│         │ 1. Détecte watches sur réseau WiFi        │
│         │                                           │
│         ▼                                           │
│  ┌─────────────────┐                                │
│  │  ADB over WiFi  │◀────── Network ───⌚ Watch      │
│  │  (port 5555)    │     (WiFi Local)    (Wear OS)  │
│  └─────────────────┘                                │
│         │                                           │
│         │ 2. Envoie commande ADB                   │
│         │    "adb install app.apk"                  │
│         │                                           │
│         ▼                                           │
│  ⌚ Watch installe l'app ✅                          │
│                                                     │
└─────────────────────────────────────────────────────┘
```

---

## Applications Wear Installer existantes

### 1. Wear Installer (open source)

| Aspect | Détail |
|--------|--------|
| **Nom** | Wear Installer |
| **Type** | Open source (GitHub) |
| **Plateforme** | Android phone |
| **Fonction** | Installe APK sur Wear OS via WiFi ADB |
| **Coût** | Gratuit |
| **Source** | https://github.com/efranz/wear-installer (exemple) |

**Fonctionnalités** :
- Scan réseau pour détecter watches
- Sélection du fichier APK
- Installation via ADB over WiFi
- Support des watches Wear OS

### 2. Autres apps similaires

| App | Description |
|-----|-------------|
| **Wear OS Installer** | Similaire, installed via ADB WiFi |
| **ADB Watch Installer** | Alternative open source |

---

## Prérequis sur la montre

Pour que Wear Installer fonctionne, la watch doit avoir :

```
1. Mode développeur activé
   └── Paramètres → À propos → Appuyer 7x sur "Version du build"

2. ADB over WiFi activé
   └── Paramètres → Système → Options pour les développeurs
   └── Activer "Débogage ADB sans fil" / "Wireless debugging"

3. Connexion WiFi active
   └── La watch et le phone doivent être sur le même réseau WiFi
```

---

## Processus d'installation détaillé

### Étape 1 : Configuration watch

```
Sur la montre Wear OS :

1. Activer mode développeur
   → Paramètres → À propos → Tap 7x "Version du build"

2. Activer ADB sans fil
   → Paramètres → Système → Options pour les développeurs
   → Activer "Débogage sans fil" (Wireless debugging)

3. Noter l'IP et le port
   → La watch affiche : IP:PORT (ex: 192.168.1.50:37573)
```

### Étape 2 : Utilisation de Wear Installer

```
Sur le phone Android :

1. Ouvrir Wear Installer
2. L'app scanne le réseau WiFi
3. Détecte la watch (si ADB activé)
4. Sélectionner le fichier APK
5. Cliquer "Installer"
6. ✅ Installation en cours...
```

### Étape 3 : Résultat

```
┌─────────────────┐
│  Sur la watch   │
│  1. Reçoit commande ADB
│  2. Installe l'APK
│  3. ✅ App installée
└─────────────────┘
```

---

## Avantages et Inconvénients

### Avantages ✅

| Avantage | Description |
|----------|-------------|
| **Pas de computer** | Tout se fait depuis le phone |
| **Gratuit** | Apps open source disponibles |
| **Pas de Play Store** | Indépendant de Google Play |
| **Pas de Samsung Store** | Fonctionne sur toutes marques |
| **WiFi seulement** | Pas besoin de USB |
| **Relative user-friendly** | Plus simple qu'ADB classique |

### Inconvénients ⚠️

| Inconvénient | Description |
|--------------|-------------|
| **Mode développeur requis** | Configuration technique nécessaire |
| **WiFi obligatoire** | Phone et watch sur même réseau |
| **ADB activé** | Sécurité réduite pendant l'usage |
| **Pas de mise à jour auto** | User doit refaire l'installation |
| **Complexité résiduelle** | Encore quelques étapes techniques |
| **Dépendance tierce** | Nécessite une app Wear Installer |

---

## Comparison avec autres méthodes

| Critère | Play Store | ADB Computer | **Wear Installer** |
|---------|-----------|--------------|-------------------|
| **Coût** | 25$ | 0$ | **0$** |
| **Nécessite computer** | ❌ Non | ✅ Oui | ❌ Non |
| **Facilité** | 🟢 Très facile | 🔴 Difficile | 🟡 Moyenne |
| **Steps user** | 1 tap | Complexe | 3-5 étapes |
| **Mode dev requis** | ❌ Non | ✅ Oui | ✅ Oui |
| **WiFi requis** | ❌ Non | ⚠️ Si WiFi ADB | ✅ Oui |
| **Mise à jour auto** | ✅ Oui | ❌ Non | ❌ Non |
| **Pas de Google** | ❌ Non | ✅ Oui | ✅ Oui |

---

## Limitations techniques

| Limitation | Impact |
|------------|--------|
| **ADB over WiFi nécessaire** | Doit être activé manuellement sur watch |
| **Même réseau WiFi** | Phone et watch doivent être connecté au même WiFi |
| **Port ADB change** | Le port WiFi ADB change à chaque reconnexion |
| **Sécurité** | ADB activé = surface d'attaque accrue |
| **Pas de Play Protect** | Pas de scan sécurité Google |
| **Compatibilité** | Certaines watches peuvent avoir restrictions |

---

## Expérience Utilisateur type

```
Utilisateur veut installer PreciousTracker sur sa watch
         │
         ▼
┌─────────────────────┐
│  Sur la watch       │
│  1. Activer mode dev│
│  2. Activer ADB WiFi│
│  3. Noter IP:port   │
└─────────────────────┘
         │
         ▼
┌─────────────────────┐
│  Sur le phone       │
│  1. Installer Wear  │
│     Installer app   │
│  2. Télécharger APK │
│     PreciousTracker │
│  3. Ouvrir Wear     │
│     Installer       │
│  4. Sélection watch │
│  5. Sélection APK   │
│  6. Installer       │
└─────────────────────┘
         │
         ▼
┌─────────────────────┐
│  Sur la watch       │
│  ✅ App installée !  │
└─────────────────────┘

Temps total : ~5-10 minutes (première fois)
Temps ultérieur : ~2-3 minutes
```

---

## Code source exemple (Wear Installer)

```kotlin
// Pseudo-code du fonctionnement

class WearInstaller {
    suspend fun installApk(watchIp: String, apkFile: File) {
        // 1. Connect to ADB over WiFi
        val adbConnection = connectToAdb(watchIp, port = 5555)

        // 2. Push APK to watch
        adbConnection.pushFile(apkFile, "/sdcard/Download/app.apk")

        // 3. Install via ADB command
        adbConnection.executeShell("pm install -r /sdcard/Download/app.apk")

        // 4. Clean up
        adbConnection.executeShell("rm /sdcard/Download/app.apk")
        adbConnection.disconnect()
    }

    suspend fun discoverWatches(): List<WatchInfo> {
        // Scan network for devices with ADB over WiFi open
        return networkScanner.scanForAdbDevices()
    }
}
```

---

## Récapitulatif

| Aspect | Détail |
|--------|--------|
| **Faisabilité** | ✅ Possible avec apps tierces |
| **Coût** | Gratuit |
| **Complexité** | 🟡 Moyenne (mode dev requis) |
| **User-friendly** | 🟡 Passable pour techniques |
| **Recommandation** | Option viable pour distribution confidentielle |

---

*Analyse Version : 1.0*
