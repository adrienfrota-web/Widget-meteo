# Widget météo Android natif

## Localisation hybride implémentée
- L'application demande les autorisations Android de localisation approximative/précise au premier lancement.
- Le widget lit les dernières positions déjà connues des fournisseurs Android (passif, réseau, GPS), sans déclencher de nouveau GPS.
- Il choisit le point le plus récent datant de moins de 24 heures.
- Il tente d'en déduire le nom de la ville avec le Geocoder Android.
- Si aucune position Android exploitable n'est disponible, il réutilise le dernier point enregistré localement par l'application (24 h maximum).
- Si aucune position récente n'existe, il utilise Marseille (43.2965, 5.3698).

**Limite importante :** Android ne garantit pas que `getLastKnownLocation()` fournisse un point quand le réglage de localisation est désactivé. Le cache de l'application permet de couvrir le cas où elle avait déjà obtenu une position auparavant. Aucune localisation en arrière-plan n'est demandée.

## Widget
- Horloge `TextClock` native, fond entièrement transparent.
- Météo actuelle, max/min, prévisions sur six jours, prochain lever/coucher du soleil s'il a lieu dans les 6 heures.
- Open-Meteo, sans clé API pour usage non commercial.
- Toucher le widget déclenche une actualisation.
- Rafraîchissement système configuré à 30 minutes (Android peut décaler les mises à jour).

## Compilation
Prérequis : JDK 17 et Android SDK Platform 35.

```bash
gradle --no-daemon assembleDebug
```

APK : `app/build/outputs/apk/debug/app-debug.apk`

Le workflow GitHub Actions `.github/workflows/android.yml` compile l'APK debug et publie l'artefact `marseille-weather-debug-apk`.

## Installation
1. Installer l'APK et ouvrir l'application **Widget météo** une première fois.
2. Accorder l'autorisation de localisation (approximative suffit).
3. Ajouter le widget depuis le sélecteur de widgets Android.
4. Si aucune position récente n'est disponible, Marseille sert de ville de repli.


## Redimensionnement et fréquence de mise à jour

Le widget autorise le redimensionnement horizontal et vertical. Taille cible : 4 x 2 cases (Android 12+), hauteur minimale déclarée 110 dp. La taille réellement disponible dépend de la grille et du lanceur Android.

En arrière-plan, sans autorisation de localisation « toujours », la mise à jour utilise la dernière position mémorisée par l'application (24 h maximum), puis Marseille. Ouvrir l'application et toucher « Actualiser le widget » renouvelle la position.

La déclaration Android conserve `updatePeriodMillis=1800000`, soit une demande de mise à jour toutes les 30 minutes. Android peut décaler ces mises à jour selon les contraintes système et d'économie d'énergie : 30 minutes est donc une périodicité demandée, pas une garantie d'exécution à la minute près. L'horloge reste indépendante et continue de se mettre à jour via `TextClock`.
