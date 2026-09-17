# 🎫 Ticket — Notifications : ouvrir l'app au tap (et deep-link vers le bon écran)

> **À transmettre à Gemini dans Android Studio.** Copie-colle ce ticket. Actuellement, les notifications de PreciousTracker **n'ouvrent pas l'app** quand on tape dessus — il faut corriger ça.

---

## 📋 Contexte

- **Repo** : `Diabb/PreciousTracker` — app Wear OS de suivi de contraception thermique.
- **Branche** : `feature/datastore` (travailler directement dessus, **ne pas créer de nouvelle branche**).
- **Problème constaté** : les 3 notifications générées par `GoalHelper.kt` n'ont **aucun `setContentIntent`**. Sur Wear OS, un tap sur une notif sans `contentIntent` **n'ouvre pas l'app** (ou ne fait rien). L'utilisateur doit passer par le lanceur d'app — friction inutile.

## 🔍 État actuel dans le code

`app/src/main/java/com/diabb/precioustracker/notifications/GoalHelper.kt` expose 3 builders de notification, **tous sans `setContentIntent`** :
- `showGoalReachedNotification()` (notif objectif atteint, ID `GOAL_NOTIFICATION_ID = 1001`)
- `showPauseReminderNotification()` (rappel de pause, ID `REMINDER_NOTIFICATION_ID = 1002`)
- `showStartReminderNotification()` (rappel de départ, ID `START_REMINDER_NOTIFICATION_ID = 1003`)

Chaque builder a `.setAutoCancel(true)` (la notif disparaît au tap) mais **pas de `contentIntent`** → le tap ne déclenche rien.

### Routes de navigation disponibles (`MainActivity.kt`)
```
"tracker"       (start destination, écran principal)
"history"       (historique)
"add_manual"
"settings"
"medical"
"add_medical"
```
L'activité principale est `com.diabb.precioustracker.presentation.MainActivity`, déjà déclarée `exported="true"` avec `taskAffinity=""` (bon pour les notifs).

## 🎯 Objectif

Au tap sur une notification, **ouvrir PreciousTracker** — idéalement sur **l'écran le plus pertinent** selon la notif :
- **Objectif atteint** → ouvrir l'écran principal (`tracker`) pour voir la progression / l'anneau.
- **Rappel de pause** → ouvrir l'écran principal (`tracker`) pour reprendre le suivi (le bouton Resume est là).
- **Rappel de départ** → ouvrir l'écran principal (`tracker`) pour démarrer la session.

