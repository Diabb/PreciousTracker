# Plan d'Implémentation — Application Companion PreciousTracker

> Plan détaillé pour le développement de l'application companion Android optionnelle pour PreciousTracker.
> Basé sur les décisions validées : Data Layer API, companion optionnelle, distribution Wear Installer.
> **Correction review Gemini** : keystore avancé, export/import JSON ajouté, phases harmonisées.

---

## Vue d'ensemble

```
┌─────────────────────────────────────────────────────────────┐
│              Plan d'Implémentation                          │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│  Phase 1 : Prérequis & Modifications Watch                 │
│  Phase 2 : Projet Companion (fondations + signature)       │
│  Phase 3 : Communication Data Layer                         │
│  Phase 4 : Features Lecture                                 │
│  Phase 5 : Features Écriture + Export/Import JSON           │
│  Phase 6 : Tests & Validation                               │
│  Phase 7 : Documentation & Distribution                     │
│                                                             │
└─────────────────────────────────────────────────────────────┘
```

**Estimation totale** : 12-14 semaines (1 développeur temps plein)

---

## Phase 1 : Prérequis & Modifications App Watch (Semaine 1-2)

> **Objectif** : Préparer la signature et ajouter le support Data Layer de manière optionnelle et non-intrusive.
> **Principe** : L'app Watch doit fonctionner identiquement avec ou sans companion.

### Tâches

| # | Tâche | Fichiers | Estimation |
|---|-------|----------|------------|
| 1.1 | Générer/préparer keystore de signature | keystore fichier | 0.5j |
| 1.2 | Configurer signature release dans Gradle | `app/build.gradle.kts` | 0.5j |
| 1.3 | Ajouter dépendance Play Services Wearable | `app/build.gradle.kts` + `libs.versions.toml` | 0.5j |
| 1.4 | Créer package `core/datalayer/` | nouveau dossier | 0.5j |
| 1.5 | Implémenter interface `CompanionSync` + no-op | `CompanionSync.kt`, `NoOpCompanionSync.kt` | 1j |
| 1.6 | Implémenter `DataLayerCompanionSync` | `DataLayerCompanionSync.kt` | 2j |
| 1.7 | Implémenter `PreciousWearableListenerService` | `PreciousWearableListenerService.kt` | 2j |
| 1.8 | Créer modèles `WatchCommand`, `WatchResponse` | `models/` | 1j |
| 1.9 | Module Hilt avec binding no-op par défaut | `CompanionSyncModule.kt` | 1j |
| 1.10 | Intégrer dans `TrackingController` (interface, jamais nullable) | `TrackingController.kt` | 1j |
| 1.11 | Déclarer service dans AndroidManifest | `AndroidManifest.xml` | 0.5j |
| 1.12 | Tests unitaires Data Layer | `test/core/datalayer/` | 2j |
| 1.13 | Tests de dégradation (sans companion) | tests | 1j |

### Livrables Phase 1

- [ ] Keystore de signature préparé et configuré
- [ ] App Watch modifiée avec support Data Layer optionnel (interface + no-op Hilt)
- [ ] `WearableListenerService` déclaré dans Manifest
- [ ] Tests passent (avec et sans companion)
- [ ] Aucune régression sur functionality existante
- [ ] `standalone = true` préservé
- [ ] Package `core/datalayer/` créé (architecture homogène)

### Critères de succès

```kotlin
// Test de dégradation : l'app fonctionne sans Data Layer
@Test
fun appWorksWithoutDataLayer() {
    // Simuler Data Layer indisponible
    // Vérifier que les opérations utilisateur fonctionnent
    trackingController.startSession() // Doit réussir (companionSync est no-op)
    trackingController.pauseSession() // Doit réussir
}
```

---

## Phase 2 : Projet Companion — Fondations & Signature (Semaine 3-4)

