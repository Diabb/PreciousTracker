# Instructions Techniques — Application Companion Android

> Document de référence pour le développement de l'application companion native Android pour PreciousTracker.
> Utilise **Wear OS Data Layer API** (officiel Google) pour la communication montre ↔ téléphone.
>
> ⚠️ **PRINCIPE FONDAMENTAL** : L'application companion est **OPTIONNELLE**.
> L'app Wear OS doit rester 100% autonome et fonctionnelle sans elle.

---

## 1. Vision du Projet

### Objectif
Développer une application companion Android native **optionnelle** qui permet de :
- Visualiser les données de suivi en interface riche (graphiques, calendriers)
- Éditer les sessions passées (ajout/retrait de temps)
- Gérer les spermogrammes
- Exporter/importer des sauvegardes JSON

### Principe fondamental
> **L'application Wear OS existante doit continuer à fonctionner parfaitement sans l'application companion.**
> La companion est un bonus, pas une nécessité. L'utilisateur peut choisir de ne pas l'installer.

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

## 2. Prérequis Critiques Data Layer

> ⚠️ **CONTRAINTE TECHNIQUE OBLIGATOIRE** : Pour que DataLayer API fonctionne entre la montre et le téléphone, les deux APKs doivent partager :
>
> | Exigence | Détail |
> |----------|--------|
> | **Même `applicationId`** | Les deux modules Gradle doivent avoir le même `applicationId` (ex: `com.diabb.precioustracker`) |
> | **Même clé de signature** | Les deux APKs doivent être signés avec la même keystore |
> | **Même compte Google** | La montre et le téléphone doivent être associés au même compte Google |
>
> Sans ces trois conditions, DataClient et MessageClient ne communiqueront pas.
>
> **Conséquence architecturale** : Le package Kotlin peut différer (`com.diabb.precioustracker` vs `com.diabb.precioustracker.companion`), mais l'`applicationId` Gradle doit être **strictement identique**.

---

## 3. Architecture Cible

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
│  │  │  core/datalayer/ (OPTIONNEL)                │   │   │
│  │  │  • WearableListenerService (Manifest)       │   │   │
│  │  │  • DataLayerRepository (no-op si absent)    │   │   │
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
│  │  • core/datalayer/ (même structure)                 │   │
│  │  • Room DB (cache local)                            │   │
│  │  • Dashboard & graphiques                           │   │
│  │  • Historique & calendrier                          │   │
│  │  • Édition sessions passées                         │   │
│  │  • Gestion spermogrammes                            │   │
│  │  • Export/Import JSON (via ChannelClient)           │   │
│  │  • Command Queue (actions en attente)               │   │
│  └─────────────────────────────────────────────────────┘   │
└─────────────────────────────────────────────────────────────┘
```

### Principes architecturaux
1. **Montre = source de vérité** : Tous les calculs et validations restent sur la montre
2. **Companion optionnelle** : L'app Watch fonctionne sans companion, sync est un bonus
3. **Degradation gracieuse** : Si companion absente, Data Layer est un no-op silencieux
4. **Sync à la demande** : Connexion uniquement quand l'utilisateur initie une sync
5. **Command Queue** : Actions mises en file d'attente si montre indisponible (côté téléphone)
6. **Standalone préservé** : `standalone = true` reste inchangé
7. **Même applicationId** : Les deux APKs partagent le même applicationId Gradle et la même signature

---

## 4. Wear OS Data Layer API (Optionnel)

### APIs Utilisées

| API | Usage | Obligatoire ? |
|-----|-------|---------------|
| **DataClient** | Sync données | ❌ Optionnel |
| **MessageClient** | Commandes | ❌ Optionnel |
| **ChannelClient** | Gros transferts (exports JSON) | ❌ Optionnel |
| **NodeClient** | Découverte | ❌ Optionnel |

> **Note** : toutes ces APIs sont optionnelles. Si la companion n'est pas installée ou si Data Layer n'est pas disponible, l'app Watch continue de fonctionner normalement.

### Paths (chemins de communication)

> ⚠️ **IMPORTANT** : Dans DataClient, chaque `PutDataRequest` sur le **même path** écrase la donnée précédente. Il faut utiliser des paths uniques avec identifiant.

```
/precious/session/{sessionId}     → Sync session individuelle (path unique par session)
/precious/sperm_test/{testId}     → Sync spermogramme individuel
/precious/settings                → Sync réglages (path unique, une seule instance)
/precious/command                 → Commandes (MessageClient, pas de DataItem)
/precious/response                → Réponses aux commandes (MessageClient)
/precious/backup                  → Transferts exports JSON (ChannelClient)
/precious/full_sync               → Demande sync complète (MessageClient)
```

### Format des Messages

```kotlin
// Message envoyé téléphone → montre (command)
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

