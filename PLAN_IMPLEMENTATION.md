# Plan d'Implémentation — Application Companion PreciousTracker

> Plan détaillé pour le développement de l'application companion Android optionnelle pour PreciousTracker.
> Basé sur les décisions validées : Data Layer API, companion optionnelle, distribution Wear Installer.

---

## Vue d'ensemble

```
┌─────────────────────────────────────────────────────────────┐
│              Plan d'Implémentation                          │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│  Phase 1 : Modifications Watch (optionnel, non-intrusif)   │
│  Phase 2 : Projet Companion (fondations)                    │
│  Phase 3 : Communication Data Layer                         │
│  Phase 4 : Features Lecture                                 │
│  Phase 5 : Features Écriture                                │
│  Phase 6 : Tests & Validation                               │
│  Phase 7 : Documentation & Distribution                     │
│                                                             │
└─────────────────────────────────────────────────────────────┘
```

**Estimation totale** : 10-12 semaines (1 développeur temps plein)

---

## Phase 1 : Modifications App Watch (Semaine 1-2)

> **Objectif** : Ajouter le support Data Layer de manière optionnelle et non-intrusive.
> **Principe** : L'app Watch doit fonctionner identiquement avec ou sans companion.

### Tâches

| # | Tâche | Fichiers | Estimation |
|---|-------|----------|------------|
| 1.1 | Ajouter dépendance Play Services Wearable | `app/build.gradle.kts` | 0.5j |
| 1.2 | Créer package `datalayer/` | nouveau dossier | 0.5j |
| 1.3 | Implémenter `DataLayerRepository` | `DataLayerRepository.kt` | 2j |
| 1.4 | Implémenter `DataSyncListener` | `DataSyncListener.kt` | 1j |
| 1.5 | Implémenter `MessageListener` | `MessageListener.kt` | 1j |
| 1.6 | Implémenter `CommandHandler` | `CommandHandler.kt` | 2j |
| 1.7 | Créer modèles `WatchCommand`, `WatchResponse` | `models/` | 1j |
| 1.8 | Intégrer dans `TrackingController` (nullable) | `TrackingController.kt` | 1j |
| 1.9 | Tests unitaires Data Layer | `test/datalayer/` | 2j |
| 1.10 | Tests de dégradation (sans companion) | tests | 1j |

### Livrables Phase 1

- [ ] App Watch modifiée avec support Data Layer optionnel
- [ ] Tests passent (avec et sans companion)
- [ ] Aucune régression sur functionality existante
- [ ] `standalone = true` préservé
- [ ] Aucune permission supplémentaire ajoutée

### Critères de succès

```kotlin
// Test de dégradation : l'app fonctionne sans Data Layer
@Test
fun appWorksWithoutDataLayer() {
    // Simuler Data Layer indisponible
    // Vérifier que les opérations utilisateur fonctionnent
    trackingController.startSession() // Doit réussir
    trackingController.pauseSession() // Doit réussir
}
```

---

## Phase 2 : Projet Companion — Fondations (Semaine 3-4)

> **Objectif** : Créer le projet Android companion avec architecture de base.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 2.1 | Créer projet Android | Nouveau module ou repo séparé | 1j |
| 2.2 | Setup Gradle & versions | Aligner versions avec watch | 0.5j |
| 2.3 | Configurer Hilt | Module di | 1j |
| 2.4 | Configurer Room | Base de données locale | 1.5j |
| 2.5 | Configurer Navigation | Navigation Compose | 1j |
| 2.6 | Configurer Compose | Theme Material 3 | 1j |
| 2.7 | Créer structure packages | core/, feature/, etc. | 0.5j |
| 2.8 | Écran de statut connexion | UI basique | 1j |

### Structure du projet créé

```
PreciousTracker-Companion/
├── app/
│   ├── src/main/java/com/diabb/precioustracker/companion/
│   │   ├── core/
│   │   │   ├── data/          # Room DB
│   │   │   ├── domain/        # Modèles métier
│   │   │   ├── datalayer/     # Data Layer wrappers
│   │   │   └── di/            # Hilt modules
│   │   ├── feature/           # Écrans UI
│   │   ├── navigation/
│   │   └── MainActivity.kt
│   └── build.gradle.kts
├── gradle/libs.versions.toml
└── build.gradle.kts
```

### Livrables Phase 2

- [ ] Projet Android companion compilable
- [ ] Architecture de base en place (Hilt, Room, Navigation)
- [ ] Écran de statut connexion fonctionnel
- [ ] Versions alignées avec app Watch

---

## Phase 3 : Communication Data Layer (Semaine 5-6)