> **Objectif** : Créer le projet Android companion avec architecture de base ET signature identique à la watch.
> **Critique** : Même applicationId + même keystore que la watch pour Data Layer.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 2.1 | Créer projet Android companion | Nouveau module ou repo séparé | 1j |
| 2.2 | Configurer applicationId IDENTIQUE à la watch | `build.gradle.kts` | 0.5j |
| 2.3 | Configurer signature avec MÊME keystore que watch | `build.gradle.kts` | 0.5j |
| 2.4 | Setup Gradle & versions (alignées avec watch) | `libs.versions.toml` | 0.5j |
| 2.5 | Configurer Hilt avec binding no-op | Module di | 1j |
| 2.6 | Configurer Room | Base de données locale | 1.5j |
| 2.7 | Configurer Navigation 3 (même que watch) | Navigation 3 | 1j |
| 2.8 | Configurer Compose | Theme Material 3 | 1j |
| 2.9 | Créer structure packages (core/datalayer/) | core/, feature/, etc. | 0.5j |
| 2.10 | Écran de statut connexion | UI basique | 1j |
| 2.11 | Builder APK companion signé | Vérification signature | 0.5j |

### Structure du projet créé

```
PreciousTracker-Companion/
├── app/
│   ├── src/main/java/com/diabb/precioustracker/companion/
│   │   ├── core/
│   │   │   ├── data/          # Room DB
│   │   │   │   └── CommandQueue.kt
│   │   │   ├── domain/        # Modèles métier
│   │   │   ├── datalayer/     # Data Layer wrappers + ListenerService
│   │   │   └── di/            # Hilt modules (binding no-op)
│   │   ├── feature/           # Écrans UI
│   │   ├── navigation/
│   │   └── MainActivity.kt
│   └── build.gradle.kts       # applicationId identique + même signature
├── gradle/libs.versions.toml
└── build.gradle.kts
```

### Configuration Gradle critique

```kotlin
// build.gradle.kts (companion app)
android {
    defaultConfig {
        applicationId = "com.diabb.precioustracker"  // IDENTIQUE à la watch
        namespace = "com.diabb.precioustracker.companion"  // Peut différer
    }
    signingConfigs {
        create("release") {
            // MÊME keystore que la watch
            storeFile = file(System.getenv("KEYSTORE_PATH"))
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
        }
    }
}
```

### Livrables Phase 2

- [ ] Projet Android companion compilable
- [ ] `applicationId` IDENTIQUE à la watch configuré
- [ ] Signature avec MÊME keystore configurée
- [ ] Architecture de base en place (Hilt no-op, Room, Navigation 3)
- [ ] APK companion signé prêt pour tests Data Layer
- [ ] Versions alignées avec app Watch

---

## Phase 3 : Communication Data Layer (Semaine 5-6)

> **Objectif** : Implémenter la communication bidirectionnelle via Data Layer API.
> **Prérequis** : APKs signés avec même applicationId + même clé (Phase 1-2).

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 3.1 | `DataLayerRepository` (téléphone) | Wrapper Data Layer côté téléphone | 2j |
| 3.2 | `PreciousWearableListenerService` (téléphone) | Service Manifest côté téléphone | 1.5j |
| 3.3 | Découverte devices (NodeClient) | Trouver montre connectée | 1j |
| 3.4 | Envoi commandes → montre | MessageClient sendMessage | 1.5j |
| 3.5 | Réception réponses ← montre | Gestion responses via ListenerService | 1.5j |
| 3.6 | Sync données → téléphone (paths uniques) | DataClient avec `/precious/session/{id}` | 1.5j |
| 3.7 | Tests communication sur vrais appareils | Watch + téléphone physiques | 2j |
| 3.8 | Tests d'intégration | Tests integration | 2j |

### Protocole de messages implémenté

```kotlin
// Commandes téléphone → montre (MessageClient)
/precious/command          → WatchCommand (ADD_SESSION, etc.)
/precious/full_sync        → REQUEST_FULL_SYNC

// Réponses montre → téléphone (MessageClient)
/precious/response         → WatchResponse (SUCCESS, ERROR, etc.)

// Données montre → téléphone (DataClient — paths UNIQUES)
/precious/session/{sessionId}   → DataMap session individuelle
/precious/sperm_test/{testId}   → DataMap sperm test individuelle
/precious/settings              → DataMap settings (path unique)
```

### Livrables Phase 3