// Réponse envoyée montre → téléphone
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

### DataMap pour sync de données (path unique requis)

```kotlin
// Sur la montre : envoyer une session (optionnel, no-op si companion absente)
// ⚠️ Le path doit être UNIQUE par session pour éviter l'écrasement
val dataMap = DataMap.Builder()
    .putLong("started_at", session.startedAt.toEpochMilli())
    .putLong("ended_at", session.endedAt?.toEpochMilli() ?: 0L)
    .putBoolean("is_manual", session.isManual)
    .putString("state", session.state.name)
    .build()

// Path unique : /precious/session/{sessionId}
val path = "/precious/session/${session.id}"
val request = PutDataRequest.create(path)
    .setData(dataMap.toByteArray())
    .setUrgent()

// Ne JAMAIS throw si Data Layer indisponible
runCatching { dataClient.putDataItem(request).await() }
    .onFailure { /* silent fail, companion optionnelle */ }
```

---

## 5. Structure du Projet Companion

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
│   │   │   │   ├── PreciousWearableListenerService.kt  # Service Manifest
│   │   │   │   └── models/                # Modèles Data Layer
│   │   │   └── di/
│   │   │       └── CompanionModule.kt     # Hilt module (binding no-op)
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

## 6. Base de Données Locale (Téléphone)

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

## 7. Flux de Synchronisation

### Scénario 1 : Sync à la demande (montre disponible, companion installée)

```
┌─────────┐   Data Layer   ┌─────────┐   Data Layer   ┌─────────┐
│ Téléphone│───────────────▶│  Montre │◀───────────────│ Téléphone│
│          │                │         │                │          │
│ User     │  1. Send cmd   │ Validate│  4. Response   │ Update   │
│ taps     │───────────────▶│  cmd    │◀───────────────│   UI     │
│ "Sync"   │                │         │                │          │
└─────────┘                └─────────┘                └─────────┘
     │                          │                          │
     │  2. MessageClient.send() │  3. Save to DB           │  5. Done
     │─────────────────────────▶│─────────────────────────▶│
     │                          │                          │
```

### Scénario 2 : Montre indisponible (queue côté téléphone)

```
┌─────────┐                    ┌─────────┐
│ Téléphone│                   │  Montre │
│          │                   │         │
│ User     │  1. Add to queue  │         │
│ taps     │──────────────────▶│  (local)│
│ "Save"   │   (Room DB)       │         │
│          │                   │         │
│ Message: │                   │         │
│ "En     │                   │         │
│ attente"│                   │         │
└─────────┘                   └─────────┘
                                     ▲
                                     │ Montre reconnectée
                                     │
┌─────────┐   Data Layer   ┌─────────┐  │
│ Téléphone│───────────────▶│  Montre │──┘
│ Process  │  2. Sync queue │         │
│ queue    │───────────────▶│         │
└─────────┘                └─────────┘
```

### Scénario 3 : Companion absente (comportement normal)

```
┌─────────┐                    ┌─────────┐
│ Téléphone│                   │  Montre │
│          │                   │         │
│ (pas    │                   │ User    │
│  d'app) │                   │ utilise │
│         │                   │ la montre│
│         │                   │         │
│         │                   │ ✅ Tout  │
│         │                   │ fonctionne│
│         │                   │ sans     │
│         │                   │ companion│
└─────────┘                   └─────────┘
```

