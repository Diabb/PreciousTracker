# Instructions Techniques — Application Companion Android

> Document de référence pour la planification de l'application companion native Android pour PreciousTracker.
> Choix de planification retenu : **Wear OS Data Layer API** (officiel Google) pour la communication montre ↔ téléphone.
>
> **PRINCIPE FONDAMENTAL** : L'application companion est **OPTIONNELLE**.
> L'app Wear OS doit rester 100% autonome et fonctionnelle sans elle.
>
> **Révision des invariants du dépôt — prérequis bloquant** : le Data Layer API impose d’acter explicitement
> l’ajout de `play-services-wearable` et de réviser le positioning « 100 % hors-ligne » (`PRIVACY.md`).
> `standalone = true` et l’absence de permission `INTERNET` peuvent rester inchangés.
> Une **ADR** et cette **révision explicite** sont des **prérequis bloquants avant toute implémentation**.
> Les contraintes ne sont **pas** révisées à ce stade : ce document planifie le scénario cible conditionné
> à l'adoption de l'ADR.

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

### Invariants actuels du dépôt (révision via ADR requise)

Le Data Layer impose de réexaminer les invariants suivants (`AGENTS.md` §1, `docs/ARCHITECTURE.md` §5).
Ils restent en vigueur tant que l'ADR n'est pas adoptée ; **aucune implémentation ne doit démarrer avant**.

| Invariant actuel | Impact du Data Layer |
|------------------|----------------------|
| `standalone = true` | Métadonnée Play Store ; aucune modification technique requise, à confirmer dans l'ADR |
| Zéro permission `INTERNET` | Invariant conservable : le Data Layer n'exige pas cette permission |
| Zéro SDK réseau/analytics | Ajout de `play-services-wearable` à acter explicitement dans l'ADR |
| `allowBackup="false"` | Inchangé par le companion |
| Positioning « 100 % hors-ligne » (`PRIVACY.md`) | Le Data Layer requiert des appareils appairés via un compte Google : contradiction à trancher dans l'ADR |

### Exigences du scénario companion (conditionnées à l'ADR)

| Contrainte | Description |
|------------|-------------|
| **Données locales** | Toutes les données restent sur les appareils, pas de cloud applicatif |
| **Autonomie** | Sync événementielle ou à la demande, transfers groupés, aucun polling permanent, pas de `setUrgent()` hors action utilisateur explicite |
| **Confidentialité** | Données de santé sensibles, chiffrement via Data Layer (TLS) |
| **Optional companion** | L'app Watch fonctionne sans companion, companion est optionnelle |

---

## 2. Prérequis Critiques Data Layer

> **CONTRAINTE TECHNIQUE OBLIGATOIRE** : pour que Data Layer API fonctionne entre la montre et le téléphone,
> les deux APKs doivent partager **le même package name** (= `applicationId` Gradle) **et la même signature**
> (doc Android officielle : « The package name must match across devices. The signature of the package must
> match across devices. »).
>
> | Exigence | Détail |
> |----------|--------|
> | **Même package name (`applicationId`)** | Les deux APKs doivent avoir le même `applicationId` Gradle (ex: `com.diabb.precioustracker`) |
> | **Même clé de signature** | Les deux APKs doivent être signés avec la même keystore |
> | **Appareils appairés** | La montre Wear OS et le téléphone doivent être appairés via Google Play services (compte Google) |
>
> Sans ces conditions, DataClient et MessageClient ne communiqueront pas.
>
> **Conséquence architecturale** : le package Kotlin (namespace) peut différer (`com.diabb.precioustracker` vs `com.diabb.precioustracker.companion`), mais l'`applicationId` Gradle doit être **strictement identique**.

### Matrice applicationId / signature selon les variantes

Les variantes `debug` et `staging` de la montre conservent `applicationIdSuffix = ".debug"`
(`app/build.gradle.kts`) ; `staging` est en outre signé avec la clé debug. La matrice de communication
Data Layer est donc :

| Côté montre | Côté companion | Data Layer possible ? |
|-------------|----------------|----------------------|
| `debug` (`com.diabb.precioustracker.debug`, clé debug) | companion `debug` : même package `.debug` + même keystore debug | Oui |
| `release` (`com.diabb.precioustracker`, clé release) | companion `release` : même package + **même clé release** | Oui |
| `staging` (`com.diabb.precioustracker.debug`, clé debug) | companion `release` | **Non** (package et signature différents) |
| `staging` | companion `debug` : même package `.debug` + même clé debug | Oui |

