# Politique de Sécurité (SECURITY)

## Versions maintenues

| Version | Support sécurité |
|---|---|
| `2.x` (`main`) | ✅ Maintenue |
| `0.4.x` (`archive/*`) | ❌ Archivée |

## Garanties d'architecture
- **Aucune surface réseau :** absence totale de `android.permission.INTERNET` sur `:app` et `:mobile`.
- **Wear Data Layer local uniquement :** échanges limités à `play-services-wearable` filtrés sur `node.isNearby == true` (`DataClient` cloud explicitement exclu), flux `ChannelClient` bornés à `2 Mio` avec délai maximal de `30 s`, appels `MessageClient.sendRequest` bornés à `8 s`, et validation/assainissement systématique via `DomainValidation` sur `:app` et `:mobile`.
- **Isolation des composants Android :** services Tuile et Complication protégés par les permissions système Wear OS (`BIND_TILE_PROVIDER`, `BIND_COMPLICATION_PROVIDER`), `MobileWearableListenerService` restreint au chemin `/precious/snapshot/v1`, récepteurs internes non exportés (`android:exported="false"`, dont `MobileReminderReceiver`), `PendingIntent` systématiquement `FLAG_IMMUTABLE`.
- **Sauvegardes contrôlées :** `android:allowBackup="false"`, `android:fullBackupContent="@xml/backup_rules"` (sur `:mobile`) et `data_extraction_rules.xml`, écritures atomiques (`MediaStore IS_PENDING`, `fsync` + `renameTo`) et taille maximale bornée (`2 Mio`) lors de l'import de fichiers.

## Signaler une vulnérabilité
Pour signaler un problème de sécurité, ouvrez un signalement privé via l'onglet **Security > Advisories** du dépôt GitHub (`Diabb/PreciousTracker`) sans publier de données personnelles dans une issue publique.
