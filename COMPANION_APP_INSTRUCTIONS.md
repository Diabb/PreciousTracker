# Instructions Techniques — Application Companion Android

> Document de référence pour le développement de l'application companion native Android pour PreciousTracker.
> Utilise **Wear OS Data Layer API** (officiel Google) pour la communication montre ↔ phone.
>
> ⚠️ **PRINCIPE FONDAMENTAL** : L'application companion est **OPTIONNELLE**.
> L'app Wear OS doit rester 100% autonome et fonctionnelle sans elle.

---

## 1. Vision du Projet

### Objectif
Développer une application companion Android native **optionnelle** qui permet de :
- Visualiser les données de suivi en rich UI (graphiques, calendriers)
- Éditer les sessions passées (ajout/retrait de temps)
- Gérer les spermogrammes
- Exporter/importer des sauvegardes JSON

### Principe fondamental
> **L'application Wear OS existante doit continuer à fonctionner parfaitement sans l'application companion.**
> La companion est un bonus, pas une necessity. L'utilisateur peut choisir de ne pas l'installer.

### Contraintes non négociables
| Contrainte | Description |
|------------|-------------|
| **Zéro INTERNET** | Aucune permission `INTERNET`, aucune dépendance réseau externe |
| **Données locales** | Toutes les données restent sur les appareils, pas de cloud |
| **Hors-ligne** | Fonctionne sans connexion Internet |
| **Autonomie** | Sync à la demande, pas de connexion permanente |
| **Confidentialité** | Données de santé sensibles, chiffrement via Data Layer (TLS) |
| **Standalone** | L'app Watch reste `standalone = true` |
| **Optional companion** | L'app Watch fonctionne sans companion, companion est optionnelle |

---

## 2. Architecture Cible

```
┌─────────────────────────────────────────────────────────────┐
│                    ⌚ Montre Wear OS                         │
│  ┌─────────────────────────────────────────────────────┐   │
│  │  Source de vérité unique (TOUJOURS FONCTIONNELLE)   │   │
│  │  • WearEngine (calculs purs)                        │   │
│  │  • Room Database (precious_v2.db)                   │   │
│  │  • TrackingController                               │   │
│  │                                                     │   │
│  │  ┌─────────────────────────────────────────────┐   │   │
│  │  │  DataLayerRepository (OPTIONNEL)            │   │   │
│  │  │  • Si companion présente → sync             │   │   │
│  │  │  • Si companion absente → no-op silencieux  │   │   │
│  │  │  • Ne JAMAIS bloquer les opérations        │   │   │
│  │  └─────────────────────────────────────────────┘   │   │
│  └─────────────────────────────────────────────────────┘   │
│                            ▲                                │
│                            │ (optionnel)                   │
│                   ┌────────────────┐                        │
│                   │  Google Play   │                        │
│                   │  Services      │                        │
│                   │  (Data Layer)  │                        │
│                   └────────────────┘                        │
│                            ▲                                │
│                            │ (optionnel)                   │
│                            ▼                               │
│  ┌─────────────────────────────────────────────────────┐   │
│  │              📱 App Companion Android               │   │
│  │  (OPTIONNELLE — peut être absente)                  │   │
│  │  • DataLayerRepository                              │   │
│  │  • Room DB (cache local)                            │   │
│  │  • Dashboard & graphiques                           │   │
│  │  • Historique & calendrier                          │   │
│  │  • Édition sessions passées                         │   │
│  │  • Gestion spermogrammes                            │   │
│  │  • Export/Import JSON                               │   │
│  │  • Command Queue (actions en attente)               │   │
│  └─────────────────────────────────────────────────────┘   │
└─────────────────────────────────────────────────────────────┘
```

### Principes architecturaux
1. **Montre = source de vérité** : Tous les calculs et validations restent sur la montre
2. **Companion optionnelle** : L'app Watch fonctionne sans companion, sync est un bonus
3. **Degradation gracieuse** : Si companion absente, Data Layer est un no-op silencieux
4. **Sync à la demande** : Connexion uniquement quand l'utilisateur initie une sync
5. **Command Queue** : Actions mises en file d'attente si montre indisponible (côté phone)
6. **Standalone préservé** : `standalone = true` reste inchangé

---

## 3. Wear OS Data Layer API (Optionnel)

### APIs Utilisées

