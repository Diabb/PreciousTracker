# Étude — Autonomie de l'application compagnon sans montre

> **Statut :** Document d'aide à la décision. Aucun code n'est modifié par cette étude.
> **Date :** 21 décembre 2026 — branche `feat/companion-app` (@ `ce8d47f`).
> **Question produit :** l'application compagnon (`:mobile`) est aujourd'hui inutilisable sans montre appairée. Or tout le monde ne possède pas de montre Wear OS. Comment rendre le compagnon autonome ?

---

## 1. Constat et état actuel

Conformément à **ADR-07** (`docs/ARCHITECTURE.md`) et à **FR-003** de la spec `001-android-companion-app` :

- `:app` (montre) est l'**unique source de vérité** : Room (`precious_v2.db`) + DataStore, `standalone = true`.
- `:mobile` (téléphone) est un **cache JSON en lecture seule** (`filesDir/companion_state_v1.json`, `LocalSnapshotStore`) **sans base Room**, alimenté par des snapshots poussés par la montre (`/precious/snapshot/v1`) et des commandes RPC (`/precious/cmd/v1`).
- Hors présence d'une montre advertissant la capability `precious_watch` à proximité (`node.isNearby == true`), le compagnon affiche l'état `WatchAppNotInstalled` et **toutes les fonctions sont inertes** : pas de saisie, pas de suivi, pas de rappels.

La spec a délibérément écarté ce chantier pour la V1 : *« Offline write queueing and multi-device conflict resolution are explicitly out of scope for V1; the watch remains the sole writable source of truth. »*

**Conséquence produit :** une personne sans montre Wear OS ne peut pas utiliser PreciousTracker du tout — ni sur téléphone, ni ailleurs. C'est une exclusion de population cible entière.

---

## 2. Contraintes à préserver (invariants durs)

Toute solution doit respecter les invariants existants (`AGENTS.md` section 1, ADR-07) :

| Invariant | Impact de l'autonomie téléphone |
|---|---|
| Zéro permission `INTERNET`, zéro SDK réseau/analytics sur `:app` **et** `:mobile` | Compatible : un Room local + AlarmManager ne nécessitent aucun réseau. À préserver absolument. |
| `android:allowBackup="false"` + `data_extraction_rules.xml` restrictifs | Compatible, à répliquer sur les nouvelles données Room du téléphone. |
| Montre 100 % autonome (`standalone = true`) | Compatible si le téléphone n'est **jamais** requis au fonctionnement de la montre. |
| Sync locale uniquement (`isNearby`, `MessageClient`/`ChannelClient`/`CapabilityClient`, `DataClient` interdit) | Compatible : la negotiation de mode et la migration réutilisent ce transport. |
| Parité EN/FR stricte, zéro emoji | S'applique aux nouveaux écrans/états. |
| Notifications `VISIBILITY_PRIVATE` | S'applique aux rappels locaux téléphone. |
| UDF stricte, mutations via contrôleur, `withContext(NonCancellable)` | S'applique au nouveau contrôleur local téléphone. |

