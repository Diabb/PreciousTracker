# Plan d'Implémentation — Application Companion PreciousTracker

> Plan de planification pour l'application companion Android optionnelle pour PreciousTracker.
> Choix de planification retenu : Data Layer API, companion optionnelle, distribution Wear Installer.
>
> **Prérequis bloquant avant toute implémentation** : le Data Layer impose d’acter l’ajout de
> `play-services-wearable` et de réviser le positioning « 100 % hors-ligne » de `PRIVACY.md`.
> `standalone = true` et l’absence de permission `INTERNET` peuvent rester inchangés.
> Une **ADR** et cette **révision explicite** sont requises **avant** la Phase 1.
> Les contraintes ne sont **pas** révisées à ce stade : ce plan décrit le scénario cible
> conditionné à l'adoption de l'ADR (voir [COMPANION_APP_INSTRUCTIONS.md](./COMPANION_APP_INSTRUCTIONS.md) §1).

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

**Estimation totale** : 12-14 semaines (1 développeur temps plein), hors rédaction de l'ADR prerequisite.

## Prérequis bloquants (avant Phase 1, hors estimation)

1. **ADR** actant l’ajout de `play-services-wearable` et la révision du positioning hors-ligne ;
   `standalone = true` et zéro permission `INTERNET` peuvent rester inchangés.
2. **Révision de `PRIVACY.md`** : le Data Layer requiert des appareils appairés via un compte Google
   (Google Play services) — le positioning « 100 % hors-ligne » doit être tranché.
3. **Décision du feature flag** de synchro companion (choix produit, voir COMPANION §11).
4. Sans l'adoption de l'ADR, seule la distribution (Phase 7, installation seule) reste applicable.

---

## Phase 1 : Prérequis & Modifications App Watch (Semaine 1-2)

> **Objectif** : Préparer la signature et ajouter le support Data Layer de manière optionnelle et non-intrusive.
> **Principe** : L'app Watch doit fonctionner identiquement avec ou sans companion.
> **Prérequis** : ADR adoptée (section « Prérequis bloquants »).

### Tâches

| # | Tâche | Fichiers | Estimation |
|---|-------|----------|------------|
| 1.1 | Réutiliser la configuration de signature release existante (`signingConfigs` + task `checkReleaseSigning`) | `app/build.gradle.kts` | 0.5j |
| 1.2 | Vérifier la disponibilité du keystore release via les variables d'env existantes (`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) | keystore fichier | 0.5j |
| 1.3 | Ajouter dépendance Play Services Wearable | `app/build.gradle.kts` + `libs.versions.toml` | 0.5j |
| 1.4 | Créer package `core/datalayer/` | nouveau dossier | 0.5j |
| 1.5 | Implémenter interface `CompanionSync` + no-op | `CompanionSync.kt`, `NoOpCompanionSync.kt` | 1j |
| 1.6 | Implémenter `DataLayerCompanionSync` | `DataLayerCompanionSync.kt` | 2j |
| 1.7 | Implémenter `PreciousWearableListenerService` (coroutine + scope de cycle de vie, pas de `runBlocking`) | `PreciousWearableListenerService.kt` | 2j |
| 1.8 | Créer modèles `WatchCommand`, `WatchResponse` | `models/` | 1j |
| 1.9 | Feature flag explicite + module Hilt avec binding conditionnel complet | `CompanionSyncFeatureFlag.kt`, `CompanionSyncModule.kt` | 1j |
| 1.10 | Intégrer dans `TrackingController` via l'API réelle (`start()`, `pause()`, `resume()`, `finish()`, `addManualSession()`, `removeWearTime()`, `hasOverlappingWear()`) | `TrackingController.kt` | 1j |
| 1.11 | Déclarer service dans AndroidManifest | `AndroidManifest.xml` | 0.5j |
| 1.12 | Tests unitaires Data Layer | `test/core/datalayer/` | 2j |
| 1.13 | Tests de dégradation (sans companion, flag désactivé) | tests | 1j |
| 1.14 | Documenter la matrice applicationId/signature des tests Data Layer (debug/debug, release/release ; staging exclu avec companion release) | docs | 0.5j |

### Livrables Phase 1

