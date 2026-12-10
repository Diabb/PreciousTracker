# Politique de Confidentialité — PreciousTracker

*Dernière mise à jour : 10 décembre 2026*

## 1. Principe fondamental : 100 % hors-ligne
**PreciousTracker** fonctionne exclusivement en local sur votre montre Wear OS.
L'application ne demande **aucune permission d'accès à Internet** (`android.permission.INTERNET` est absente du manifeste) et n'intègre aucun service tiers d'analyse, de publicité, de télémétrie ou de rapport de crash distant.

## 2. Données enregistrées localement
Toutes les données saisies (horaires et durées de port, objectifs, préférences de rappels et résultats de spermogrammes dont jours d'abstinence et notes) sont stockées uniquement sur la mémoire interne protégée de votre montre :
- Base de données locale SQLite (`Room`) et préférences locales (`DataStore`).
- La sauvegarde automatique vers le cloud est explicitement désactivée (`android:allowBackup="false"`).
- Toutes les notifications (port en cours et rappels) utilisent la visibilité privée (`VISIBILITY_PRIVATE`) afin de masquer leur contenu détaillé lorsque l'écran de la montre est verrouillé.

## 3. Exportation et suppression de vos données
- **Export volontaire :** Lorsque vous déclenchez manuellement un export JSON depuis *Réglages > Sauvegarde*, un fichier non chiffré est créé localement sur la montre dans `Documents/PreciousTracker/` ainsi que dans le dossier privé de l'application (`Android/data/com.diabb.precioustracker/files/exports/`), avec conservation limitée aux 5 exports les plus récents.
- **Suppression complète :** Depuis *Réglages > Sauvegarde > Tout supprimer*, vous pouvez effacer instantanément et définitivement l'intégralité de vos sessions et résultats médicaux, ainsi que purger l'ensemble des fichiers d'export présents sur la montre en cochant *« Supprimer aussi les exports »*.

## 4. Partage de données
**Aucune donnée personnelle ou médicale n'est collectée, transmise, vendue ou partagée** avec le développeur ou avec des tiers.
