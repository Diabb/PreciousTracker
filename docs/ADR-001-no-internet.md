# ADR-001 : Aucune permission INTERNET — architecture 100 % hors-ligne

- **Statut** : Accepté (depuis v2.0.0)
- **Date** : 2026-12-12
- **Décideurs** : Mainteneur du projet

## Contexte

PreciousTracker stocke des données de santé intime (port d'anneau contraceptif, résultats de spermogrammes). Ces données ne doivent en aucun cas transiter par un serveur tiers, un analytics, un crash reporter cloud ou tout SDK réseau.

## Décision

L'application **ne déclare aucune permission `android.permission.INTERNET`** dans son `AndroidManifest.xml` et n'embarque **aucune dépendance réseau** (pas de Retrofit, OkHttp, Firebase, Sentry, etc.).

Toutes les données sont stockées localement :
- Room (`precious_v2.db`) pour les sessions et tests médicaux.
- DataStore (`precious_v2_prefs`) pour les réglages.
- Export/import JSON manuel via MediaStore (borné à 2 Mo).

La sauvegarde cloud est désactivée (`android:allowBackup="false"` + `data_extraction_rules.xml` restrictif).

## Conséquences

### Positives
- **Confidentialité absolue** : aucune fuite de données possible, même par bug ou dépendance compromise.
- **Conformité RGPD simplifiée** : pas de traitement côté serveur, pas de DPO requis pour des données cloud.
- **Fonctionnement garanti** dans tous les environnements (avion, zones sans réseau).
- **Audit de sécurité trivial** : il suffit de vérifier l'absence de `INTERNET` dans le manifeste.

### Négatives
- Pas de télémétrie d'erreurs (les crashs ne sont pas remontés automatiquement).
- Pas de mise à jour automatique de l'application (distribution manuelle via GitHub Releases).
- Pas de sauvegarde cloud automatique (l'utilisateur doit exporter manuellement).

### Mitigations
- LeakCanary (opt-in via `-PenableLeakCanary=true`) pour le debug local.
- Timber en debug uniquement (`BuildConfig.DEBUG`).
- Export JSON manuel pour la sauvegarde/restauration.

## Alternatives rejetées

| Alternative | Pourquoi rejetée |
|---|---|
| Analytics anonymisés (Firebase, Matomo) | Toute donnée envoyée à un tiers viole la promesse de confidentialité absolue. |
| Crash reporting (Sentry, Bugsnag) | Nécessite INTERNET ; les données de santé ne doivent pas quitter l'appareil. |
| Mise à jour in-app (Play App Update API) | Nécessite INTERNET ; la distribution se fait via GitHub Releases. |

## Références

- `AndroidManifest.xml` — aucune permission INTERNET déclarée.
- `PRIVACY.md` — politique de confidentialité publique.
- `SECURITY.md` — garanties d'architecture.
- `AGENTS.md` — contrainte non négociable.
