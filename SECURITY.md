# Politique de Sécurité (SECURITY)

## Versions maintenues

| Version | Support sécurité |
|---|---|
| `2.0.x` (`main`) | ✅ Maintenue |
| `0.4.x` (`archive/*`) | ❌ Archivée |

## Garanties d'architecture
- **Aucune surface réseau :** absence totale de `android.permission.INTERNET`.
- **Isolation des composants Android :** services Tuile et Complication protégés par les permissions système Wear OS (`BIND_TILE_PROVIDER`, `BIND_COMPLICATION_PROVIDER`), récepteurs internes non exportés (`android:exported="false"`), `PendingIntent` systématiquement `FLAG_IMMUTABLE`.
- **Sauvegardes contrôlées :** `android:allowBackup="false"`, écritures `MediaStore` atomiques (`IS_PENDING`) et taille maximale bornée (`2 Mo`) lors de l'import de fichiers.

## Signaler une vulnérabilité
Pour signaler un problème de sécurité, ouvrez un signalement privé via l'onglet **Security > Advisories** du dépôt GitHub (`Diabb/PreciousTracker`) sans publier de données personnelles dans une issue publique.