---

## 8. Sécurité

### Exigences
| Mesure | Implémentation |
|--------|----------------|
| **Chiffrement** | TLS via Google Play Services Data Layer |
| **Authentification** | Même compte Google sur les deux appareils + même signature APK |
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

## 9. Interface Utilisateur

### Écrans principaux (App Companion)

| Écran | Description | Actions |
|-------|-------------|---------|
| **Dashboard** | Anneau progression, streak, objectif jour | Vue seule |
| **Historique** | Calendrier, graphiques 7/30/90j | Vue + filtre |
| **Ajouter Session** | Sélection date/heure, validation | Écriture (via Data Layer) |
| **Retirer Temps** | Sélection plage à retirer | Écriture (via Data Layer) |
| **Médical** | Liste spermogrammes, courbe, échéance | Vue + ajout |
| **Réglages** | Objectif, rappels, sync | Lecture + écriture |
| **Data** | Export/Import JSON (via ChannelClient) | Fichier local |
| **Sync** | Statut connexion, file d'attente | Action manuelle |

### Indicateurs d'état sync

| Icône | Signification |
|-------|---------------|
| 🟢 Connecté | Montre disponible, prêt à sync |
| 🟡 En attente | Actions en file d'attente |
| 🔴 Hors ligne | Montre indisponible |
| 🔄 Sync... | Synchronisation en cours |

---

## 10. Dépendances Requises

> **Versions alignées avec le projet Watch actuel** (voir `gradle/libs.versions.toml`) :

### App Watch (modifications minimales)
```kotlin
// build.gradle.kts (app watch)
dependencies {
    // Wear OS Data Layer (OPTIONNEL)
    implementation("com.google.android.gms:play-services-wearable:19.0.0")

    // Existantes (inchangées — voir gradle/libs.versions.toml)
    implementation(libs.room.runtime)
    implementation(libs.hilt.android)
    // ... etc
}
```

### App Companion (nouveau projet)
```kotlin
// build.gradle.kts (companion app)
// ⚠️ applicationId DOIT être identique à l'app Watch pour Data Layer
android {
    defaultConfig {
        applicationId = "com.diabb.precioustracker"  // IDENTIQUE à la watch
        // Le namespace Kotlin peut différer :
        namespace = "com.diabb.precioustracker.companion"
    }
}

dependencies {
    // Wear OS Data Layer
    implementation("com.google.android.gms:play-services-wearable:19.0.0")

    // Room (même version que watch — libs.versions.toml)
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // Hilt (même version que watch)
    implementation("com.google.dagger:hilt-android:2.61")
    ksp("com.google.dagger:hilt-compiler:2.61")

    // Compose (même BOM que watch)
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")

    // Navigation 3 (même que watch — pas navigation-compose)
    implementation("androidx.navigation3:navigation3-runtime:1.2.2")
    implementation("androidx.navigation3:navigation3-ui:1.2.2")

    // Serialization (même version que watch)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
}
```

---

## 11. Modifications Requises sur l'App Watch

> ⚠️ **Principe** : Toutes les modifications doivent être **non-intrusives**.
> L'app Watch doit fonctionner identiquement avec ou sans companion.

Pour supporter Data Layer de manière optionnelle, l'application Wear OS existante devra être modifiée :

### Nouveaux fichiers à créer (dans `core/datalayer/`)
```
app/src/main/java/com/diabb/precioustracker/core/datalayer/
├── DataLayerRepository.kt              # Wrapper Data Layer API (no-op si absent)
├── PreciousWearableListenerService.kt  # Service Manifest pour receipts fiable
├── DataSyncListener.kt                 # Écoute changements DataClient
├── MessageListener.kt                  # Écoute messages MessageClient
├── CommandHandler.kt                   # Traitement commandes entrantes
└── models/
    ├── WatchCommand.kt
    ├── WatchResponse.kt
    └── CommandType.kt
```

### Modifications AndroidManifest