- [ ] Communication bidirectionnelle fonctionnelle sur vrais appareils
- [ ] Découverte de la montre connectée
- [ ] Envoi/réception commandes et réponses via WearableListenerService
- [ ] Sync données basique avec paths uniques (pas d'écrasement)
- [ ] Tests d'intégration passent
- [ ] Vérification que même applicationId + signature permet la communication

---

## Phase 4 : Features Lecture (Semaine 7-8)

> **Objectif** : Développer les écrans de consultation riche sur téléphone.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 4.1 | Dashboard | Anneau progression, streak, objectif jour | 2j |
| 4.2 | Historique — liste | Liste sessions avec filtres | 1.5j |
| 4.3 | Historique — calendrier | Vue calendrier mensuel | 2j |
| 4.4 | Historique — graphiques | Chart 7/30/90 jours | 2j |
| 4.5 | Détail session | Vue détaillée d'une session | 1j |
| 4.6 | Écran médical — liste | Liste spermogrammes | 1.5j |
| 4.7 | Écran médical — courbe | Graphique évolution concentrations | 1.5j |
| 4.8 | Écran médical — détail | Vue détail + prochaine échéance | 1j |
| 4.9 | Sync au démarrage | Sync complète à l'ouverture | 1j |
| 4.10 | Tests UI | Tests Compose | 2j |

### Livrables Phase 4

- [ ] Dashboard fonctionnel avec données sync
- [ ] Historique avec calendrier et graphiques
- [ ] Écran médical avec courbe et échéances
- [ ] Sync automatique au démarrage
- [ ] Tests UI passent

---

## Phase 5 : Features Écriture + Export/Import JSON (Semaine 9-10)

> **Objectif** : Permettre l'édition de données depuis le téléphone (via Data Layer) ET l'export/import JSON via ChannelClient.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 5.1 | Ajouter Session — UI | Formulaire date/heure | 2j |
| 5.2 | Ajouter Session — validation | Vérifications côté téléphone | 1j |
| 5.3 | Ajouter Session — envoi | Envoi commande via Data Layer | 1.5j |
| 5.4 | Retirer Temps — UI | Sélecteur plage horaire | 2j |
| 5.5 | Retirer Temps — envoi | Envoi commande via Data Layer | 1.5j |
| 5.6 | Ajouter Spermogramme — UI | Formulaire médical | 2j |
| 5.7 | Ajouter Spermogramme — envoi | Envoi commande via Data Layer | 1.5j |
| 5.8 | Export JSON via ChannelClient | Transfert gros fichiers montre → téléphone | 2j |
| 5.9 | Import JSON via ChannelClient | Transfert gros fichiers téléphone → montre | 2j |
| 5.10 | Command Queue | File d'attente si montre absente | 2j |
| 5.11 | Gestion erreurs | Messages d'erreur utilisateur | 1j |
| 5.12 | Tests écriture + export/import | Tests integration | 2j |

### Flux d'écriture implémenté

```
Téléphone (UI)                Montre (Validation)         Téléphone (Feedback)
   │                                │                           │
   │  1. User remplit formulaire    │                           │
   │  2. Validation locale          │                           │
   │                                │                           │
   │  3. Envoie commande            │                           │
   ├───────────────────────────────▶│                           │
   │                                │  4. Valide (overlap?)     │
   │                                │  5. Sauve si valide       │
   │                                │                           │
   │  6. Reçoit response            │                           │
   │◀───────────────────────────────┤                           │
   │                                │                           │
   │  7. Affiche succès/erreur      │                           │
   │                         ┌─────┴─────┐                     │
   │                         │           │                     │
   │                    ✅ Succès    ❌ Erreur                  │
```

### Export/Import JSON via ChannelClient

```
Export (Montre → Téléphone) :
┌─────────┐   ChannelClient   ┌─────────┐
│  Montre │──────────────────▶│ Téléphone│
│         │   /precious/backup│         │
│ Génère  │                   │ Reçoit  │
│ JSON    │                   │ Sauve   │
└─────────┘                   └─────────┘

Import (Téléphone → Montre) :
┌─────────┐   ChannelClient   ┌─────────┐
│ Téléphone│──────────────────▶│  Montre │
│         │   /precious/backup│         │
│ Sélectionne│                  │ Reçoit  │
│ JSON    │                   │ Importe │
└─────────┘                   └─────────┘
```

### Command Queue (montre indisponible)

```
User action sur téléphone
         │
         ▼
┌─────────────────┐
│ Montre disponible?│
└─────────────────┘
         │                    │
        OUI                  NON
         │                    │
         ▼                    ▼
   Sync directe         Add to Queue (Room)
   via Data Layer       ─────────────────
         │                    │
         ▼                    ▼
   ✅ Fait              🟡 "En attente"
                              │
                              │ Montre revient en ligne
                              ▼
                        Process Queue
                              │
                              ▼
                           ✅ Sync
```

### Livrables Phase 5

- [ ] Ajout session passée fonctionnel
- [ ] Retrait temps fonctionnel
- [ ] Ajout spermogramme fonctionnel
- [ ] **Export JSON via ChannelClient fonctionnel**
- [ ] **Import JSON via ChannelClient fonctionnel**
- [ ] Command Queue opérationnelle
- [ ] Gestion erreurs utilisateur
- [ ] Tests d'écriture + export/import passent

---

## Phase 6 : Tests & Validation (Semaine 11-12)

> **Objectif** : Tests complets et validation de la solution.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 6.1 | Tests unitaires complets | Couverture > 58% (aligné avec watch) | 2j |
| 6.2 | Tests integration Data Layer | Communication bout en bout | 2j |
| 6.3 | Tests UI Compose | Tous les écrans | 2j |
| 6.4 | Tests dégradation | Fonctionnement sans companion | 1j |
| 6.5 | Tests sécurité | Validation commandes + signature | 1j |
| 6.6 | Tests performance | Sync de grandes datasets | 1j |
| 6.7 | Tests sur devices réels | Montre + téléphone physiques | 2j |
| 6.8 | Tests signature Data Layer | Vérification même appId + clé | 1j |
| 6.9 | Correction bugs | Fix issues trouvés | 2j |

### Matrice de tests

| Type | Couverture cible |
|------|------------------|
| Unitaires | > 58% lignes (aligné avec projet watch) |
| Intégration | Tous les flux Data Layer |
| UI | Tous les écrans Compose |
| Dégradation | Fonctionnement sans companion |
| Sécurité | Validation stricte commandes + signature |
| Signature | Vérification même applicationId + même clé |

### Livrables Phase 6

- [ ] Suite de tests complète et passante
- [ ] Tests sur devices réels validés
- [ ] Tests de signature Data Layer validés
- [ ] Bugs critiques corrigés
- [ ] Performance validée

---

## Phase 7 : Documentation & Distribution (Semaine 13-14)

> **Objectif** : Préparer la distribution via Wear Installer.
> **Note** : Keystore déjà préparé en Phase 1, ici on finalise les APKs de release.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 7.1 | Guide installation Montre | Activer mode dev + ADB sans fil + appairage | 1j |
| 7.2 | Guide installation Téléphone | Installation directe APK companion | 1j |
| 7.3 | Guide Wear Installer | Appairage ADB sans fil + push APK watch | 1j |
| 7.4 | README companion | Documentation projet | 1j |
| 7.5 | Build APKs de release signés | Avec keystore Phase 1 | 0.5j |
| 7.6 | Tests distribution | Tester via Wear Installer sur devices réels | 1j |
| 7.7 | Documentation utilisateur | Guide complet user (FR) | 1j |

### Guide d'installation utilisateur

```markdown
# Installation PreciousTracker Companion

## Partie 1 : Sur la montre Wear OS
1. Ouvrir Paramètres
2. Aller à "À propos"
3. Appuyer 7 fois sur "Version du build" → Mode développeur activé
4. Retourner dans Paramètres → Système → Options pour les développeurs
5. Activer "Débogage ADB sans fil"
6. Noter l'adresse IP:PORT affichée (ex: 192.168.1.50:37573)
7. Noter le code d'appairage affiché (6 chiffres)

## Partie 2 : Sur le téléphone Android
1. Télécharger et installer l'APK companion directement
   (installation Android standard)
2. Installer une app "Wear Installer" (open source)
3. Dans Wear Installer :
   - Saisir l'adresse IP:PORT de la montre
   - Saisir le code d'appairage
   - Appairer la montre
4. Sélectionner l'APK watch PreciousTracker
5. Lancer l'installation sur la montre

## Partie 3 : Finalisation
1. Désactiver "Débogage ADB sans fil" sur la montre pour sécurité
2. Ouvrir PreciousTracker sur votre montre
3. Ouvrir PreciousTracker Companion sur votre téléphone
4. La sync se fait automatiquement (même applicationId + même signature)
```

### Livrables Phase 7

- [ ] Guides d'installation complets (montre + téléphone + Wear Installer)
- [ ] APKs de release signés avec keystore Phase 1
- [ ] Documentation utilisateur en français
- [ ] Tests de distribution validés sur devices réels

---

## Récapitulatif Planning

```
Semaine 1-2   : Phase 1 — Prérequis & Modifications Watch (keystore + Data Layer optionnel)
Semaine 3-4   : Phase 2 — Projet Companion Fondations + Signature identique
Semaine 5-6   : Phase 3 — Communication Data Layer (tests vrais appareils)
Semaine 7-8   : Phase 4 — Features Lecture
Semaine 9-10  : Phase 5 — Features Écriture + Export/Import JSON
Semaine 11-12 : Phase 6 — Tests & Validation
Semaine 13-14 : Phase 7 — Documentation & Distribution
```

```
┌─────────────────────────────────────────────────────────────┐
│                    Planning Gantt                           │
├─────────────────────────────────────────────────────────────┤
│ S1-2  │████████████│ Phase 1: Watch + Keystore             │
│ S3-4  │            │████████│ Phase 2: Companion + Signature│
│ S5-6  │            │        │████████████│ Phase 3: Data Layer│
│ S7-8  │            │        │            │████████████│ Phase 4: Lecture│
│ S9-10 │            │        │            │            │████████│ Phase 5: Écriture+JSON│
│ S11-12│            │        │            │            │        │████████│ Phase 6: Tests│
│ S13-14│            │        │            │            │        │        │████│ Phase 7: Doc│
└─────────────────────────────────────────────────────────────┘
```

---

## Risques et Mitigations

| Risque | Probabilité | Impact | Mitigation |
|--------|-------------|--------|------------|
| Data Layer complexe à implémenter | Moyenne | Élevé | Formation, documentation Google, tests précoces Phase 3 |
| Companion optionnelle difficile à garantir | Moyenne | Élevé | Tests de dégradation dès Phase 1 avec binding no-op |
| Signature/applicationId incorrect | Faible | Bloquant | Vérification dès Phase 2, tests Data Layer Phase 3 |
| Wear Installer incompatibilité devices | Faible | Moyen | Tests sur plusieurs marques de montres Phase 7 |
| Retard développement | Moyenne | Moyen | Buffer de 2 semaines inclus (12-14 sem au lieu de 10-12) |
| Problèmes keystore | Faible | Bloquant | Keystore préparé en Phase 1, pas en Phase 7 |
| Port ADB dynamique change | Moyenne | Moyen | Guide documente le processus d'appairage à chaque fois |

---

## Critères de succès globaux

- [ ] App Watch fonctionne sans modification visible pour l'utilisateur
- [ ] Companion optionnelle : montre fonctionne sans companion installée (binding no-op Hilt)
- [ ] Même applicationId + même clé de signature entre les deux APKs
- [ ] Communication Data Layer bidirectionnelle stable via WearableListenerService
- [ ] Paths DataClient uniques (pas d'écrasement des DataItems)
- [ ] Tous les écrans companion fonctionnels
- [ ] Édition de données via téléphone opérationnelle
- [ ] Export/Import JSON via ChannelClient fonctionnel
- [ ] Command Queue gère les cas hors-ligne
- [ ] Tests > 58% couverture (aligné avec watch)
- [ ] Distribution via Wear Installer documentée et testée
- [ ] Guide utilisateur complet en français fourni

---

*Plan version : 2.0 (Corrections review Gemini)*
*Basé sur : COMPANION_APP_INSTRUCTIONS.md v5.0*
*Décisions validées : Data Layer API, Companion optionnelle, Distribution Wear Installer*
*Corrections : Keystore Phase 1, Export/Import JSON Phase 5, Paths uniques, WearableListenerService, Hilt no-op binding*
