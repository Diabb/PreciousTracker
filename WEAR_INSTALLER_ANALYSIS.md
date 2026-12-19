# Wear Installer — Installation APK sur Wear OS sans Computer

> Analyse des applications de type "Wear Installer" pour installer des apps Wear OS depuis un téléphone Android.
> **Correction PR #48** : ports d'appairage et de connexion distincts (Android 11+), 5555 = ADB TCP réseau (non USB), formulations version-dépendantes.

---

## Principe de fonctionnement

Ces apps exploitent **ADB over WiFi** (adb sans fil), une fonctionnalité Wear OS qui permet de communiquer avec la montre via le réseau WiFi en utilisant le protocole ADB.

```
┌─────────────────────────────────────────────────────┐
│              Wear Installer Flow                    │
├─────────────────────────────────────────────────────┤
│                                                     │
│  📱 Téléphone (app Wear Installer)                  │
│         │                                           │
│         │ 1. Appairage ADB sans fil                 │
│         │    (IP + port dynamique + code)           │
│         │                                           │
│         ▼                                           │
│  ┌─────────────────┐                                │
│  │  ADB sans fil   │◀────── Network ───⌚ Montre     │
│  │  (port dynamique)│    (WiFi Local)   (Wear OS)   │
│  └─────────────────┘                                │
│         │                                           │
│         │ 2. Envoie commande ADB                   │
│         │    "adb install app.apk"                  │
│         │                                           │
│         ▼                                           │
│  ⌚ Montre installe l'app ✅                          │
│                                                     │
└─────────────────────────────────────────────────────┘
```

---

## Applications Wear Installer

> **Note** : Il existe plusieurs apps open source de ce type. Voici des exemples de catégories :
>
> | Type | Description |
> |------|-------------|
> | **Wear Installer** | App android qui pousse des APK via ADB sans fil (exemple concret : « Wear Installer » de Malcolm Bryant, site freepoc.org) |
> | **ADB Watch tools** | Outils en ligne de commande ou GUI pour ADB sans fil |
> | **Apps similaires** | Recherchez "Wear OS installer" ou "ADB wear" sur F-Droid ou GitHub |
>
> **Recommandation** : Vérifier la maintenance et la sécurité de l'app choisie avant utilisation.

---

## Prérequis sur la montre

Pour que Wear Installer fonctionne, la montre doit avoir :

```
1. Mode développeur activé
   └── Paramètres → À propos → Appuyer 7x sur "Version du build"

2. ADB sans fil activé (Wireless debugging)
   └── Paramètres → Système → Options pour les développeurs
   └── Activer "Débogage ADB sans fil"
   └── Noter : IP + port d'appairage + port de connexion (deux ports distincts sur Android 11+) + Code d'appairage

3. Connexion WiFi active
   └── La montre et le téléphone doivent être sur le même réseau WiFi
```

---

## Processus d'installation détaillé

### Étape 1 : Configuration montre

```
Sur la montre Wear OS :

1. Activer mode développeur
   → Paramètres → À propos → Tap 7x "Version du build"

2. Activer ADB sans fil
   → Paramètres → Système → Options pour les développeurs
   → Activer "Débogage ADB sans fil" (Wireless debugging)

3. Noter les informations affichées
   → Adresse : IP + port d'appairage (ex: 192.168.1.50:37573)
   → Adresse : IP + port de connexion (ex: 192.168.1.50:39811) — distinct du port d'appairage sur Android 11+
   → Code d'appairage : XXXXXX (6 chiffres)
   Attention : les ports sont DYNAMIQUES et changent à chaque activation
   Le code d'appairage et les ports dynamiques dépendent de la version de Wear OS de l'appareil
   (modèle « wireless debugging » Android 11+ ou ancien modèle « Debug over Wi-Fi » ADB TCP, souvent port 5555)
```

### Étape 2 : Appairage ADB sans fil

```
Sur le téléphone (via Wear Installer ou adb) :

Option A — Via Wear Installer (GUI) :
1. Ouvrir Wear Installer
2. Saisir l'adresse IP + port d'appairage de la montre
3. Saisir le code d'appairage affiché sur la montre
4. Cliquer "Appairer"

Option B — Via ligne de commande adb (modèle Android 11+) :
1. adb pair IP:PORT_APPAIRAGE   (port d'appairage affiché sur la montre)
2. Entrer le code d'appairage quand demandé
3. adb connect IP:PORT_CONNEXION  (port de connexion affiché sur la montre, distinct du port d'appairage)
```

### Étape 3 : Installation

```
Sur le téléphone :

1. Ouvrir Wear Installer
2. Sélectionner la montre appairée
3. Sélectionner le fichier APK
4. Cliquer "Installer"
5. ✅ Installation en cours...
```

### Étape 4 : Résultat

