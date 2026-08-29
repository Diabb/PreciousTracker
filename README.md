# PreciousTracker 💍

**PreciousTracker** est une application Wear OS de haute précision conçue pour le suivi quotidien du port de dispositifs de santé ou de bien-être (votre "Précieux"). Optimisée pour **Wear OS 6 (Android 15)** et prête pour **Wear OS 7**, elle adopte les standards **Material You** et **Material 3 Expressive** pour une expérience utilisateur unique et personnalisée.

## ✨ Fonctionnalités Premium

- **Style Material You** : Les couleurs de l'application s'adaptent automatiquement à celles de votre cadran (Wear OS 4+).
- **Design Expressif** : Typographies audacieuses et contrastes optimisés pour une lecture instantanée.
- **Dashboard "Hero Time"** : Une interface centrale avec animations fluides pour visualiser votre progression en un coup d'œil.
- **Historique Détaillé** : Consultez vos sessions passées jour par jour avec un défilement optimisé pour la couronne rotative.
- **Système de Buts** : Définissez votre objectif quotidien en heures et recevez des notifications dès qu'il est atteint.
- **Rappels de Pause** : L'application vous alerte si votre dispositif reste retiré trop longtemps.
- **Intégration Wear OS Complète** :
  - **Tile (Tuile)** : Lancez ou mettez en pause votre suivi directement depuis le carrousel de votre montre.
  - **Complication** : Affichez votre temps de port sur n'importe quel cadran compatible.
- **Export CSV** : Exportez vos données de suivi pour une analyse externe.

## 🛠️ Architecture Technique

L'application est construite selon les standards les plus récents du développement Android :

- **Language** : Kotlin 2.2.10
- **UI** : Jetpack Compose avec Wear Material 3.
- **Injection de Dépendances** : Dagger Hilt 2.60.1.
- **Base de données** : Room avec gestion du "bug de minuit" (découpage automatique des sessions).
- **Réactivité** : StateFlow et Flow pour une synchronisation temps réel entre l'App, la Tuile et la Complication.
- **Tâches de fond** : WorkManager avec un `MaintenanceWorker` unifié pour minimiser la consommation de batterie.

## 🔋 Optimisations Batterie & Performance

PreciousTracker a été conçu pour ne jamais drainer votre montre :
- **Background Maintenance** : Utilisation de `OneTimeWorkRequest` avec délais précis plutôt que du polling constant.
- **OLED Black Optimization** : Utilisation du noir pur (`#000000`) pour réduire la consommation d'énergie des écrans AMOLED.
- **Progress Cache** : Mise en cache mémoire de la progression pour supprimer les requêtes DB répétitives.

## 🚀 Installation & Build

### Prérequis
- Android Studio Ladybug (ou version plus récente).
- SDK Android 37 (Wear OS 5).

### Build
1. Clonez le dépôt : `git clone https://github.com/Diabb/PreciousTracker.git`
2. Ouvrez le projet dans Android Studio.
3. Synchronisez Gradle.
4. Déployez sur un émulateur Wear OS ou une montre connectée.

## 📜 Licence

Ce projet est sous licence **MIT**. Voir le fichier [LICENSE](LICENSE) pour plus de détails.

Développé avec ❤️ par **Diabb**. 

---
> [!TIP]
> PreciousTracker est la preuve qu'une application Wear OS peut être à la fois puissante, réactive et respectueuse de l'autonomie matérielle.