> ⚠️ **CRITIQUE** : Il faut déclarer un `WearableListenerService` dans le Manifest pour recevoir les messages de manière fiable, même si le processus de l'app a été tué par le système.

```xml
<!-- standalone reste true, inchangé -->
<meta-data
    android:name="com.google.android.wearable.standalone"
    android:value="true" />

<!-- Service pour réception fiable des messages Data Layer -->
<service
    android:name=".core.datalayer.PreciousWearableListenerService"
    android:exported="true">
    <intent-filter>
        <action android:name="com.google.android.gms.wearable.MESSAGE_RECEIVED" />
        <data android:scheme="wear" android:host="*" android:pathPrefix="/precious/command" />
    </intent-filter>
    <intent-filter>
        <action android:name="com.google.android.gms.wearable.DATA_CHANGED" />
        <data android:scheme="wear" android:host="*" />
    </intent-filter>
</service>
```

### Modifications TrackingController + Hilt (binding no-op)

> ⚠️ **CRITIQUE** : Hilt ne supporte pas de dépendance nullable dans un constructeur @Inject.
> Il faut utiliser une interface avec binding no-op par défaut.

```kotlin
// 1. Interface pour la sync optionnelle
interface CompanionSync {
    suspend fun syncSession(session: WearSession)
    suspend fun syncSpermTest(test: SpermTestEntity)
    suspend fun syncSettings(settings: AppSettings)
}

// 2. Implémentation no-op par défaut (quand companion absente)
@Singleton
class NoOpCompanionSync @Inject constructor() : CompanionSync {
    override suspend fun syncSession(session: WearSession) { /* no-op */ }
    override suspend fun syncSpermTest(test: SpermTestEntity) { /* no-op */ }
    override suspend fun syncSettings(settings: AppSettings) { /* no-op */ }
}

// 3. Implémentation Data Layer (quand companion présente)
@Singleton
class DataLayerCompanionSync @Inject constructor(
    @ApplicationContext context: Context
) : CompanionSync {
    private val dataClient = Wearable.getDataClient(context)

    override suspend fun syncSession(session: WearSession) {
        runCatching {
            val dataMap = DataMap.Builder()
                .putLong("started_at", session.startedAt.toEpochMilli())
                .putLong("ended_at", session.endedAt?.toEpochMilli() ?: 0L)
                .putBoolean("is_manual", session.isManual)
                .build()
            // Path UNIQUE par session pour éviter écrasement
            val path = "/precious/session/${session.id}"
            val request = PutDataRequest.create(path)
                .setData(dataMap.toByteArray())
                .setUrgent()
            dataClient.putDataItem(request).await()
        }.onFailure { Timber.d("Sync optionnelle échouée") }
    }

    override suspend fun syncSpermTest(test: SpermTestEntity) { /* similaire */ }
    override suspend fun syncSettings(settings: AppSettings) { /* similaire */ }
}

// 4. Module Hilt avec binding conditionnel
@Module
@InstallIn(SingletonComponent::class)
object CompanionSyncModule {
    @Provides
    @Singleton
    fun provideCompanionSync(
        dataLayerSync: DataLayerCompanionSync,
        noOpSync: NoOpCompanionSync
    ): CompanionSync {
        // Logique pour choisir l'implémentation active
        // Par défaut : no-op (companion optionnelle)
        return noOpSync
        // TODO: detector la présence de companion et retourner dataLayerSync si présente
    }
}

// 5. TrackingController utilise l'interface (JAMAIS nullable)
class TrackingController @Inject constructor(
    // ... dépendances existantes ...
    private val companionSync: CompanionSync  // Jamais null, no-op par défaut
) {
    suspend fun startSession() {
        val session = wearEngine.startSession()
        db.insert(session)
        companionSync.syncSession(session)  // no-op si companion absente
    }
}
```

### WearableListenerService (réception fiable)