| API | Usage | Obligatoire ? |
|-----|-------|---------------|
| **DataClient** | Sync données | ❌ Optionnel |
| **MessageClient** | Commandes | ❌ Optionnel |
| **ChannelClient** | Gros transferts | ❌ Optionnel |
| **NodeClient** | Découverte | ❌ Optionnel |

> **Note** : toutes ces APIs sont optionnelles. Si la companion n'est pas installée ou si Data Layer n'est pas disponible, l'app Watch continue de fonctionner normalement.

### Paths (chemins de communication)

```
/precious/session          → Sync sessions de port
/precious/sperm_test       → Sync spermogrammes
/precious/settings         → Sync réglages
/precious/command          → Commandes (add, remove, etc())
/precious/response         → Réponses aux commandes
/precious/backup           → Transferts exports JSON
/precious/full_sync        → Demande sync complète
```

### Format des Messages

```kotlin
// Message envoyé phone → watch (command)
@Serializable
data class WatchCommand(
    val id: String,           // UUID unique
    val type: CommandType,
    val payload: JsonElement,
    val timestamp: Long
)

enum class CommandType {
    ADD_SESSION,
    REMOVE_TIME,
    ADD_SPERM_TEST,
    UPDATE_SETTINGS,
    REQUEST_FULL_SYNC
}

// Payload pour ADD_SESSION
@Serializable
data class AddSessionPayload(
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val isManual: Boolean = true,
    val segments: List<SegmentPayload> = emptyList()
)

@Serializable
data class SegmentPayload(
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long
)

// Réponse envoyée watch → phone
@Serializable
data class WatchResponse(
    val commandId: String,
    val status: ResponseStatus,
    val message: String? = null,
    val data: JsonElement? = null
)

enum class ResponseStatus {
    SUCCESS,
    ERROR_VALIDATION,
    ERROR_OVERLAP,
    ERROR_BUSY,
    ERROR_UNKNOWN
}
```

### DataMap pour sync de données

```kotlin
// Sur la montre : envoyer une session (optionnel, no-op si companion absente)
val dataMap = DataMap.Builder()
    .putLong("started_at", session.startedAt.toEpochMilli())
    .putLong("ended_at", session.endedAt?.toEpochMilli() ?: 0L)
    .putBoolean("is_manual", session.isManual)
    .putString("state", session.state.name)
    .build()

val request = PutDataRequest.create("/precious/session")
    .setData(dataMap.toByteArray())
    .setUrgent()

// Ne JAMAIS throw si Data Layer indisponible
runCatching { dataClient.putDataItem(request).await() }
    .onFailure { /* silent fail, companion optionnelle */ }
```

---

## 4. Structure du Projet Companion

```
PreciousTracker-Companion/
├── app/
│   ├── src/main/java/com/diabb/precioustracker/companion/
│   │   ├── core/
│   │   │   ├── data/
│   │   │   │   ├── CompanionDatabase.kt   # Room DB locale
│   │   │   │   ├── entities/              # Entités locales
│   │   │   │   ├── daos/                  # DAO
│   │   │   │   └── CommandQueue.kt        # File d'attente commandes
│   │   │   ├── domain/
│   │   │   │   ├── models/                # Modèles métier
│   │   │   │   └── SyncManager.kt         # Orchestration sync
│   │   │   ├── datalayer/
│   │   │   │   ├── DataLayerRepository.kt # Wrapper Data Layer API
│   │   │   │   ├── DataSyncListener.kt    # Écoute changements
│   │   │   │   ├── MessageListener.kt     # Écoute messages
│   │   │   │   └── models/                # Modèles Data Layer
│   │   │   └── di/
│   │   │       └── CompanionModule.kt     # Hilt module
│   │   ├── feature/
│   │   │   ├── dashboard/
│   │   │   ├── history/
│   │   │   ├── medical/
│   │   │   ├── settings/
│   │   │   └── sync/
│   │   ├── navigation/
│   │   └── MainActivity.kt
│   └── build.gradle.kts
├── gradle/
│   └── libs.versions.toml
└── build.gradle.kts
```

---

## 5. Base de Données Locale (Phone)

### Entités Room

