# PreciousTracker 💍

**PreciousTracker** est votre compagnon de poignet pour un suivi simple, serein et précis de la contraception thermique masculine par anneau.

Pensée pour s'intégrer naturellement dans votre quotidien, l'application vous aide à suivre facilement le port de votre dispositif au jour le jour, sans friction ni prise de tête.

Pour en savoir plus sur le projet, la démarche et les aspects pratiques, vous pouvez consulter la [ressource dédiée sur Notion](https://samflam.notion.site/Otoko-Contraception-Autonome-93fd30b3034d465096fc939959ce01d8).

---

## 📌 Statut du Projet

**Version actuelle :** `0.3.0` (Bêta / Pre-release)  
L'application est fonctionnelle, testée et déployable sur montre physique Wear OS (Samsung Galaxy Watch, Pixel Watch, TicWatch, etc.).

---

## ✨ Ce que l'application fait pour vous

* **À portée de main** : Lancez ou mettez en pause votre suivi directement depuis une tuile sur votre écran d'accueil, ou gardez un œil sur votre temps de port grâce aux complications intégrées à votre cadran préféré.
* **Suivi personnalisé** : Fixez vos objectifs quotidiens et recevez des notifications douces pour vous guider, tout en restant alerté si le dispositif reste retiré trop longtemps.
* **Toujours lisible** : Une interface fluide et soignée qui s'adapte automatiquement aux couleurs de votre montre et offre un confort de lecture instantané, même en un coup d'œil rapide.
* **Vos données vous appartiennent** : Retrouvez votre historique jour par jour et exportez vos données facilement au format CSV si vous souhaitez les analyser de votre côté.

---

## 🚀 Pour commencer

### Prérequis

* Android Studio (version récente)
* Une montre connectée Wear OS 4+ (Android 14+) ou un émulateur Wear OS

### Installation rapide

1. Clonez le dépôt :
```bash
git clone https://github.com/Diabb/PreciousTracker.git
```

2. Ouvrez le dossier dans Android Studio.
3. Laissez Gradle synchroniser les fichiers, puis lancez l'application sur votre montre ou émulateur :
```bash
./gradlew :app:assembleDebug
```

### Qualité du code & Tests
```bash
./gradlew ktlintCheck       # Vérification du style Kotlin
./gradlew detekt            # Analyse statique de qualité
./gradlew testDebugUnitTest # Suite complète de tests unitaires (33 tests)
```

---

## 📜 Licence

Ce projet est sous licence **MIT**. Pour plus de détails, consultez le fichier [LICENSE](LICENSE).

Développé avec ❤️ par **Diabb**.
