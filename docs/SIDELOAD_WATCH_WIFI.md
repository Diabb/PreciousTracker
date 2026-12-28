# Installer l'application montre via ADB WiFi

Ce guide explique comment installer l'APK Wear OS de PreciousTracker sur une montre **sans câble USB**, via le débogage sans fil (ADB over WiFi), depuis un ordinateur sur le même réseau WiFi que la montre.

Deux scripts sont fournis pour automatiser les commandes :

- Windows : `scripts/install-watch-wifi.ps1` (PowerShell)
- Linux / macOS / Git Bash : `scripts/install-watch-wifi.sh`

> **Pourquoi pas directement depuis l'application téléphone ?** L'app compagnon n'a **aucune permission `INTERNET`** (invariant de confidentialité du projet) : elle ne peut donc pas ouvrir de socket réseau et ne peut pas piloter ADB elle-même. L'installation se fait depuis un ordinateur, l'app téléphone peut au mieux afficher ce guide.

---

## 1. Prérequis

- Un ordinateur avec **adb** (Android platform-tools) installé :
  - Windows : le SDK Android d'Android Studio (`%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`) est détecté automatiquement par le script, ou ajoutez `platform-tools` au `PATH`.
  - Linux/macOS : `adb` dans le `PATH`, ou variable `ANDROID_HOME` définie.
- L'**APK Wear OS** à installer : l'asset `PreciousTracker-wear-vX.Y.Z.apk` d'une [release GitHub](https://github.com/Diabb/PreciousTracker/releases).
- **L'ordinateur et la montre sur le même réseau WiFi** (attention aux box avec « isolation client / AP isolation » activée, fréquente sur les réseaux invités).
- La montre **chargée et portée** (le WiFi de la montre se coupe souvent en économie de batterie ou montre posée).

## 2. Préparer la montre (une seule fois)

Les libellés varient selon la version de Wear OS et le constructeur :

1. Ouvrir les **options développeur** :
   - Wear OS générique : *Paramètres → Système → À propos →* tapoter 7 fois sur **Numéro de build**.
   - Samsung Galaxy Watch : *Paramètres → À propos de la montre → Informations logiciel →* tapoter 7 fois sur la **version**.
2. Dans **Options développeur**, activer **Débogage ADB**, puis **Débogage sans fil** (Wireless debugging).
3. Appuyer sur **Associer un nouvel appareil** (Pair new device) : la montre affiche une **adresse IP:port d'appairage** et un **code à 6 chiffres**. Laisser cet écran ouvert.

> Le port d'appairage et le port de connexion sont **différents**. Le port de connexion figure sur l'écran principal « Débogage sans fil » et **change après chaque redémarrage** de la montre.

## 3. Installer avec le script

### Windows (PowerShell)

Premier appairage :

```powershell
.\scripts\install-watch-wifi.ps1 -ApkPath .\PreciousTracker-wear-v2.6.1.apk -Pair
```

Le script demande l'IP de la montre, le port et le code d'appairage affichés à l'écran, puis le port de connexion. Ensuite :

```powershell
.\scripts\install-watch-wifi.ps1 -ApkPath .\PreciousTracker-wear-v2.6.1.apk -WatchIp 192.168.1.42 -Port 35817
```

### Linux / macOS / Git Bash

```bash
# Premier appairage
./scripts/install-watch-wifi.sh -a ./PreciousTracker-wear-v2.6.1.apk --pair

# Ensuite
./scripts/install-watch-wifi.sh -a ./PreciousTracker-wear-v2.6.1.apk -i 192.168.1.42 -p 35817
```