```kotlin
// Cache des données depuis la montre
@Entity(tableName = "cached_sessions")
data class CachedSessionEntity(
    @PrimaryKey val id: Long,
    val startedAt: Instant,
    val endedAt: Instant?,
    val state: String,
    val isManual: Boolean,
    val lastSyncAt: Instant
)

@Entity(tableName = "cached_sperm_tests")
data class CachedSpermTestEntity(
    @PrimaryKey val id: Long,
    val date: Instant,
    val concentration: Double?,
    val mobility: Int?,
    val abstinenceDays: Int?,
    val note: String,
    val lastSyncAt: Instant
)

// File d'attente des commandes en attente
@Entity(tableName = "command_queue")
data class CommandQueueEntity(
    @PrimaryKey val id: String,  // UUID commande
    val type: String,
    val payload: String,          // JSON payload
    val createdAt: Instant,
    val status: String            // PENDING, SENT, FAILED
)
```

---

## 6. Flux de Synchronisation

### Scénario 1 : Sync à la demande (montre disponible, companion installée)

```
┌─────────┐   Data Layer   ┌─────────┐   Data Layer   ┌─────────┐
│  Phone  │───────────────▶│  Watch  │◀───────────────│  Phone  │
│         │                │         │                │         │
│ User    │  1. Send cmd   │ Validate│  4. Response   │ Update  │
│ taps    │───────────────▶│  cmd    │◀───────────────│   UI    │
│ "Sync"  │                │         │                │         │
└─────────┘                └─────────┘                └─────────┘
     │                          │                          │
     │  2. MessageClient.send() │  3. Save to DB           │  5. Done
     │─────────────────────────▶│─────────────────────────▶│
     │                          │                          │
```

### Scénario 2 : Montre indisponible (queue côté phone)

```
┌─────────┐                    ┌─────────┐
│  Phone  │                    │  Watch  │
│         │                    │         │
│ User    │  1. Add to queue   │         │
│ taps    │───────────────────▶│  (local)│
│ "Save"  │   (Room DB)        │         │
│         │                    │         │
│ Message:│                    │         │
│ "En     │                    │         │
│ attente"│                    │         │
└─────────┘                    └─────────┘
                                     ▲
                                     │ Montre reconnectée
                                     │
┌─────────┐   Data Layer   ┌─────────┐  │
│  Phone  │───────────────▶│  Watch  │──┘
│ Process │  2. Sync queue │         │
│ queue   │───────────────▶│         │
└─────────┘                └─────────┘
```

### Scénario 3 : Companion absente (comportement normal)

```
┌─────────┐                    ┌─────────┐
│  Phone  │                    │  Watch  │
│         │                    │         │
│ (pas    │                    │ User    │
│  d'app) │                    │ utilise │
│         │                    │ la watch│
│         │                    │ normally│
│         │                    │         │
│         │                    │ ✅ Tout │
│         │                    │ fonctionne│
│         │                    │ sans    │
│         │                    │ companion│
└─────────┘                    └─────────┘
```

---

## 7. Sécurité

### Exigences
| Mesure | Implémentation |
|--------|----------------|
| **Chiffrement** | TLS via Google Play Services Data Layer |
| **Authentification** | Compte Google (intégré) |
| **Validation** | Stricte côté montre pour toute commande |
| **Logs** | Aucun log des données sensibles |
| **Stockage local** | Room DB standard |

### Validation côté montre

Toute commande reçue via Data Layer doit passer par :
```kotlin
// Pseudo-code validation
suspend fun validateAndExecute(command: WatchCommand): WatchResponse {
    return when (command.type) {
        CommandType.ADD_SESSION -> {
            val payload = command.payload as AddSessionPayload
            when {
                payload.startedAtEpochMs >= payload.endedAtEpochMs ->
                    error("Invalid range")
                wearEngine.hasOverlap(payload) ->
                    error("Overlap detected")
                payload.startedAtEpochMs > now ->
                    error("Future session")
                else -> {
                    trackingController.addSession(payload)
                    success("Session added")
                }
            }
        }
        // ... autres types
    }
}
```

---

## 8. Interface Utilisateur

### Écrans principaux (App Companion)

| Écran | Description | Actions |
|-------|-------------|---------|
| **Dashboard** | Anneau progression, streak, objectif jour | Vue seule |
| **Historique** | Calendrier, graphiques 7/30/90j | Vue + filtre |
| **Ajouter Session** | Sélection date/heure, validation | Écriture (via Data Layer) |
| **Retirer Temps** | Sélection plage à retirer | Écriture (via Data Layer) |
| **Médical** | Liste spermogrammes, courbe, échéance | Vue + ajout |
| **Réglages** | Objectif, rappels, sync | Lecture + écriture |
| **Data** | Export/Import JSON | Fichier local |
| **Sync** | Statut connexion, file d'attente | Action manuelle |