> **Objectif** : Implémenter la communication bidirectionnelle via Data Layer API.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 3.1 | `DataLayerRepository` (phone) | Wrapper Data Layer côté phone | 2j |
| 3.2 | `DataSyncListener` (phone) | Écoute changements DataClient | 1.5j |
| 3.3 | `MessageListener` (phone) | Écoute messages MessageClient | 1.5j |
| 3.4 | Découverte devices (NodeClient) | Trouver watch connectée | 1j |
| 3.5 | Envoi commandes → watch | MessageClient sendMessage | 1.5j |
| 3.6 | Réception réponses ← watch | Gestion responses | 1.5j |
| 3.7 | Sync données → phone | DataClient putDataItem | 1.5j |
| 3.8 | Tests communication | Tests integration | 2j |

### Protocole de messages implémenté

```kotlin
// Commandes phone → watch
/precious/command          → WatchCommand (ADD_SESSION, etc())
/precious/full_sync        → REQUEST_FULL_SYNC

// Réponses watch → phone
/precious/response         → WatchResponse (SUCCESS, ERROR, etc.)

// Données watch → phone
/precious/session          → DataMap session
/precious/sperm_test       → DataMap sperm test
/precious/settings         → DataMap settings
```

### Livrables Phase 3

- [ ] Communication bidirectionnelle fonctionnelle
- [ ] Découverte de la watch connectée
- [ ] Envoi/réception commandes et réponses
- [ ] Sync données basique (sessions, sperm tests, settings)
- [ ] Tests d'intégration passent

---

## Phase 4 : Features Lecture (Semaine 7-8)

> **Objectif** : Développer les écrans de consultation riche sur phone.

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

### Écrans créés

```
┌─────────────────────────────────────┐
│           Dashboard                 │
│  ┌───────────────────────────────┐  │
│  │   Anneau de progression       │  │
│  │   Streak: X jours             │  │
│  │   Objectif: 15h/jour          │  │
│  └───────────────────────────────┘  │
└─────────────────────────────────────┘
         │
         ▼
┌─────────────────────────────────────┐
│          Historique                 │
│  [Liste] [Calendrier] [Graphiques]  │
└─────────────────────────────────────┘
         │
         ▼
┌─────────────────────────────────────┐
│           Médical                   │
│  Courbe spermogrammes + échéance    │
└─────────────────────────────────────┘
```

### Livrables Phase 4

- [ ] Dashboard fonctionnel avec données sync
- [ ] Historique avec calendrier et graphiques
- [ ] Écran médical avec courbe et échéances
- [ ] Sync automatique au démarrage
- [ ] Tests UI passent

---

## Phase 5 : Features Écriture (Semaine 9-10)

> **Objectif** : Permettre l'édition de données depuis le phone (via Data Layer).

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 5.1 | Ajouter Session — UI | Formulaire date/heure | 2j |
| 5.2 | Ajouter Session — validation | Vérifications côté phone | 1j |
| 5.3 | Ajouter Session — envoi | Envoi commande via Data Layer | 1.5j |
| 5.4 | Retirer Temps — UI | Sélecteur plage horaire | 2j |
| 5.5 | Retirer Temps — envoi | Envoi commande via Data Layer | 1.5j |
| 5.6 | Ajouter Spermogramme — UI | Formulaire médical | 2j |
| 5.7 | Ajouter Spermogramme — envoi | Envoi commande via Data Layer | 1.5j |
| 5.8 | Command Queue | File d'attente si watch absente | 2j |
| 5.9 | Gestion erreurs | Messages d'erreur utilisateur | 1j |
| 5.10 | Tests écriture | Tests integration | 2j |

### Flux d'écriture implémenté

```
Phone (UI)                    Watch (Validation)          Phone (Feedback)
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

### Command Queue (watch indisponible)

```
User action sur phone
         │
         ▼
┌─────────────────┐
│ Watch disponible?│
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
                              │ Watch revient en ligne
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
- [ ] Command Queue opérationnelle
- [ ] Gestion erreurs utilisateur
- [ ] Tests d'écriture passent

---

## Phase 6 : Tests & Validation (Semaine 11)

> **Objectif** : Tests complets et validation de la solution.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 6.1 | Tests unitaires complets | Couverture > 70% | 2j |
| 6.2 | Tests integration Data Layer | Communication bout en bout | 2j |
| 6.3 | Tests UI Compose | Tous les écrans | 2j |
| 6.4 | Tests dégradation | Fonctionnement sans companion | 1j |
| 6.5 | Tests sécurité | Validation commandes | 1j |
| 6.6 | Tests performance | Sync de grandes datasets | 1j |
| 6.7 | Tests sur devices réels | Watch + phone physique | 2j |
| 6.8 | Correction bugs | Fix issues trouvés | 2j |

### Matrice de tests

| Type | Couverture cible |
|------|------------------|
| Unitaires | > 70% lignes |
| Intégration | Tous les flux Data Layer |
| UI | Tous les écrans Compose |
| Dégradation | Fonctionnement sans companion |
| Sécurité | Validation stricte commandes |