```kotlin
// Service déclaré dans le Manifest pour réception fiable même si processus tué
@AndroidEntryPoint
class PreciousWearableListenerService : WearableListenerService() {

    @Inject lateinit var commandHandler: CommandHandler

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == "/precious/command") {
            val command = parseCommand(messageEvent.data)
            val response = runBlocking { commandHandler.execute(command) }
            sendResponse(messageEvent.sourceNodeId, response)
        }
    }

    override fun onDataChanged(dataEventBuffer: DataEventBuffer) {
        // Gérer les changements de données si nécessaire
    }

    private fun sendResponse(nodeId: String, response: WatchResponse) {
        runCatching {
            Wearable.getMessageClient(this).sendMessage(
                nodeId,
                "/precious/response",
                response.toJson().toByteArray()
            )
        }
    }
}
```

---

## 12. Tests Requis

| Type | Couverture |
|------|------------|
| **Unitaires** | Logique queue, validation commandes, modèles |
| **Intégration** | Communication Data Layer, sync complète |
| **UI** | Écrans Compose, navigation |
| **Sécurité** | Validation commandes, gestion erreurs |
| **Degradation** | Fonctionnement sans companion (crucial) |
| **Signature** | Vérification même applicationId + même clé entre APKs |

---

## 13. Principe Fondamental : Companion Optionnelle

### Garanties

| Scénario | Comportement Montre |
|----------|---------------------|
| Companion installée + connectée | Sync fonctionne |
| Companion installée + déconnectée | Montre fonctionne normalement |
| Companion non installée | Montre fonctionne normalement |
| Data Layer indisponible | Montre fonctionne normalement |
| Erreur réseau/Data Layer | Montre fonctionne normalement |

### Règles d'implémentation

1. **Ne JAMAIS throw** une exception si Data Layer échoue
2. **Toujours wrapper** les appels Data Layer dans `runCatching`
3. **Log silencieux** en cas d'échec (pas d'UI error)
4. **Ne JAMAIS bloquer** une opération utilisateur si sync échoue
5. **Utiliser une interface + binding no-op** plutôt qu'une dépendance nullable avec Hilt

```kotlin
// Pattern correct (interface + no-op)
companionSync.sync(data)  // no-op si companion absente, jamais null

// Pattern INCORRECT ❌ (nullable avec Hilt — ne compile pas)
dataLayerRepo?.sync(data)  // Hilt ne supporte pas les dépendances nullables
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
| **Contrainte signature** | ❌ Aucune | ⚠️ Même applicationId + clé requis |

---

## 15. Stratégie de Distribution Validée

> **Décision** : Distribution sans Play Store ni Samsung Galaxy Store.
> Solution retenue : **Wear Installer via ADB over WiFi pour la montre uniquement**.

### Principe de distribution

| Appareil | Méthode d'installation |
|----------|------------------------|
| **📱 Téléphone Android** | Installation directe de l'APK companion (téléchargement + install standard Android) |
| **⌚ Montre Wear OS** | Via app "Wear Installer" qui pousse l'APK watch via ADB over WiFi |

> ⚠️ **Clarification** : Wear Installer ne sert QU'À installer sur la montre.
> L'APK companion s'installe directement sur le téléphone Android comme n'importe quelle app.

```
┌─────────────────────────────────────────────────────┐
│         Distribution                                │
├─────────────────────────────────────────────────────┤
│                                                     │
│  📱 Téléphone Android                               │
│  ├── APK Companion → installation directe           │
│  │   (téléchargement + install Android standard)    │
│  │                                                   │
│  ├── App "Wear Installer" (tierce, open source)     │
│  │   └── Pousse APK Watch via ADB over WiFi         │
│  │         │                                        │
│  │         │ WiFi Local (ADB sans fil)              │
│  │         │ Port dynamique + code d'appairage      │
│  │         ▼                                        │
│  └──────► ⌚ Montre Wear OS                          │
│       ├── Mode développeur activé                   │
│       ├── ADB sans fil activé + appairé             │
│       └── Installation via ADB                      │
│                                                     │
└─────────────────────────────────────────────────────┘
```

### Prérequis utilisateur (Montre Wear OS)

| Étape | Action |
|-------|--------|
| 1 | Activer mode développeur (tap 7x "Version du build") |
| 2 | Activer "Débogage ADB sans fil" (Wireless debugging) |
| 3 | Noter l'adresse IP **et le port d'appairage** affichés (ex: 192.168.1.50:37573) |
| 4 | Noter le **code d'appairage** affiché (6 chiffres) |
| 5 | Connecter montre et téléphone au même WiFi |

### Prérequis utilisateur (Téléphone Android)

| Étape | Action |
|-------|--------|
| 1 | Installer l'APK companion directement (téléchargement + installation Android standard) |
| 2 | Installer une app "Wear Installer" (open source, pour pousser l'APK watch) |
| 3 | Dans Wear Installer : saisir l'IP + port d'appairage de la montre |
| 4 | Saisir le code d'appairage affiché sur la montre |
| 5 | Sélectionner l'APK watch et lancer l'installation |

### Appairage ADB sans fil (Wear OS 3+ / Android 11+)

> ⚠️ **IMPORTANT** : Sur les versions récentes de Wear OS, le port ADB sans fil est **dynamique** et nécessite un **code d'appairage**.
> Le port fixe 5555 n'est plus utilisé.

```
Processus d'appairage :
1. Sur la montre : Activer "Débogage ADB sans fil"
   → La montre affiche : IP:PORT (ex: 192.168.1.50:37573)
   → La montre affiche : Code d'appairage (ex: 123456)

