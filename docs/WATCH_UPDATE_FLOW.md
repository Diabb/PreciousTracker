# Cadrage — Mise à jour de l'app montre par transfert local (sans INTERNET)

> **Statut :** Note de cadrage pour décision produit/technique. Aucun code modifié.
> **Date :** 21 décembre 2026 — branche `feat/companion-app` (@ `ce8d47f`).
> **Question :** une fois l'app installée sur la montre, peut-elle se mettre à jour « seule », par exemple en recevant l'APK poussé par le téléphone ?

---

## 1. Réponse courte

- **100 % automatique : impossible** hors Play Store ou device owner/MDM. La permission `INSTALL_PACKAGES` est privilégiée système ; toute installation d'APK par une app tierce passe par le `PackageInstaller` système qui **exige une confirmation utilisateur**.
- **Une confirmation sur la montre : oui, réalisable dans les invariants actuels.** Le transfert de l'APK emprunte le Data Layer **local** (`ChannelClient`, `isNearby`) — aucun socket INTERNET des deux côtés. C'est l'utilisateur qui fait le réseau (téléchargement de l'APK dans son navigateur), hors des apps.
- **La taille n'est pas un blocage** : la borne de 2 MiB est une constante de protocole auto-imposée, pas une limite du transport. Voir section 4.

## 2. Flow cible

```
1. L'utilisateur télécharge l'APK wear de la release sur son téléphone
   (navigateur — action humaine, hors applications)
   ↓
2. Compagnon : écran « Mettre à jour la montre » → sélecteur de fichiers (SAF)
   (infrastructure de file picker déjà présente pour l'import/export backup)
   ↓
3. Compagnon → montre : streaming de l'APK via ChannelClient
   (nouveau path dédié /precious/update/v1, transport local isNearby)
   ↓
4. Montre : vérifications AVANT toute proposition d'installation
   - intégrité du transfert (SHA-256 calculé en cours de stream)
   - authenticité (certificat de signature de l'APK == certificat de l'app installée)
   - anti-downgrade (versionCode de l'APK > versionCode installée)
   - espace libre suffisant
   ↓
5. Montre : PackageInstaller système → confirmation utilisateur sur la montre
   → installation, données Room conservées (même signature)
```

**Ce que le flow ne couvre pas : la première installation.** Le Data Layer nécessite que l'app soit déjà installée sur la montre pour recevoir. La primo-installation reste du ressort du script PC ADB (PR #50) ou du Play Store à terme. Le présent flow est strictement un flow de **mise à jour**.

## 3. Authenticité vs intégrité : qui garantit quoi

Point de sécurité central, à ne pas confondre :

| Vérification | Ce qu'elle garantit | Contre quelle menace |
|---|---|---|
| **Signature de l'APK** (certificat == celui de l'app installée) | **Authenticité** : seul le détenteur du keystore de release peut produire un APK accept | APK piégé forgé par une app malveillante du téléphone appairé (rappel : la review a identifié l'absence d'authentification de l'émetteur sur les canaux Data Layer — ce canal en hérite, et c'est précisément la vérification de signature qui le mitigue) |
| **SHA-256 en cours de stream** | **Intégrité du transfert** : ce que la montre reçut est bien ce que le compagnon envoya | Corruption tronquée/en-route, reprise sur interruption |
| **versionCode croissant** | **Anti-downgrade** | Retour forcé vers une version ancienne/vulnérable |

La montre ne pouvant pas joindre GitHub (zéro INTERNET), elle ne peut pas comparer à l'empreinte publiée en ligne : la garantie d'authenticité repose donc **entièrement sur la vérification de signature**, qui est vérifiable localement via `PackageManager.getPackageArchiveInfo()`. Le SHA-256 publié dans les releases reste utile côté humain (l'utilisateur peut comparer l'empreinte affichée par le compagnon avec celle de la page de release).

## 4. Taille : faits mesurés et décision de protocole

Mesures réelles (21/12/2026) :

| Artefact | Taille |
|---|---|
| APK wear release v2.3.0 (asset GitHub) | **4,0 Mo** (4 013 548 octets) |
| APK wear release local | 3,8 Mo |
| APK wear staging | 4,3 Mo |
| APK debug (jamais distribué) | 51 Mo |

- `MAX_TRANSFER_BYTES = 2 MiB` (`WearProtocol.kt`) dimensionne les canaux **de données de santé** (snapshots, backups JSON — petits et bien compressables). Ce n'est **pas une limite de `ChannelClient`**, qui est une API de streaming capable de transporter des dizaines de Mo.
- L'APK étant déjà compressé (zip), le gzip n'apporterait rien : c'est la taille brute qu'il faut provisionner.