### Indicateurs d'état sync

| Icône | Signification |
|-------|---------------|
| 🟢 Connecté | Montre disponible, prêt à sync |
| 🟡 En attente | Actions en file d'attente |
| 🔴 Hors ligne | Montre indisponible |
| 🔄 Sync... | Synchronisation en cours |

---

## 9. Plan d'Implémentation

### Phase 1 : Fondations (Semaine 1-2)
- [ ] Créer projet Android companion
- [ ] Setup Hilt, Room, Navigation
- [ ] Intégrer Wear OS Data Layer SDK
- [ ] Écran de statut connexion

### Phase 2 : Communication Data Layer (Semaine 3-4)
- [ ] Implémenter DataLayerRepository côté watch (**optionnel, no-op si absent**)
- [ ] Implémenter DataLayerRepository côté phone
- [ ] Définir protocol messages/commandes
- [ ] Tests communication basique

### Phase 3 : Features Lecture (Semaine 5-6)
- [ ] Dashboard avec données cachées
- [ ] Historique & graphiques
- [ ] Écran médical (lecture)
- [ ] Sync complète au démarrage

### Phase 4 : Features Écriture (Semaine 7-8)
- [ ] Ajout session passée
- [ ] Retrait temps
- [ ] Ajout spermogramme
- [ ] Command Queue

### Phase 5 : Finalisation (Semaine 9-10)
- [ ] Export/Import JSON via ChannelClient
- [ ] Réglages sync
- [ ] Gestion erreurs & UX
- [ ] Tests complets

---

## 10. Dépendances Requises

### App Watch (modifications minimales)
```kotlin
// build.gradle.kts (app watch)
dependencies {
    // Wear OS Data Layer (OPTIONNEL — peut être absent sans impacter")
    implementation("com.google.android.gms:play-services-wearable:18.1.0")

    // Existantes (inchangées)
    implementation(libs.room.runtime)
    implementation(libs.hilt.android)
    // ... etc
}
```

### App Companion (nouveau projet)
```kotlin
// build.gradle.kts (companion app)
dependencies {
    // Wear OS Data Layer
    implementation("com.google.android.gms:play-services-wearable:18.1.0")

    // Room (même version que watch)
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // Hilt (même version que watch)
    implementation("com.google.dagger:hilt-android:2.61")
    ksp("com.google.dagger:hilt-compiler:2.61")

    // Compose (même BOM que watch)
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.7.5")

    // Serialization (même version que watch)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
}
```

---

## 11. Modifications Requises sur l'App Watch

> ⚠️ **Principe** : Toutes les modifications doivent être **non-intrusives**.
> L'app Watch doit fonctionner identiquement avec ou sans companion.

Pour supporter Data Layer de manière optionnelle, l'application Wear OS existante devra être modifiée :

### Nouveaux fichiers à créer
```
app/src/main/java/com/diabb/precioustracker/
├── datalayer/
│   ├── DataLayerRepository.kt    # Wrapper Data Layer API (OPTIONNEL)
│   ├── DataSyncListener.kt       # Écoute changements DataClient
│   ├── MessageListener.kt        # Écoute messages MessageClient
│   ├── CommandHandler.kt         # Traitement commandes entrantes
│   └── models/
│       ├── WatchCommand.kt
│       ├── WatchResponse.kt
│       └── CommandType.kt
```

### Modifications AndroidManifest
```xml
<!-- AUCUNE permission supplémentaire requise ! -->
<!-- standalone reste true, inchangé -->
<meta-data
    android:name="com.google.android.wearable.standalone"
    android:value="true" />
```

### Modifications TrackingController
```kotlin
// Ajouter support exécution commandes Data Layer (optionnel)
suspend fun executeWatchCommand(command: WatchCommand): WatchResponse {
    return when (command.type) {
        CommandType.ADD_SESSION -> handleAddSession(command.payload)
        CommandType.REMOVE_TIME -> handleRemoveTime(command.payload)
        CommandType.ADD_SPERM_TEST -> handleAddSpermTest(command.payload)
        CommandType.UPDATE_SETTINGS -> handleUpdateSettings(command.payload)
        CommandType.REQUEST_FULL_SYNC -> handleFullSync()
    }
}
```