2. Sur le téléphone (via Wear Installer ou adb) :
   → adb pair 192.168.1.50:37573
   → Entrer le code : 123456
   → Appairage réussi

3. Connexion :
   → adb connect 192.168.1.50:37573 (ou le port affiché)
   → Installation de l'APK
```

### Avantages de cette stratégie

| Avantage | Description |
|----------|-------------|
| **Gratuit** | Aucun coût de store ou compte développeur |
| **Pas de Google Play** | Indépendant de la distribution Play Store |
| **Pas de Samsung** | Fonctionne sur toutes marques Wear OS |
| **Pas de computer** | Tout se fait depuis le téléphone |
| **Contrôle total** | Vous décidez des versions et de la distribution |
| **Confidentialité** | Aucune donnée transitant par un store tiers |

### Inconvénients à communiquer aux utilisateurs

| Inconvénient | Mitigation |
|--------------|------------|
| Mode développeur requis | Guide d'installation détaillé fourni |
| ADB sans fil + appairage requis | Instructions étape par étape avec codes |
| Même réseau WiFi requis | Note dans la documentation |
| Pas de mise à jour auto | Processus d'installation simplifié documenté |
| Surface ADB ouverte | Désactiver ADB après installation |
| Même signature requise | Fournir les APKs signés avec la même clé |

### Documentation utilisateur requise

Un guide d'installation complet sera fourni :
1. Activation mode développeur sur Wear OS
2. Activation ADB sans fil + notation IP, port et code d'appairage
3. Installation directe de l'APK companion sur le téléphone
4. Installation de Wear Installer et appairage ADB sans fil
5. Installation de l'APK watch via Wear Installer
6. Désactivation ADB après installation (sécurité)

---

## 16. Resources

- [Wear OS Data Layer Guide](https://developer.android.com/training/wearables/data-layer)
- [DataClient API](https://developer.android.com/reference/com/google/android/gms/wearable/DataClient)
- [MessageClient API](https://developer.android.com/reference/com/google/android/gms/wearable/MessageClient)
- [WearableListenerService](https://developer.android.com/reference/com/google/android/gms/wearable/WearableListenerService)
- [Wear OS Samples](https://github.com/android/wear-os-samples)
- [Play Services Wearable](https://developers.google.com/android/guides/setup)
- [Wear Installer Analysis](./WEAR_INSTALLER_ANALYSIS.md)
- [ADB sans fil (Wireless debugging)](https://developer.android.com/studio/command-line/adb#wireless)
- [Data Layer — même signature requis](https://developer.android.com/training/wearables/data-layer#cas)

---

*Document version : 5.0 (Corrections review Gemini)*
*Dernière mise à jour : 2026*