**Invariant qui devra être amendé :** FR-003 (« la montre est l'unique source de vérité inscriptible »). Voir section 6.

---

## 3. Modèles étudiés

### Modèle A — Double maître continu (réplication bidirectionnelle)

Les deux appareils écrivent en permanence ; un protocole de synchronisation fusionne les états (last-write-wins par entité, vecteurs de révision, ou CRDT).

- **Avantages :** expérience « tout est partout, tout le temps » ; aucune notion de mode.
- **Inconvénients :**
  - Résolution de conflits sur des **données de santé** : sessions chevauchantes, intervalles de port modifiés des deux côtés, settings divergents, spermogrammes saisis en double. Chaque règle de fusion est un bug potentiel silencieux.
  - Protocole de sync à versionner, tester contre les skew de versions (rappel : la review a déjà identifié une vérification `protocolVersion` morte sur le canal commande — le terrain est glissant).
  - Complexité de test exponentielle (ordenancements, coupures réseau en plein sync, horloges divergentes).
- **Verdict :** à écarter. Le rapport complexité/risque est défavorable pour un carnet de suivi personnel.

### Modèle B — Maître conditionnel + migration unique (recommandé)

Le téléphone est **maître en local tant qu'aucune montre n'est appairée**. Dès qu'une montre `precious_watch` apparaît à proximité, une **migration unique** transfère les données du téléphone vers la montre (seed), puis le téléphone **bascule définitivement** en mode cache lecture seule (comportement actuel). Le mode est **sticky** : pas de retour en arrière automatique, donc **jamais de double maître**.

- **Avantages :**
  - **Zéro résolution de conflits continue** : il n'y a qu'un seul maître à tout instant, et la transition est une opération unique, validée, rejouable.
  - **Réutilisation massive de l'existant** (voir section 4) : le canal de seed `/precious/backup/import/v1` existe déjà, avec validation authoritative côté montre (`BackupManager`), bornage 2 MiB, gzip.
  - Préserve l'autonomie montre (ADR-07) et tous les invariants privacy.
  - Décroissance douce : l'utilisateur sans montre a une app complète ; l'utilisateur qui achète une montre plus tard retrouve ses données.
- **Inconvénients :**
  - Le téléphone doit embarquer un vrai moteur de suivi + Room + rappels (charge de dev, voir section 5).
  - Décision produit à prendre : que devient le Room local après migration (purge, archive lecture seule, ou conservation) ?
  - Un utilisateur qui utilise le téléphone seul puis appaire une montre en cours de cycle de port voit sa session active migrer — cas à traiter explicitement (voir section 7).
- **Verdict :** recommandé.

### Modèle C — Téléphone toujours maître, montre simple surface

Le téléphone possède la vérité en permanence ; la montre n'affiche que ce que le téléphone pousse.

- **Verdict :** rejeté. Casse l'invariant dur « montre 100 % autonome » (ADR-07) : un utilisateur montre sans téléphone perdrait toute fonctionnalité. C'est l'exact inverse de la promesse produit actuelle.

---

## 4. Architecture cible du modèle B

### 4.1 Negotiation de mode

Réutiliser les capabilities existantes (`WearProtocol.kt`) :

- `precious_watch` advertise par la montre (`app/src/main/res/values/wear.xml`).
- `precious_companion` advertise par le téléphone (`mobile/src/main/res/values/wear.xml`).

Le téléphone résout son mode via `CapabilityClient.getCapability("precious_watch", FILTER_REACHABLE)` + filtre `isNearby` (même pattern que `DataLayerWatchBridge.resolveConnectionState()`) :

```
NO_WATCH_DETECTED  →  MODE_LOCAL_MASTER   (Room local actif, toutes les fonctions débloquées)
WATCH_NEARBY       →  si jamais migré : MODE_MIGRATION_PENDING (propose le seed)
                      si déjà migré  : MODE_COMPANION_CACHE   (comportement actuel)
```

Règles :
- Le mode est **persisté** (DataStore) et **sticky** : une fois `MIGRATED`, le téléphone ne repasse jamais en maître local, même si la montre disparaît (sinon double maître).
- Une action utilisateur explicite « Redevenir maître local » pourrait être offerte en zone danger, avec avertissement de divergence — à débattre (défaut : ne pas l'offrir en V1 de ce chantier).

### 4.2 Port du moteur de suivi dans `:shared`

`:shared` est un module **Kotlin JVM pur** — c'est l'endroit naturel. Aujourd'hui :

- `WearEngine` (`app/.../core/domain/WearEngine.kt`) est un `object` Kotlin **pur** : fonctions statiques prenant `Instant`, `ZoneId`, et des entités. Il est portable tel quel, moyennant le déplacement des types d'entités (`WearSessionEntity`, `WearSegmentEntity`, `SessionWithSegments`, `SessionState`...) vers `shared` ou des DTO partagés.
- `TimeSource` (`app/.../core/domain/Clock.kt`) est déjà une interface (`now()`, `zoneId()`) — le téléphone injectera son `Clock` (déjà aligné sur `systemDefaultZone` depuis la PR #49).
- `SnapshotAnalytics` (shared) duplique déjà une partie de l'analytique — le port devra **fusionner les deux implémentations** en une seule source (la review a signalé des divergences de calcul : pauses inter-sessions, catch-up 48h, seuils de classification). C'est une opportunité de corriger ces bugs au passage, avec les tests multi-sessions/DST manquants.
- `TrackingController` (mutations + `syncAfterMutation`/`syncRemindersOnly` + `NonCancellable`) : la logique de mutation est portable ; les effets de bord (rappels, surfaces, sync compagnon) seront abstraits derrière des interfaces (`ReminderScheduler`, `StateChangeNotifier`) implémentées différemment par chaque app.

### 4.3 Persistance locale téléphone

- **Room** sur `:mobile` avec un schéma **miroir** de la montre : `wear_sessions`, `wear_segments`, `sperm_tests` + DataStore pour les settings.
- **Invariant AGENTS.md à répliquer :** les triggers SQLite d'unicité de session ACTIVE/PAUSED créés dans `PreciousDatabase.onCreate` devront être recréés à l'identique côté mobile, y compris dans toute future migration.
- `LocalSnapshotStore` (cache JSON) est conservé pour le mode companion ; le Room local ne vit qu'en mode maître. Les deux ne sont jamais actifs simultanément.

### 4.4 Rappels locaux téléphone

- `AlarmManager` (alarmes exactes) + notifications `VISIBILITY_PRIVATE`, calquant `ReminderCoordinator` de la montre (objectif atteint, pause prolongée, rappel matin, oubli soir).
- Pas de travail périodique de fond : uniquement des alarmes ponctuelles déclenchées par les mutations (conforme à l'esprit FR-014).
- Point produit ouvert : sur téléphone, les rappels sont-ils désirés par défaut ? (Recommandation : oui, désactivables, même réglage que la montre.)

### 4.5 Migration unique (seed montre)

Le chemin existe déjà bout en bout :

1. Le téléphone exporte son Room local au format **`BackupPayloadV1`** (format partagé, déjà utilisé par l'export montre et l'import companion).
2. Envoi via **`ChannelClient` `/precious/backup/import/v1`** (existant, gzippé, borné 2 MiB) — c'est exactement le chemin « Import Backup » actuel du compagnon.
3. La montre valide de façon **authoritative** (`BackupManager` : `schemaVersion`, plages, sane settings, transaction Room, dédup) et applique.
4. La montre pousse un snapshot frais ; le téléphone vérifie la concordance (comptages sessions/tests) **avant** de marquer `MIGRATED`.
5. En cas d'échec : rien n'est perdu (le Room local reste intact), l'utilisateur peut réessayer ou exporter un JSON de secours.

Précautions recommandées : export JSON de secours automatique avant seed, écran de confirmation listant ce qui sera transféré, mode « dry-run » (validation sans application) si le protocole d'import le permet.

### 4.6 Écrans

Les 4 écrans mobiles (`TrackerScreen`, `HistoryScreen`, `MedicalScreen`, `SettingsScreen`) sont déjà construits contre des `UiState` immutables : en mode maître, ils seront alimentés par le repository Room local au lieu du snapshot. Le bandeau de connexion gagnera un 5e état « Mode autonome (aucune montre détectée) ». Les commandes RPC sont court-circuitées par des appels locaux au contrôleur.

---

## 5. Effort estimé (indicatif, à affiner en plan spec-kit)

| Lot | Contenu | Estimation |
|---|---|---|
| 1 | Port `WearEngine` + entités + fusion avec `SnapshotAnalytics` dans `:shared`, tests unitaires (multi-sessions, DST, minuit) | 3–5 j |
| 2 | Room mobile (schéma miroir + triggers) + repository local + contrôleur local (UDF, `NonCancellable`) | 4–6 j |
| 3 | Negotiation de mode (capabilities, DataStore sticky) + 5e état de bandeau + câblage des écrans | 2–3 j |
| 4 | Rappels locaux téléphone (AlarmManager, notifications privées) + réglages | 2–3 j |
| 5 | Migration seed (export `BackupPayloadV1` depuis Room, canal existant, vérification post-seed, export de secours) | 3–4 j |
| 6 | Amendements documentaires (FR-003, ADR, AGENTS.md, PRIVACY.md, README) + spec 002 + tests d'intégration | 2–3 j |

**Total indicatif : 16–24 jours-homme**, hors allers-retours de review. Le lot 1 est le plus risqué (fusion de deux implémentations analytiques qui ont divergé).

---

## 6. Impacts documentaires requis (si le modèle B est retenu)

- **FR-003 (spec 001)** : amender « la montre est l'unique source de vérité » → « le device en mode maître est l'unique source de vérité ; le téléphone n'est maître que tant qu'aucune montre n'a été appairée ».
- **ADR-07** : conserver tel quel (il décrit la topologie montre-centrée) et ajouter un **ADR-08 « Mode maître conditionnel du compagnon »** décrivant la negotiation de mode, le caractère sticky et la migration unique.
- **AGENTS.md section 1** : ajouter la règle « jamais deux maîtres » et l'invariant des triggers SQLite répliqués sur `:mobile`.
- **PRIVACY.md section 3** : documenter que les données résident aussi sur le téléphone en mode autonome (stockage interne protégé, `allowBackup="false"`, export JSON volontaire).
- **README** : présenter le compagnon comme utilisable seul.
- **Nouvelle spec spec-kit `002-phone-autonomous-mode`** à rédiger avant tout code.

---

## 7. Risques et points ouverts

1. **Double maître accidentel** (bug de negotiation de mode) : conséquence = divergences silencieuses de données de santé. Mitigation : mode sticky persisté, tests de la machine à états, journalisation des transitions, et invariant vérifiable « un seul maître » côté protocole.
2. **Session active en cours au moment du seed** : le format `BackupPayloadV1` ne préserve pas l'état ACTIVE (la review a identifié qu'une session active exportée est réimportée COMPLETED). Décision requise : refuser le seed tant qu'une session est active, ou étendre le format (cf. review, constat M4 shared).
3. **Divergence de fuseau horaire** montre/téléphone : les sessions sont attachées à leur date de début **locale** ; un voyage avec changement de fuseau entre seed et usage peut décaler les totaux journaliers. Déjà partiellement traité par l'alignement `systemDefaultZone` (PR #49) ; à tester en scénario voyage.
4. **Perte de données à la migration** : mitigée par export de secours + vérification post-seed + Room local conservé tant que la concordance n'est pas confirmée.
5. **Batterie téléphone** : les alarmes exactes et le ticker 1 s du tracker actif ont un coût ; à mesurer (le build `staging` profilable existe pour ça).
6. **Scope** : ce chantier double la surface de test du produit. Recommandation : le découper en spec 002 indépendante, livrable séparément de la V1 compagnon.
7. **Questions produit ouvertes** :
   - Faut-il offrir un retour explicite en mode maître local après migration (zone danger) ?
   - Que faire du Room local après migration : purge, archive lecture seule, ou conservation indéfinie ?
   - Les rappels téléphone sont-ils activés par défaut ?

---

## 8. Alternatives écartées

- **Modèle A (double maître continu)** : cf. section 3 — risque inacceptable sur données de santé.
- **Modèle C (téléphone toujours maître)** : viole l'autonomie montre, invariant dur.
- **« Mode démo » en lecture seule sans montre** : ne résout pas le besoin (pas de saisie, pas de suivi) — rejecting comme faux-ami.
- **Application tierce / export manuel** : déplace le problème sans le résoudre.

---

## 9. Recommandation et prochaines étapes

1. **Décision produit** sur le modèle B et les 3 questions ouvertes de la section 7.
2. Rédaction de la **spec spec-kit `002-phone-autonomous-mode`** (user stories, FR amendés, critères de succès mesurables — dont « zero double maître » vérifiable).
3. Plan technique détaillant le lot 1 (port du moteur) en premier, car il conditionne tout le reste et corrige au passage les bugs analytiques identifiés en review.
4. Chacun des lots 2–6 livrable et reviewable indépendamment.

*Document préparé dans le cadre de la review de `feat/companion-app` — aucune modification de code associée.*
