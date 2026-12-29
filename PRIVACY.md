# Politique de Confidentialité — PreciousTracker

*Dernière mise à jour : 25 décembre 2026*

## 1. Principe fondamental : montre 100 % hors-ligne
**PreciousTracker** fonctionne exclusivement en local sur votre montre Wear OS (100 % autonome) et, si vous choisissez de l'installer, avec son application compagnon Android optionnelle.
L'application montre (`:wear`) ne demande **aucune permission d'accès à Internet** (`android.permission.INTERNET` est absente de son manifeste). Sur l'application téléphone (`:phone`), la permission `INTERNET` est utilisée **uniquement sur action volontaire de l'utilisateur** pour vérifier et télécharger les mises à jour officielles depuis GitHub Releases en HTTPS. Aucune des deux applications n'intègre de service tiers d'analyse, de publicité, de télémétrie ou de rapport de crash distant.

## 2. Données enregistrées localement
Toutes les données saisies (horaires et durées de port, objectifs, préférences de rappels et résultats de spermogrammes dont jours d'abstinence et notes) sont stockées uniquement sur la mémoire interne protégée de votre montre :
- Base de données locale SQLite (`Room`) et préférences locales (`DataStore`).
- La sauvegarde automatique vers le cloud est explicitement désactivée (`android:allowBackup="false"` et `data_extraction_rules.xml`).
- Les notifications de rappel utilisent la visibilité privée (`VISIBILITY_PRIVATE`) afin de masquer leur contenu détaillé lorsque l'écran de la montre est verrouillé.

## 3. Application compagnon Android optionnelle
- **Strictement optionnelle :** L'application téléphone (`:phone`) n'est pas requise ; la montre reste 100 % autonome sans elle.
- **Synchronisation locale uniquement :** Les échanges entre la montre et le téléphone appairé reposent sur **Wear OS Data Layer** (`com.google.android.gms:play-services-wearable`) en liaison directe de proximité (`node.isNearby == true`, Bluetooth / Wi-Fi local entre appareils appairés via le compte Google).
- **Zéro cloud applicatif / zéro `DataClient` :** L'API `DataClient` (qui sauvegarde automatiquement les données dans le cloud Google) est explicitement exclue. Aucune donnée personnelle ni médicale ne quitte l'appareil : le seul trafic réseau sortant sur `:phone` est déclenché manuellement par le bouton *Releases GitHub* (requête HTTPS en lecture seule vers `api.github.com` / `github.com`).
- **Mode téléphone seul optionnel, rappels locaux & cache protégé :** Que l'application téléphone soit utilisée seule (sans montre) ou en mode compagnon, les données (`companion_state_v1.json`) et préférences de mode restent exclusivement dans son stockage interne protégé, avec sauvegarde cloud OS désactivée (`android:allowBackup="false"`, `android:fullBackupContent="@xml/backup_rules"` et `data_extraction_rules.xml`). Des rappels locaux ponctuels (`AlarmManager`, `VISIBILITY_PRIVATE`) peuvent être activés avec la permission `POST_NOTIFICATIONS` en mode autonome **et** en mode compagnon.
- **Exports volontaires sur téléphone :** Lorsque vous exportez un fichier JSON via le sélecteur de fichiers système Android (SAF), le fichier non chiffré est enregistré uniquement à l'emplacement que vous choisissez.

## 4. Exportation et suppression de vos données
- **Export volontaire :** Lorsque vous déclenchez manuellement un export JSON depuis *Réglages > Sauvegarde*, un fichier non chiffré est créé localement sur la montre dans `Documents/PreciousTracker/` ainsi que dans le dossier privé de l'application (`Android/data/com.diabb.precioustracker/files/exports/`), avec conservation limitée aux 5 exports les plus récents.
- **Suppression complète :** Depuis *Réglages > Sauvegarde > Tout supprimer*, vous pouvez effacer instantanément et définitivement l'intégralité de vos sessions et résultats médicaux, ainsi que purger l'ensemble des fichiers d'export présents sur la montre en cochant *« Supprimer aussi les exports »*.

## 5. Partage de données
**Aucune donnée personnelle ou médicale n'est collectée, vendue ou transmise au développeur ou à des serveurs tiers.** Vos données restent sur votre montre et, si vous installez l'application compagnon optionnelle, ne sont synchronisées qu'en local (Bluetooth / Wi-Fi de proximité) avec votre téléphone Android appairé.