```
┌─────────────────┐
│  Sur la montre  │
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
| **Pas de computer** | Tout se fait depuis le téléphone |
| **Gratuit** | Apps open source disponibles |
| **Pas de Play Store** | Indépendant de Google Play pour la distribution |
| **Pas de Samsung Store** | Fonctionne sur toutes marques |
| **WiFi seulement** | Pas besoin de USB |
| **Relative user-friendly** | Plus simple qu'ADB classique avec computer |

### Inconvénients ⚠️

| Inconvénient | Description |
|--------------|-------------|
| **Mode développeur requis** | Configuration technique nécessaire |
| **WiFi obligatoire** | Téléphone et montre sur même réseau |
| **ADB activé + appairage** | Sécurité réduite pendant l'usage |
| **Port dynamique** | Doit noter IP:PORT à chaque activation |
| **Code d'appairage requis** | Étape supplémentaire sur Wear OS 3+ |
| **Pas de mise à jour auto** | User doit refaire l'installation |
| **Dépendance tierce** | Nécessite une app Wear Installer maintenue |

---

## Comparison avec autres méthodes

| Critère | Play Store | ADB Computer | **Wear Installer** |
|---------|-----------|--------------|-------------------|
| **Coût** | 25$ | 0$ | **0$** |
| **Nécessite computer** | Non | Oui | Non |
| **Facilité** | Très facile | Difficile | Moyenne |
| **Steps user** | 1 tap | Complexe | 5-7 étapes |
| **Mode dev requis** | Non | Oui | Oui |
| **WiFi requis** | Non | Si WiFi ADB | Oui |
| **Code appairage** | Non | Non (confirmation empreinte RSA USB) | Oui sur le modèle « wireless debugging » Android 11+ (version-dépendant) |
| **Port** | N/A | Aucun (USB) ; 5555 = ADB TCP réseau (ancien modèle Wi-Fi) | Dynamique ; ports d'appairage et de connexion distincts sur Android 11+ |
| **Mise à jour auto** | Oui | Non | Non |
| **Pas de Google** | Non | Oui | Oui |

---

## Limitations techniques

| Limitation | Impact |
|------------|--------|
| **ADB sans fil nécessaire** | Doit être activé manuellement sur montre |
| **Même réseau WiFi** | Téléphone et montre doivent être connecté au même WiFi |
| **Port dynamique** | Change à chaque activation, doit être noté à nouveau |
| **Code d'appairage** | Obligatoire sur le modèle « wireless debugging » Android 11+ (version-dépendant), change à chaque appairage |
| **Sécurité** | ADB activé = surface d'attaque accrue, désactiver après usage |
| **Pas de Play Protect** | Pas de scan sécurité Google |
| **Compatibilité** | Certaines montres peuvent avoir restrictions |
| **Maintenance tierce** | Dépend de apps open source potentiellement non maintenues |

---

## Expérience Utilisateur type

```
Utilisateur veut installer PreciousTracker sur sa montre
         │
         ▼
┌─────────────────────┐
│  Sur la montre      │
│  1. Activer mode dev│
│  2. Activer ADB sans fil│
│  3. Noter IP:PORT   │
│  4. Noter code      │
│     appairage       │
└─────────────────────┘
         │
         ▼
┌─────────────────────┐
│  Sur le téléphone   │
│  1. Installer APK   │
│     companion       │
│     (direct)        │
│  2. Installer Wear  │
│     Installer       │
│  3. Appairer montre │
│     (IP + code)     │
│  4. Sélectionner    │
│     APK watch       │
│  5. Installer       │
└─────────────────────┘
         │
         ▼
┌─────────────────────┐
│  Sur la montre      │
│  ✅ App installée !  │
│  6. Désactiver ADB  │
│     sans fil        │
└─────────────────────┘

Temps total : ~10-15 minutes (première fois)
Temps ultérieur : ~5-7 minutes
```

---

## Note sur la signature des APKs

> **CRITIQUE pour Data Layer** : Si vous utilisez Wear OS Data Layer API entre la montre et le téléphone, les deux APKs doivent :
>
> 1. Avoir le **même package name** (= `applicationId` Gradle)
> 2. Être signés avec la **même clé de signature** (keystore)
>
> Sans cela, DataClient et MessageClient ne communiqueront pas entre les deux appareils.
> Voir la matrice complète des variantes (debug/debug, release/release ; staging exclu avec un companion release)
> dans [COMPANION_APP_INSTRUCTIONS.md](./COMPANION_APP_INSTRUCTIONS.md) §2.
> Rappel : les builds `debug` et `staging` de la montre portent le suffixe `.debug` et `staging` est signé clé debug.

---

## Récapitulatif

| Aspect | Détail |
|--------|--------|
| **Faisabilité** | ✅ Possible avec apps tierces |
| **Coût** | Gratuit |
| **Complexité** | 🟡 Moyenne (mode dev + appairage requis) |
| **User-friendly** | 🟡 Passable pour utilisateurs techniques |
| **Recommandation** | Option viable pour distribution confidentielle, avec guide détaillé |
| **Signature** | Même applicationId + même clé requis pour Data Layer |

---

*Analyse Version : 3.0 (corrections PR #48 : ports ADB sans fil distincts, 5555 = TCP réseau non USB, formulations version-dépendantes)*