- [ ] Signature release réutilisée (configuration existante) et keystore disponible via variables d'env
- [ ] App Watch modifiée avec support Data Layer optionnel (interface + feature flag + binding conditionnel)
- [ ] `WearableListenerService` déclaré dans Manifest
- [ ] Tests passent (avec et sans companion, flag désactivé)
- [ ] Aucune régression sur functionality existante
- [ ] `standalone = true` préservé
- [ ] Package `core/datalayer/` créé (architecture homogène)
- [ ] Matrice applicationId/signature documentée (debug/debug, release/release)

### Critères de succès

```kotlin
// Test de dégradation : l'app fonctionne sans Data Layer (feature flag désactivé -> binding no-op)
@Test
fun appWorksWithoutDataLayer() {
    // Feature flag CompanionSync désactivé
    // Vérifier que les opérations utilisateur fonctionnent via l'API réelle
    trackingController.start()   // Doit réussir (companionSync est no-op)
    trackingController.pause()   // Doit réussir
    trackingController.resume()  // Doit réussir
}
```

---

## Phase 2 : Projet Companion — Fondations & Signature (Semaine 3-4)

> **Objectif** : Créer le projet Android companion avec architecture de base ET signature identique à la watch.
> **Critique** : Même package name (`applicationId`) + même clé que la watch pour Data Layer.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 2.1 | Créer projet Android companion | Nouveau module ou repo séparé | 1j |
| 2.2 | Configurer applicationId IDENTIQUE à la watch | `build.gradle.kts` | 0.5j |
| 2.3 | Configurer signature avec MÊME keystore que watch | `build.gradle.kts` | 0.5j |
| 2.4 | Setup Gradle & versions (alignées avec watch) | `libs.versions.toml` | 0.5j |
| 2.5 | Configurer Hilt avec binding conditionnel via feature flag | Module di | 1j |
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
│   │   │   └── di/            # Hilt modules (binding conditionnel)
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

> **Matrice de test applicationId/signature** (détaillée dans COMPANION §2) :
> - companion `debug` : porter `applicationIdSuffix = ".debug"` pour communiquer avec la montre `debug`
>   (même package `com.diabb.precioustracker.debug` + même keystore debug) ;
> - companion `release` : signé avec la **même clé release** que la montre `release` ;
> - la montre `staging` (package `.debug`, clé debug) ne peut pas communiquer avec un companion `release`.
>
> Les suffixes `.debug` du projet watch sont un invariant (`AGENTS.md` §1) : ne pas les supprimer.

### Livrables Phase 2

- [ ] Projet Android companion compilable
- [ ] `applicationId` IDENTIQUE à la watch configuré
- [ ] Signature avec MÊME keystore configurée
- [ ] Architecture de base en place (Hilt binding conditionnel, Room, Navigation 3)
- [ ] APK companion signé prêt pour tests Data Layer
- [ ] Versions alignées avec app Watch

---

## Phase 3 : Communication Data Layer (Semaine 5-6)