### Livrables Phase 6

- [ ] Suite de tests complète et passante
- [ ] Tests sur devices réels validés
- [ ] Bugs critiques corrigés
- [ ] Performance validée

---

## Phase 7 : Documentation & Distribution (Semaine 12)

> **Objectif** : Préparer la distribution via Wear Installer.

### Tâches

| # | Tâche | Description | Estimation |
|---|-------|-------------|------------|
| 7.1 | Guide installation Watch | Activer mode dev + ADB WiFi | 1j |
| 7.2 | Guide installation Phone | Installer Wear Installer + APK | 1j |
| 7.3 | README companion | Documentation projet | 1j |
| 7.4 | Scripts build | Scripts pour générer APKs | 1j |
| 7.5 | Signature APKs | Keystore de release | 0.5j |
| 7.6 | Tests distribution | Tester via Wear Installer | 1j |
| 7.7 | Documentation utilisateur | Guide complet user | 1j |

### Guide d'installation utilisateur

```markdown
# Installation PreciousTracker Companion

## Sur la montre Wear OS
1. Ouvrir Paramètres
2. Aller à "À propos"
3. Appuyer 7 fois sur "Version du build" → Mode développeur activé
4. Retourner dans Paramètres → Système → Options pour les développeurs
5. Activer "Débogage ADB sans fil"
6. Noter l'adresse IP affichée (ex: 192.168.1.50:37573)

## Sur le phone Android
1. Installer l'app "Wear Installer" depuis F-Droid ou source
2. Télécharger les APK PreciousTracker
3. Ouvrir Wear Installer
4. Sélectionner votre watch dans la liste
5. Sélectionner l'APK companion
6. Cliquer "Installer"
7. Répéter pour l'APK watch si nécessaire

## Après installation
1. Désactiver "Débogage ADB sans fil" pour sécurité
2. Ouvrir PreciousTracker sur votre watch
3. Ouvrir PreciousTracker Companion sur votre phone
4. La sync se fait automatiquement
```

### Livrables Phase 7

- [ ] Guides d'installation complets
- [ ] APKs signés et prêts
- [ ] Documentation utilisateur
- [ ] Tests de distribution validés

---

## Récapitulatif Planning

```
Semaine 1-2   : Phase 1 — Modifications Watch
Semaine 3-4   : Phase 2 — Projet Companion Fondations
Semaine 5-6   : Phase 3 — Communication Data Layer
Semaine 7-8   : Phase 4 — Features Lecture
Semaine 9-10  : Phase 5 — Features Écriture
Semaine 11    : Phase 6 — Tests & Validation
Semaine 12    : Phase 7 — Documentation & Distribution
```

```
┌─────────────────────────────────────────────────────────────┐
│                    Planning Gantt                           │
├─────────────────────────────────────────────────────────────┤
│ S1-2  │████████████│ Phase 1: Watch Modifications          │
│ S3-4  │            │████████│ Phase 2: Projet Fondations    │
│ S5-6  │            │        │████████████│ Phase 3: Data Layer│
│ S7-8  │            │        │            │████████████│ Phase 4: Lecture│
│ S9-10 │            │        │            │            │████████│ Phase 5: Écriture│
│ S11   │            │        │            │            │        │████│ Phase 6: Tests│
│ S12   │            │        │            │            │        │    │████│ Phase 7: Doc│
└─────────────────────────────────────────────────────────────┘
```

---

## Risques et Mitigations

| Risque | Probabilité | Impact | Mitigation |
|--------|-------------|--------|------------|
| Data Layer complexe à implémenter | Moyenne | Élevé | Formation, documentation Google, tests précoces |
| Companion optionnelle difficile à garantir | Moyenne | Élevé | Tests de dégradation dès Phase 1 |
| Wear Installer incompatibilité devices | Faible | Moyen | Tests sur plusieurs marques de watches |
| Retard développement | Moyenne | Moyen | Buffer d'1 semaine inclus |
| Problèmes signature APK | Faible | Moyen | Préparer keystore dès Phase 2 |

---

## Critères de succès globaux

- [ ] App Watch fonctionne sans modification visible pour l'utilisateur
- [ ] Companion optionnelle : watch fonctionne sans companion installée
- [ ] Communication Data Layer bidirectionnelle stable
- [ ] Tous les écrans companion fonctionnels
- [ ] Édition de données via phone opérationnelle
- [ ] Command Queue gère les cas hors-ligne
- [ ] Tests > 70% couverture
- [ ] Distribution via Wear Installer documentée et testée
- [ ] Guide utilisateur complet fourni

---

*Plan version : 1.0*
*Basé sur : COMPANION_APP_INSTRUCTIONS.md v4.0*
*Décisions validées : Data Layer API, Companion optionnelle, Distribution Wear Installer*