Le script enchaîne : `adb pair` (si `--pair`) → `adb connect` → vérification du device → `adb install -r` (remplace l'app **en conservant les données**) → vérification que le package `com.diabb.precioustracker` est bien listé.

## 4. Équivalent manuel (sans script)

```bash
adb pair 192.168.1.42:44321 123456        # IP:port + code de l'écran d'appairage
adb connect 192.168.1.42:35817            # IP:port de connexion (écran Débogage sans fil)
adb devices                               # vérifier que la montre est en état "device"
adb -s 192.168.1.42:35817 install -r PreciousTracker-wear-v2.6.1.apk
```

Sur la montre, **accepter la popup d'autorisation** « Always allow from this computer » si elle apparaît.

## 5. Dépannage

| Symptôme | Cause probable | Solution |
|---|---|---|
| `adb connect` échoue / timeout | Isolation client du WiFi, ou montre et PC sur des réseaux différents | Désactiver l'isolation AP, utiliser le WiFi principal, vérifier l'IP de la montre |
| `device unauthorized` | Popup RSA non acceptée sur la montre | Regarder l'écran de la montre et accepter |
| `offline` dans `adb devices` | Port de connexion périmé (redémarrage de la montre) | Relever le nouveau port sur l'écran « Débogage sans fil » et reconnecter |
| `adb pair` refusé | Code expiré ou port d'appairage incorrect | Relancer « Associer un nouvel appareil » pour un nouveau code |
| Installation réussie mais app absente | Mauvais APK (téléphone au lieu de montre) | Utiliser l'asset `*-wear-*` de la release |
| Commandes adb inexplicables | Demon adb dans un état incohérent | `adb kill-server` puis réessayer |

## 6. Sécurité

- Le débogage sans fil est un **accès administrateur** à la montre : **désactivez-le** (*Options développeur → Débogage sans fil → off*) une fois l'installation terminée, surtout sur un réseau non fiable.
- N'appairez la montre qu'avec vos propres ordinateurs, sur des réseaux de confiance.
- `install -r` **conserve les données** de l'app. Une **désinstallation** (`adb uninstall`) les **efface** — penser à exporter un JSON depuis *Réglages > Sauvegarde* avant toute désinstallation.

## 7. Remarques liées aux variantes de build

- Les builds `debug`/`staging` portent le suffixe `.debug` (`com.diabb.precioustracker.debug`) : ils **cohabitent** avec la version release sans écraser ses données. Pratique pour tester une nouvelle version avant de migrer.
- **Ne jamais installer un build `staging` en distribution publique** (signé avec la clé debug — voir `CONTRIBUTING.md`).
- À terme, la publication sur le Play Store (même `applicationId` pour les APK téléphone et montre) permettrait l'installation **automatique** de l'app montre sur la montre appairée, sans ADB — piste produit à part entière.

## 8. Mises à jour suivantes sans PC (téléphone → montre, hors-ligne)

Une fois la première installation effectuée avec `install-watch-wifi.sh` ou `install-watch-wifi.ps1`, les scripts tentent d'autoriser automatiquement `REQUEST_INSTALL_PACKAGES` via `adb shell appops set <package> REQUEST_INSTALL_PACKAGES allow` (utile notamment sur Samsung One UI Watch où le réglage graphique peut être masqué).

Pour mettre à jour la montre ensuite **sans PC et sans Wi-Fi ADB** :
1. Téléchargez le nouvel APK Wear (`PreciousTracker-wear-vX.Y.Z.apk`) sur le téléphone.
2. Ouvrez *Réglages → Mise à jour montre (hors-ligne)* sur l'application téléphone (ou partagez l'APK directement vers PreciousTracker depuis Fichiers / Téléchargements via `ACTION_SEND`).
3. L'application vérifie en local le nom de package, la signature SHA-256 et le `versionCode` par rapport à la montre connectée en Bluetooth (`isNearby == true`), puis transfère l'APK par flux borné (`<= 32 Mo`).
4. Sur la montre, ouvrez la notification *« Mise à jour prête »* et confirmez l'installation (`PackageInstaller`). Le fichier temporaire est nettoyé automatiquement après la mise à jour.