Dans un premier temps, **ouvrir l'app sur l'écran principal (`tracker`)** pour les 3 notifs est suffisant et cohérent (toutes mènent à une action sur l'écran principal). Le deep-link fin (vers `history`/`medical`) peut être une amélioration future, hors scope ici.

---

# Travail attendu

## 1. Créer un utilitaire de `PendingIntent` vers MainActivity

Dans `GoalHelper.kt` (ou un petit helper dédié), ajouter une fonction privée qui construit le `PendingIntent` d'ouverture de `MainActivity` :

```kotlin
private fun buildOpenAppPendingIntent(): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
        context,
        0,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
```

⚠️ **`FLAG_IMMUTABLE` est obligatoire** sur Android 12+ (API 31+, Wear OS 4+ cible ici). Sans ça, crash `IllegalArgumentException`. Ne pas oublier.

## 2. Câbler le `contentIntent` sur les 3 notifs

Dans chacun des 3 builders (`showGoalReachedNotification`, `showPauseReminderNotification`, `showStartReminderNotification`), ajouter avant le `notify` :
```kotlin
.setContentIntent(buildOpenAppPendingIntent())
```

Placer l'appel juste après `.setAutoCancel(true)` pour la cohérence.

## 3. (Optionnel mais recommandé) Deep-link fin pour la notif de pause

Si tu veux aller plus loin : la notif **rappel de pause** pourrait ouvrir directement `tracker` en mettant l'accent sur le bouton Resume. Pour cela, il faudrait passer une `extra` à l'`Intent` de `MainActivity` (ex. `intent.putExtra("destination", "tracker")`) et la lire dans `MainActivity` pour naviguer. **Ce deep-link est optionnel dans ce ticket** — l'ouverture simple sur `tracker` suffit. Si tu l'implémentes, documente-le dans le commit. Sinon, signale que c'est laissé pour un ticket ultérieur.

**Conseil** : garde ce ticket simple (ouverture sur `tracker` pour les 3). Le deep-link multi-écran ajoute de la complexité (gestion d'état, restore de navigation) pour un gain marginal ici.

## 4. Vérifier les permissions / flags

- `MainActivity` est déjà `exported="true"` → OK pour être lancée par un `PendingIntent`.
- `taskAffinity=""` est déjà présent → évite les soucis de pile de tâches sur Wear OS.
- Ne pas ajouter de nouvelle permission.

## 5. Test

- Build debug, installer sur montre/émulateur.
- Déclencher une notif (ex. : atteindre l'objectif, ou déclencher manuellement via `adb shell am broadcast` ou en mode debug).
- Taper sur la notif → l'app s'ouvre sur `tracker`.
- Vérifier que la notif disparaît bien (`setAutoCancel(true)` déjà en place).

---

# ✅ Critères d'acceptation

- [ ] Les 3 notifications ont un `contentIntent` (`setContentIntent(...)`).
- [ ] Le `PendingIntent` utilise `FLAG_IMMUTABLE` (sinon crash API 31+).
- [ ] Tap sur chaque notif → **l'app s'ouvre** sur l'écran `tracker`.
- [ ] La notif disparaît au tap (`setAutoCancel(true)` conservé).
- [ ] `./gradlew ktlintCheck` ✅.
- [ ] `./gradlew detekt` ✅ (`maxIssues: 0`).
- [ ] `./gradlew testDebugUnitTest` ✅.
- [ ] `./gradlew :app:assembleDebug` ✅.
- [ ] **CI GitHub Actions verte** sur `feature/datastore`.
- [ ] Aucune nouvelle permission ajoutée au manifest.

---

# 📝 Commit

```
feat: ouverture de l'app au tap sur les notifications (contentIntent)
```

Pousser sur `feature/datastore` (pas de nouvelle branche).

---

## 💡 Notes pour Gemini

- **`FLAG_IMMUTABLE` est critique** : Android 12+ (Wear OS 4+) exige les `PendingIntent` immuables. Sans `FLAG_IMMUTABLE`, l'app crash au moment de construire le `PendingIntent`. Ne pas l'oublier.
- **`FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_CLEAR_TOP`** : pour ouvrir une nouvelle instance propre et revenir à la racine de la pile. Cohérent avec `taskAffinity=""` déjà présent.
- **`FLAG_UPDATE_CURRENT`** : pour réutiliser le même requestCode (0) sans recréer un PendingIntent à chaque notif (bonne pratique).
- **Ne pas toucher aux canaux de notification** (`createNotificationChannel`) : ils fonctionnent déjà.
- **Ne pas ajouter de `BroadcastReceiver`** : un `PendingIntent.getActivity` vers `MainActivity` suffit, pas besoin de passer par un receiver intermédiaire.
- **Scope** : limite-toi à l'ouverture de l'app sur `tracker` pour les 3 notifs. Le deep-link fin multi-écran (ex. ouvrir `medical` depuis une notif de test) est hors scope — signale-le comme suite possible dans le commit si tu y penses, mais ne l'implémente pas.
- **Style du repo** : pas de commentaires de code (le nettoyage vient d'être fait, commit `d24bc2d`), KDoc bref sur les fonctions publiques, `ktlint`/`detekt` stricts.
- **Tests** : si tu ajoutes une fonction `buildOpenAppPendingIntent()`, un test unitaire simple peut vérifier qu'elle ne renvoie pas null — mais c'est optionnel (la logique est triviale). Ne pas casser les tests existants.