> **Objectif** : Implémenter la communication bidirectionnelle via Data Layer API.
> **Prérequis** : ADR adoptée + APKs signés avec même package name + même clé (Phases 1-2).

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 3.1 | `DataLayerRepository` (téléphone) | Wrapper Data Layer côté téléphone | 2j |
| 3.2 | `PreciousWearableListenerService` (téléphone) | Service Manifest côté téléphone | 1.5j |
| 3.3 | Découverte devices (NodeClient) | Trouver montre connectée | 1j |
| 3.4 | Envoi commandes → montre | MessageClient sendMessage | 1.5j |
| 3.5 | Réception réponses ← montre | Gestion responses via ListenerService | 1.5j |
| 3.6 | Sync données groupées → téléphone | Snapshot DataClient par cycle de sync, paths uniques pour la réconciliation | 1.5j |
| 3.7 | Tests communication sur vrais appareils | Watch + téléphone physiques (matrice debug/debug ou release/release) | 2j |
| 3.8 | Tests d'intégration | Tests integration | 2j |
| 3.9 | Stratégie suppression/réconciliation | Gestion `DataEvent.TYPE_DELETED` ou resync complète (les paths uniques ne suffisent pas) | 1.5j |
| 3.10 | Politique d’autonomie | Événementiel/à la demande, aucun polling permanent, pas de `setUrgent()` routier, transfers groupés, backoff hors-ligne | 1j |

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
- [ ] Stratégie suppression/réconciliation opérationnelle (TYPE_DELETED ou resync complète)
- [ ] Autonomie minimale : aucun polling permanent, pas de `setUrgent()` routier, transfers groupés
- [ ] Tests d'intégration passent
- [ ] Vérification que même package name + signature permet la communication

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
| 5.3 | Ajouter Session — envoi | Envoi commande via Data Layer (`TrackingController.addManualSession()` côté montre) | 1.5j |
| 5.4 | Retirer Temps — UI | Sélecteur plage horaire | 2j |
| 5.5 | Retirer Temps — envoi | Envoi commande via Data Layer (`TrackingController.removeWearTime()` côté montre) | 1.5j |
| 5.6 | Ajouter Spermogramme — UI | Formulaire médical | 2j |
| 5.7 | Ajouter Spermogramme — envoi | Envoi commande via Data Layer (`TrackingController.addSpermTest()` côté montre) | 1.5j |
| 5.8 | Export JSON via ChannelClient | Réutiliser le format `BackupPayloadV1` de `BackupManager` — transfert gros fichiers montre → téléphone | 2j |
| 5.9 | Import JSON via ChannelClient | Réutiliser `BackupManager.importJsonContent()` pour la validation côté montre — transfert téléphone → montre | 2j |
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

> **Réutilisation de l'existant** : l'export produit le format `BackupPayloadV1` de `BackupManager`
> (`core/backup`) et l'import côté montre passe par `BackupManager.importJsonContent()` (validation
> transactionnelle existante, lecture bornée 2 Mo). Aucun format divergent n'est inventé.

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
- [ ] **Export JSON via ChannelClient fonctionnel (format `BackupPayloadV1` réutilisé)**
- [ ] **Import JSON via ChannelClient fonctionnel (`BackupManager.importJsonContent()` réutilisé)**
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
| 6.4 | Tests dégradation | Fonctionnement sans companion (flag désactivé) | 1j |
| 6.5 | Tests sécurité | Validation commandes + signature | 1j |
| 6.6 | Tests performance + autonomie | Sync de grandes datasets, idle sans polling, mesure battery sur appareils réels | 1.5j |
| 6.7 | Tests sur devices réels | Montre + téléphone physiques | 2j |
| 6.8 | Tests signature Data Layer | Matrice debug/debug et release/release (même package + même clé) | 1j |
| 6.9 | Correction bugs | Fix issues trouvés | 2j |

### Matrice de tests

| Type | Couverture cible |
|------|------------------|
| Unitaires | > 58% lignes (aligné avec projet watch) |
| Intégration | Tous les flux Data Layer |
| UI | Tous les écrans Compose |
| Dégradation | Fonctionnement sans companion (flag désactivé) |
| Sécurité | Validation stricte commandes + signature |
| Signature | Matrice debug/debug (package `.debug` + clé debug) et release/release (même clé release) ; staging ne communique pas avec un companion release |
| Autonomie | Aucun polling en idle, transfers groupés, pas de `setUrgent()` routier, mesure battery sur appareils réels |

### Livrables Phase 6

- [ ] Suite de tests complète et passante
- [ ] Tests sur devices réels validés
- [ ] Tests de signature Data Layer validés (matrice documentée)
- [ ] Bugs critiques corrigés
- [ ] Performance et impact autonomie minimal validés

---

## Phase 7 : Documentation & Distribution (Semaine 13-14)