### Nouveau : DataLayerRepository (Watch) — OPTIONNEL

> **Point critique** : Ce repository ne doit JAMAIS bloquer les opérations.
> Si Data Layer n'est pas disponible (companion absente), il doit être un no-op silencieux.

```kotlin
@Singleton
class DataLayerRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val trackingController: TrackingController
) {
    private val dataClient = Wearable.getDataClient(context)
    private val messageClient = Wearable.getMessageClient(context)

    init {
        // Écouter les messages entrants (optionnel)
        // Ne JAMAIS crasher si Data Layer indisponible
        runCatching {
            messageClient.addListener { messageEvent ->
                if (messageEvent.path == "/precious/command") {
                    val command = parseCommand(messageEvent.data)
                    val response = trackingController.executeWatchCommand(command)
                    sendResponse(messageEvent.sourceNodeId, response)
                }
            }
        }.onFailure {
            // Silent fail — companion optionnelle, pas grave
            Timber.d("Data Layer non disponible, companion optionnelle")
        }
    }

    suspend fun syncSession(session: WearSession) {
        // Optionnel : ne JAMAIS throw si Data Layer indisponible
        runCatching {
            val dataMap = DataMap.Builder()
                .putLong("started_at", session.startedAt.toEpochMilli())
                .putLong("ended_at", session.endedAt?.toEpochMilli() ?: 0L)
                .putBoolean("is_manual", session.isManual)
                .build()

            val request = PutDataRequest.create("/precious/session")
                .setData(dataMap.toByteArray())
                .setUrgent()

            dataClient.putDataItem(request).await()
        }.onFailure {
            // Silent fail — companion optionnelle
            Timber.d("Sync session échouée, companion optionnelle")
        }
    }

    private suspend fun sendResponse(nodeId: String, response: WatchResponse) {
        runCatching {
            messageClient.sendMessage(
                targetNodeId = nodeId,
                path = "/precious/response",
                data = response.toJson().toByteArray()
            ).await()
        }.onFailure {
            // Silent fail
        }
    }
}
```

### Intégration dans TrackingController (non-intrusive)

```kotlin
// Dans TrackingController, après chaque mutation :
class TrackingController @Inject constructor(
    // ... dépendances existantes ...
    private val dataLayerRepo: DataLayerRepository? = null  // OPTIONNEL
) {
    suspend fun startSession() {
        // Logique existante...
        val session = wearEngine.startSession()
        db.insert(session)

        // Sync optionnelle — ne JAMAIS bloquer
        dataLayerRepo?.syncSession(session)
    }
}
```

---

## 12. Tests Requais

| Type | Couverture |
|------|------------|
| **Unitaires** | Logique queue, validation commandes, modèles |
| **Intégration** | Communication Data Layer, sync complète |
| **UI** | Écrans Compose, navigation |
| **Security** | Validation commandes, gestion erreurs |
| **Degradation** | Fonctionnement sans companion (crucial) |

---

## 13. Principe Fondamental : Companion Optionnelle

### Garanties

| Scénario | Comportement Watch |
|----------|-------------------|
| Companion installée + connectée | Sync fonctionne |
| Companion installée + déconnectée | Watch fonctionne normalement |
| Companion non installée | Watch fonctionne normalement |
| Data Layer indisponible | Watch fonctionne normalement |
| Erreur réseau/Data Layer | Watch fonctionne normalement |

### Règles d'implémentation

1. **Ne JAMAIS throw** une exception si Data Layer échoue
2. **Toujours wrapper** les appels Data Layer dans `runCatching`
3. **Log silencieux** en cas d'échec (pas d'UI error)
4. **Ne JAMAIS bloquer** une opération utilisateur si sync échoue
5. **DataLayerRepository est nullable** dans les dépendances

```kotlin
// Pattern correct
runCatching { dataLayerRepo?.sync(data) }
    .onFailure { Timber.d("Sync optionnelle échouée") }

// Pattern INCORRECT ❌
dataLayerRepo.sync(data)  // Peut throw et breaker l'app !
```

---

## 14. Avantages de Data Layer vs BLE Custom