Les suffixes `.debug` sont un invariant du projet (`AGENTS.md` §1) : **ne pas les supprimer**.
Les tests Data Layer se conduisent en configuration `debug`/`debug` ou `release`/`release`.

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
3. **Degradation gracieuse** : Si companion absente ou feature flag désactivé, Data Layer est un no-op silencieux (voir §11)
4. **Sync à la demande** : Connexion uniquement quand l'utilisateur initie une sync
5. **Command Queue** : Actions mises en file d'attente si montre indisponible (côté téléphone)
6. **Standalone préservé** : `standalone = true` reste inchangé (sous réserve de l'ADR, voir §1)
7. **Même package + signature** : Les deux APKs partagent le même package name (`applicationId` Gradle) et la même clé de signature (matrice §2)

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

> **IMPORTANT** : Dans DataClient, chaque `PutDataRequest` sur le **même path** écrase la donnée précédente. Il faut utiliser des paths uniques avec identifiant.

```
/precious/session/{sessionId}     → Sync session individuelle (path unique par session)
/precious/sperm_test/{testId}     → Sync spermogramme individuel
/precious/settings                → Sync réglages (path unique, une seule instance)
/precious/command                 → Commandes (MessageClient, pas de DataItem)
/precious/response                → Réponses aux commandes (MessageClient)
/precious/backup                  → Transferts exports JSON (ChannelClient)
/precious/full_sync               → Demande sync complète (MessageClient)
```

> **Suppression et réconciliation (obligatoire)** : les paths uniques évitent l'écrasement mais ne suffisent
> pas. Quand une session est supprimée sur la montre, son DataItem `/precious/session/{sessionId}` persiste
> indéfiniment côté téléphone. Prévoir l'un des mécanismes suivants :
> - gestion des événements `DataEvent.TYPE_DELETED` pour purger le cache local correspondant, ou
> - **resynchronisation complète** (resync) qui réconcilie le cache téléphone avec la source de vérité (montre).
> Sans cela, le téléphone affichera des sessions fantômes après suppression côté montre.

### Autonomie et consommation batterie

La synchronisation doit avoir un impact minimal sur l’autonomie de la montre et du téléphone :
- aucun polling périodique en idle ; utiliser les listeners Data Layer et une sync à la demande ou à l’ouverture ;
- grouper les mutations en un snapshot DataItem par cycle de synchronisation plutôt que multiplier les `PutDataRequest` ;
- ne pas utiliser `setUrgent()` pour une sync routinière ; le réserver aux commandes utilisateur immédiates ;
- mettre les actions hors-ligne en file d’attente avec backoff, sans retries permanents ;
- valider l’impact batterie sur appareils réels avec Android Studio Profiler ou Battery Historian.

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
    .setData(dataMap)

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
│   │   │       └── CompanionModule.kt     # Hilt module (binding conditionnel)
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
    val concentrationMillionPerMl: Double?,
    val mobilityPercent: Int?,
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
| **Authentification** | Appareils appairés (compte Google) + même package + même signature APK |
| **Validation** | Stricte côté montre pour toute commande |
| **Logs** | Aucun log des données sensibles |
| **Stockage local** | Room DB standard |

### Validation côté montre

Toute commande reçue via Data Layer doit passer par l'API réelle de `TrackingController` :

```kotlin
// Validation via l'API réelle de TrackingController (TrackingController.kt)
suspend fun validateAndExecute(command: WatchCommand): WatchResponse {
    return when (command.type) {
        CommandType.ADD_SESSION -> {
            val payload = command.payload as AddSessionPayload
            val start = Instant.ofEpochMilli(payload.startedAtEpochMs)
            val end = Instant.ofEpochMilli(payload.endedAtEpochMs)
            when {
                payload.startedAtEpochMs >= payload.endedAtEpochMs ->
                    error("Invalid range")
                trackingController.hasOverlappingWear(start, end) ->  // API réelle
                    error("Overlap detected")
                payload.startedAtEpochMs > now.toEpochMilli() ->
                    error("Future session")
                else -> {
                    trackingController.addManualSession(start, end)  // API réelle
                    success("Session added")
                }
            }
        }
        CommandType.REMOVE_TIME -> {
            // API réelle : trackingController.removeWearTime(start, end)
            ...
        }
        // ... autres types
    }
}
```

`WearEngine` est un moteur de calcul pur (sans état Android) : il n'a pas de `startSession` ;
toutes les écritures passent par `TrackingController` (`start()`, `pause()`, `resume()`, `finish()`,
`addManualSession()`, `removeWearTime()`, `hasOverlappingWear()`).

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
    // Wear OS Data Layer (OPTIONNEL — à déclarer dans gradle/libs.versions.toml, Phase 1 du plan)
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

> **Variante `debug` du companion** : pour tester en configuration `debug`, le companion doit aussi
> porter `applicationIdSuffix = ".debug"` (même package que la montre `debug` et même clé debug).
> Voir la matrice §2. Les suffixes `.debug` du projet watch sont un invariant : ne pas les supprimer.

---

## 11. Modifications Requises sur l'App Watch

> **Principe** : Toutes les modifications doivent être **non-intrusives**.
> L'app Watch doit fonctionner identiquement avec ou sans companion.

Pour supporter Data Layer de manière optionnelle, l'application Wear OS existante devra être modifiée :

### Nouveaux fichiers à créer (dans `core/datalayer/`)
```
app/src/main/java/com/diabb/precioustracker/core/datalayer/
├── DataLayerRepository.kt              # Wrapper Data Layer API (no-op si flag désactivé)
├── PreciousWearableListenerService.kt  # Service Manifest pour réceptions fiables
├── CommandHandler.kt                   # Traitement commandes entrantes
└── models/
    ├── WatchCommand.kt
    ├── WatchResponse.kt
    └── CommandType.kt
```

### Modifications AndroidManifest

> **CRITIQUE** : Il faut déclarer un `WearableListenerService` dans le Manifest pour recevoir les messages de manière fiable, même si le processus de l'app a été tué par le système.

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

### Modifications TrackingController + Hilt (binding conditionnel via feature flag)

> **CRITIQUE** : Hilt ne supporte pas de dépendance nullable dans un constructeur @Inject.
> Il faut utiliser une interface avec un **binding conditionnel complet** piloté par un
> **feature flag explicite** (choix produit acté par l'ADR).

```kotlin
// 1. Interface pour la sync optionnelle
interface CompanionSync {
    suspend fun syncSession(session: WearSessionEntity)
    suspend fun syncSpermTest(test: SpermTestEntity)
    suspend fun syncSettings(settings: AppSettings)
}

// 2. Implémentation no-op par défaut (quand le feature flag est désactivé)
@Singleton
class NoOpCompanionSync @Inject constructor() : CompanionSync {
    override suspend fun syncSession(session: WearSessionEntity) { /* no-op */ }
    override suspend fun syncSpermTest(test: SpermTestEntity) { /* no-op */ }
    override suspend fun syncSettings(settings: AppSettings) { /* no-op */ }
}

// 3. Implémentation Data Layer (quand le feature flag est activé)
@Singleton
class DataLayerCompanionSync @Inject constructor(
    @ApplicationContext context: Context
) : CompanionSync {
    private val dataClient = Wearable.getDataClient(context)

    override suspend fun syncSession(session: WearSessionEntity) {
        runCatching {
            val dataMap = DataMap.Builder()
                .putLong("started_at", session.startedAt.toEpochMilli())
                .putLong("ended_at", session.endedAt?.toEpochMilli() ?: 0L)
                .putBoolean("is_manual", session.isManual)
                .build()
            // Path UNIQUE par session pour éviter écrasement
            val path = "/precious/session/${session.id}"
            val request = PutDataRequest.create(path)
                .setData(dataMap)
            dataClient.putDataItem(request).await()
        }.onFailure { Timber.d("Sync optionnelle échouée") }
    }

    override suspend fun syncSpermTest(test: SpermTestEntity) { /* similaire */ }
    override suspend fun syncSettings(settings: AppSettings) { /* similaire */ }
}

// 4. Feature flag explicite + binding conditionnel COMPLET
// Le flag doit être lu de façon synchrone (BuildConfig ou cache local).
@Module
@InstallIn(SingletonComponent::class)
object CompanionSyncModule {
    @Provides
    @Singleton
    fun provideCompanionSync(
        flag: CompanionSyncFeatureFlag,
        dataLayerSync: DataLayerCompanionSync,
        noOpSync: NoOpCompanionSync
    ): CompanionSync =
        if (flag.isEnabled) dataLayerSync else noOpSync
}

// 5. Intégration dans le TrackingController existant :
// injecter CompanionSync et synchroniser après les mutations via start(), pause(),
// resume(), finish(), addManualSession(), removeWearTime() et addSpermTest().
```

Le feature flag `CompanionSyncFeatureFlag.isEnabled` doit être lu de façon synchrone dans le module Hilt ; ne pas y lire une Flow DataStore en suspens.

### WearableListenerService (réception fiable)

```kotlin
// Service déclaré dans le Manifest pour réception fiable même si processus tué.
// Les traitements sont lancés dans une coroutine.
@AndroidEntryPoint
class PreciousWearableListenerService : WearableListenerService() {

    @Inject lateinit var commandHandler: CommandHandler

    // Scope lié au cycle de vie du Service : annulé dans onDestroy().
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path.startsWith("/precious/command")) {
            serviceScope.launch {
                val command = parseCommand(messageEvent.data)
                val response = commandHandler.execute(command)
                sendResponse(messageEvent.sourceNodeId, response)
            }
        }
    }

    override fun onDataChanged(dataEventBuffer: DataEventBuffer) {
        // Gérer les changements de données si nécessaire
    }

    override fun onDestroy() {
        serviceScope.cancel() // annule les coroutines en cours à la destruction du service
        super.onDestroy()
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
| **Signature** | Matrice debug/debug et release/release (même package + même clé) ; staging ne communique pas avec un companion release (voir §2) |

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
5. **Utiliser une interface + feature flag explicite + binding conditionnel complet** plutôt qu'une dépendance nullable avec Hilt (voir §11)
6. **Gérer la suppression/réconciliation** : `TYPE_DELETED` ou resync complète (voir §4)

```kotlin
// Pattern correct (interface + binding conditionnel via feature flag)
companionSync.sync(data)  // no-op si flag désactivé, jamais null

// Pattern INCORRECT (nullable avec Hilt — ne compile pas)
dataLayerRepo?.sync(data)  // Hilt ne supporte pas les dépendances nullables
```

---

## 14. Avantages de Data Layer vs BLE Custom

| Critère | BLE Custom | **Data Layer** |
|---------|------------|----------------|
| **Standalone** | Sans effet : `standalone` est une métadonnée Play Store, indépendante du transport | Reste `true` |
| **Permissions** | BLUETOOTH, BLUETOOTH_ADMIN | Aucune supplémentaire |
| **Complexité** | Élevée | Faible |
| **Sécurité** | À implémenter | TLS intégré |
| **Maintenance** | Haute | Support Google |
| **Connectivité** | Bluetooth only | BT + WiFi auto |
| **Contrainte signature** | Aucune | Même package (applicationId) + même clé requis |

---

## 15. Stratégie de Distribution (choix de planification)

> **Décision** : Distribution sans Play Store ni Samsung Galaxy Store.
> Solution retenue : **Wear Installer via ADB over WiFi pour la montre uniquement**.
>
> **Indépendance avec l'ADR Data Layer** : cette stratégie d'installation est applicable même si
> l'ADR (§1) n'est pas adoptée — il s'agit d'installer l'APK watch, sans synchro Data Layer.

### Principe de distribution

| Appareil | Méthode d'installation |
|----------|------------------------|
| **📱 Téléphone Android** | Installation directe de l'APK companion (téléchargement + install standard Android) |
| **⌚ Montre Wear OS** | Via app "Wear Installer" qui pousse l'APK watch via ADB over WiFi |

> **Clarification** : Wear Installer ne sert QU'À installer sur la montre.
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
│  │         │ Ports dynamiques + code d'appairage    │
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
| 3 | Noter l'adresse IP, le **port d'appairage** et le **port de connexion** affichés (deux ports distincts sur Android 11+, ex: 192.168.1.50:37573 et 192.168.1.50:39811) |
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

### Appairage ADB sans fil (modèle Android 11+ / wireless debugging)

> **IMPORTANT** : sur Android 11+ (modèle « wireless debugging »), la montre affiche **deux ports distincts** :
> un **port d'appairage** (utilisé par `adb pair`) et un **port de connexion** (utilisé par `adb connect`).
> Ne pas réutiliser le port d'appairage pour la connexion. Selon la version de Wear OS de l'appareil,
> l'ancien modèle « Debug over Wi-Fi » (ADB TCP réseau, souvent port 5555) peut aussi être proposé :
> **vérifier les options affichées sur la montre**, les comportements étant version-dépendants.

```
Processus d'appairage (modèle Android 11+) :
1. Sur la montre : Activer "Débogage ADB sans fil"
   → La montre affiche : IP + port d'appairage (ex: 192.168.1.50:37573)
   → La montre affiche : IP + port de connexion (ex: 192.168.1.50:39811)
   → La montre affiche : Code d'appairage (ex: 123456)

2. Sur le téléphone (via Wear Installer ou adb) :
   → adb pair 192.168.1.50:37573     (port d'appairage)
   → Entrer le code : 123456
   → Appairage réussi

3. Connexion :
   → adb connect 192.168.1.50:39811  (port de connexion, distinct du port d'appairage)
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
2. Activation ADB sans fil + notation IP, ports et code d'appairage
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
- [Data Layer — package name et signature requis](https://developer.android.com/training/wearables/data/overview)

---

*Document version : 6.1 (corrections PR #48 : prérequis ADR, API TrackingController réelle, matrice applicationId/signature, réconciliation Data Layer, feature flag Hilt, coroutines, ADB sans fil, autonomie minimale)*
*Dernière mise à jour : 2026*