**Décision proposée :** nouveau path dédié `/precious/update/v1` avec **borne propre de 32 MiB** (8× la taille actuelle, marge de croissance), pendant que les canaux santé conservent leur borne serrée à 2 MiB (défense en profondeur : un émetteur compromis ne peut pas utiliser le canal update pour saturer le stockage — mitigé par le check d'espace libre et les vérifications précoces).

**Contrainte temps/batterie :** ~4 Mo en Bluetooth LE ≈ **1 à 3 minutes** de transfert (bien plus rapide si la montre est sur WiFi). Acceptable pour une mise à jour occasionnelle, à condition d'afficher une progression et un bouton annuler. Au-delà de ~50 Mo, le flow deviendrait désagréable et le Play Store/ADB reprendraient l'avantage — d'où une borne à 32 MiB sans viser plus haut.

## 5. Protocole : éléments à spécifier

- **Métadonnées de contrôle** (message léger avant le stream) : `versionName`, `versionCode`, `tailleOctets`, `sha256Attendu`. La montre valide la cohérence avant d'accepter le flux.
- **Streaming par chunks avec reprise** : en cas d'interruption (montre hors de portée, batterie), reprise au dernier chunk validé plutôt que redémarrage complet.
- **États exposés au compagnon** : `TRANSFERRING (progression %)`, `AWAITING_WATCH_CONFIRMATION`, `INSTALLED`, `REJECTED (raison : signature / version / hash / espace)`, `FAILED`.
- **Cycle de vie** : APK reçu dans le cache de la montre, purgé après installation (succès ou échec) et au boot suivant si orphelin.

## 6. Contraintes de signature et de variantes

- La mise à jour exige le **même certificat** que l'app installée : les releases CI (keystore du projet) se mettent à jour entre elles. Les builds `debug`/`staging` (clé debug, `applicationIdSuffix = ".debug"`) sont des **packages distincts** : ils ne peuvent ni recevoir ni donner de mise à jour à la release — comportement Android standard, à documenter dans l'UX.
- `versionCode` strictement croissant, vérifié côté montre avant proposition (anti-downgrade).
- Les données Room sont **conservées** lors d'une mise à jour (même signature) ; les migrations Room existantes s'appliquent au premier lancement.

## 7. Impact sur les invariants

| Invariant | Statut |
|---|---|
| Zéro INTERNET (`:app` et `:mobile`) | **Préservé** — le réseau est fait par l'utilisateur dans son navigateur, hors apps |
| Transport local `isNearby`, `DataClient` interdit | **Préservé** — nouveau path sur `ChannelClient` existant |
| Aucune donnée de santé dans le flux | **Préservé** — le canal ne transporte qu'un binaire public + métadonnées de version |
| `allowBackup="false"`, notifications privées | Inchangé |
| Menace « émetteur non authentifié » (review) | **Mitigée par conception** sur ce canal : signature + versionCode + hash vérifiés côté montre avant toute installation |

## 8. Effort indicatif

| Lot | Contenu | Estimation |
|---|---|---|
| 1 | Protocole shared : path, borne dédiée, messages de métadonnées/états | 0,5–1 j |
| 2 | Montre : réception channel, stream vers cache avec hash courant, vérifications (signature, versionCode, espace), PackageInstaller + confirmation, purge | 2–3 j |
| 3 | Compagnon : écran « Mettre à jour la montre », picker SAF, streaming avec progression/annulation, gestion hors-portée | 1,5–2,5 j |
| 4 | Tests (reprise sur interruption, rejets signature/version/hash, skew de versions) + docs | 1–1,5 j |

**Total indicatif : 5–8 jours-homme.**

## 9. Alternatives comparées

| Option | Automatisme | Effort dev | Invariants | Verdict |
|---|---|---|---|---|
| **Flow proposé (Data Layer + confirmation)** | 1 confirmation montre | 5–8 j | Préservés | **Recommandé** pour les mises à jour |
| Script PC ADB (PR #50, livré) | 0 (manuel) | 0 (déjà livré) | Préservés | Garde-fou pour la primo-installation et les utilisateurs techniques |
| App utilitaire ADB séparée | 1 confirmation | élevé (client ADB) | Préservés (app santé) | Surcharge pour ce besoin ; à reconsidérer seulement si le Data Layer ne suffit pas |
| Play Store | 100 % automatique | distribution à changer | Préservés (Play porte le réseau) | Cible long terme, chantier de distribution à part entière |

## 10. Questions ouvertes pour la décision

1. Borne exacte du canal update (32 MiB proposé) et politique de croissance.
2. Chunking avec reprise dès la V1, ou stream simple d'abord (reprise en V1.1) ?
3. Faut-il afficher côté compagnon l'empreinte SHA-256 pour comparaison humaine avec la page de release ?
4. Intégration spec : extension de la spec `001-android-companion-app` ou spec dédiée `003-watch-update-flow` ?

## 11. Prochaines étapes proposées

1. Décision produit sur les 4 questions ci-dessus.
2. Spec spec-kit dédiée, puis plan technique détaillé du lot 2 (montre) en premier — c'est lui qui porte les vérifications de sécurité.
3. Livraison indépendante du chantier autonomie téléphone (PR #50) et du script PC ADB (PR #50), qui restent complémentaires : primo-installation via ADB/Play, mises à jour via ce flow.