| Critère | BLE Custom | **Data Layer** ✅ |
|---------|-----------|-------------------|
| **Standalone** | ❌ Requiert `false` | ✅ Reste `true` |
| **Permissions** | 🔴 BLUETOOTH, BLUETOOTH_ADMIN | ✅ Aucune supplémentaire |
| **Complexité** | 🔴 Élevée | 🟢 Faible |
| **Sécurité** | 🟡 À implémenter | ✅ TLS intégré |
| **Maintenance** | 🔴 Haute | 🟢 Support Google |
| **Connectivité** | ❌ Bluetooth only | ✅ BT + WiFi auto |
| **Optionnel** | ⚠️ Difficile | ✅ Natif |

---

## 15. Stratégie de Distribution Validée

> **Décision** : Distribution sans Play Store ni Samsung Galaxy Store.
> Solution retenue : **Wear Installer via ADB over WiFi**.

### Principe

L'application companion et l'application Watch seront distribuées via des apps tierces type "Wear Installer" qui exploitent ADB over WiFi pour installer les APK directement sur la montre depuis un phone Android, sans computer ni store officiel.

```
┌─────────────────────────────────────────────────────┐
│         Distribution Wear Installer                 │
├─────────────────────────────────────────────────────┤
│                                                     │
│  📱 Phone Android                                   │
│  ├── App "Wear Installer" (tierce, open source)     │
│  ├── APK PreciousTracker Companion                  │
│  └── APK PreciousTracker Watch                      │
│         │                                           │
│         │ WiFi Local (ADB over WiFi)                │
│         │ Port 5555                                 │
│         ▼                                           │
│  ⌚ Watch Wear OS                                    │
│  ├── Mode développeur activé                        │
│  ├── ADB over WiFi activé                           │
│  └── Installation via ADB                           │
│                                                     │
└─────────────────────────────────────────────────────┘
```

### Prérequis utilisateur (Watch)

| Étape | Action |
|-------|--------|
| 1 | Activer mode développeur (tap 7x "Version du build") |
| 2 | Activer "Débogage ADB sans fil" (Wireless debugging) |
| 3 | Noter IP:port affine (ex: 192.168.1.50:37573) |
| 4 | Connecter watch et phone au même WiFi |

### Prérequis utilisateur (Phone)

| Étape | Action |
|-------|--------|
| 1 | Installer une app "Wear Installer" (ex: Wear Installer open source) |
| 2 | Télécharger les APK PreciousTracker |
| 3 | Ouvrir Wear Installer, sélectionner watch + APK |
| 4 | Lancer l'installation |

### Avantages de cette stratégie

| Avantage | Description |
|----------|-------------|
| **Gratuit** | Aucun coût de store ou compte développeur |
| **Pas de Google** | Indépendant Play Store et Play Services distribution |
| **Pas de Samsung** | Fonctionne sur toutes marques Wear OS |
| **Pas de computer** | Tout se fait depuis le phone |
| **Contrôle total** | Vous décidez des versions et de la distribution |
| **Confidentialité** | Aucune donnée transitant par un store tiers |

### Inconvénients à communiquer aux utilisateurs

| Inconvénient | Mitigation |
|--------------|------------|
| Mode développeur requis | Guide d'installation détaillé fourni |
| ADB over WiFi à activer | Instructions étape par étape |
| Même réseau WiFi requis | Note dans la documentation |
| Pas de mise à jour auto | Processus d'installation simplifié documenté |
| Surface ADB ouverte | Désactiver ADB après installation |

### Documentation utilisateur requise

Un guide d'installation complet sera fourni :
1. Activation mode développeur sur Wear OS
2. Activation ADB over WiFi
3. Installation de l'app Wear Installer sur phone
4. Processus d'installation des APK
5. Désactivation ADB après installation (sécurité)

---

## 16. Resources

- [Wear OS Data Layer Guide](https://developer.android.com/training/wearables/data-layer)
- [DataClient API](https://developer.android.com/reference/com/google/android/gms/wearable/DataClient)
- [MessageClient API](https://developer.android.com/reference/com/google/android/gms/wearable/MessageClient)
- [Wear OS Samples](https://github.com/android/wear-os-samples)
- [Play Services Wearable](https://developers.google.com/android/guides/setup)
- [Wear Installer Analysis](./WEAR_INSTALLER_ANALYSIS.md)
- [ADB over WiFi Guide](https://developer.android.com/studio/command-line/adb#wireless)

---

*Document version : 4.0 (Distribution Wear Installer Validée)*
*Dernière mise à jour : 2024*