> **Objectif** : Préparer la distribution via Wear Installer.
> **Note** : Signature release déjà configurée en Phase 1 (configuration existante réutilisée), ici on finalise les APKs de release.
> **Indépendance** : la distribution (installation seule) reste applicable même si l'ADR Data Layer n'est pas adoptée.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 7.1 | Guide installation Montre | Activer mode dev + ADB sans fil + appairage (ports d'appairage et de connexion distincts) | 1j |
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
6. Noter l'adresse IP + port d'appairage + port de connexion affichés (deux ports distincts sur Android 11+)
7. Noter le code d'appairage affiché (6 chiffres)

## Partie 2 : Sur le téléphone Android
1. Télécharger et installer l'APK companion directement
   (installation Android standard)
2. Installer une app "Wear Installer" (open source)
3. Dans Wear Installer :
   - Saisir l'adresse IP + port d'appairage de la montre
   - Saisir le code d'appairage
   - Appairer la montre
4. Sélectionner l'APK watch PreciousTracker
5. Lancer l'installation sur la montre

## Partie 3 : Finalisation
1. Désactiver "Débogage ADB sans fil" sur la montre pour sécurité
2. Ouvrir PreciousTracker sur votre montre
3. Ouvrir PreciousTracker Companion sur votre téléphone
4. Si l’ADR Data Layer a été adoptée, la sync se fait automatiquement (même package name + même signature, feature flag activé)
```

### Livrables Phase 7

- [ ] Guides d'installation complets (montre + téléphone + Wear Installer)
- [ ] APKs de release signés avec keystore Phase 1
- [ ] Documentation utilisateur en français
- [ ] Tests de distribution validés sur devices réels

---

## Récapitulatif Planning

```
Semaine 1-2   : Phase 1 — Prérequis & Modifications Watch (signature existante + Data Layer optionnel)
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
│ S1-2  │████████████│ Phase 1: Watch + Signature             │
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
| Contradiction avec le positioning hors-ligne et ajout d’un SDK Google | Élevée | Bloquant | ADR actant `play-services-wearable` et révision de `PRIVACY.md` avant Phase 1 |
| Data Layer complexe à implémenter | Moyenne | Élevé | Formation, documentation Google, tests précoces Phase 3 |
| Companion optionnelle difficile à garantir | Moyenne | Élevé | Tests de dégradation dès Phase 1 avec feature flag + binding conditionnel |
| Signature/package name incorrect | Faible | Bloquant | Matrice debug/debug et release/release vérifiée dès Phase 2, tests Data Layer Phase 3 |
| Wear Installer incompatibilité devices | Faible | Moyen | Tests sur plusieurs marques de montres Phase 7 |
| Retard développement | Moyenne | Moyen | Buffer de 2 semaines inclus (12-14 sem au lieu de 10-12) |
| Problèmes keystore | Faible | Bloquant | Signature existante réutilisée Phase 1, pas en Phase 7 |
| Port ADB dynamique change | Moyenne | Moyen | Guide documente le processus d'appairage à chaque fois (ports d'appairage et de connexion distincts) |

---

## Critères de succès globaux

- [ ] ADR adoptée : ajout de `play-services-wearable` acté et positioning hors-ligne révisé
- [ ] App Watch fonctionne sans modification visible pour l'utilisateur
- [ ] Companion optionnelle : montre fonctionne sans companion installée (feature flag + binding conditionnel)
- [ ] Même package name + même clé de signature entre les deux APKs (matrice debug/debug, release/release)
- [ ] Communication Data Layer bidirectionnelle stable via WearableListenerService
- [ ] Paths DataClient uniques (pas d'écrasement des DataItems)
- [ ] Stratégie suppression/réconciliation Data Layer opérationnelle (TYPE_DELETED ou resync complète)
- [ ] Tous les écrans companion fonctionnels
- [ ] Édition de données via téléphone opérationnelle (API réelle TrackingController)
- [ ] Export/Import JSON via ChannelClient fonctionnel (format `BackupPayloadV1` + `importJsonContent()` réutilisés)
- [ ] Command Queue gère les cas hors-ligne avec backoff
- [ ] Impact autonomie minimal validé : sync événementielle/à la demande, transfers groupés, aucun polling permanent
- [ ] Tests > 58% couverture (aligné avec watch)
- [ ] Distribution via Wear Installer documentée et testée
- [ ] Guide utilisateur complet en français fourni

---

*Plan version : 3.1 (corrections PR #48)*
*Basé sur : COMPANION_APP_INSTRUCTIONS.md v6.1*
*Choix de planification : Data Layer API, Companion optionnelle, Distribution Wear Installer — conditionnés à l'ADR*
*Corrections : prérequis ADR, API TrackingController réelle, matrice applicationId/signature, réconciliation Data Layer, feature flag Hilt, BackupPayloadV1/importJsonContent réutilisés, ports ADB sans fil, autonomie minimale*
