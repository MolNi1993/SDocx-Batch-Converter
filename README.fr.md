<p align="center">
  <img src="docs/icon.png" width="112" alt="Icône de l'application SDocx Batch Converter">
</p>

<h1 align="center">SDocx Batch Converter</h1>

<p align="center">
  <b>Convertit des fichiers TXT en notes Samsung Notes (.sdocx) et inversement – par lots, hors ligne.</b><br>
  TXT ⇄ SDOCX · Conversion par lots · Hors ligne · 11 langues
</p>

<p align="center">
  <a href="LICENSE"><img alt="Licence : Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 2.0" src="https://img.shields.io/badge/Version-2.0-success"></a>
  <img alt="Aucune autorisation Internet" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <b>Français</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

SDocx transforme des fichiers texte (`.txt`) en notes Samsung Notes (`.sdocx`) et des notes en fichiers texte – autant que vous voulez à la fois, entièrement sur votre téléphone Android. Sur le téléphone, l'application s'appelle **SDocx**.

**Téléchargement :** l'APK se trouve sur la [page des versions](../../releases/latest). Nécessite Android 8.0 ou plus récent.

## Captures d'écran

| Sélection et options | Conversion avec temps restant | Paramètres avec 11 langues |
|---|---|---|
| <img src="docs/screenshots/fr/1-main.png" width="260" alt="Sélection et options"> | <img src="docs/screenshots/fr/2-progress.png" width="260" alt="Conversion avec temps restant"> | <img src="docs/screenshots/fr/3-settings.png" width="260" alt="Paramètres avec 11 langues"> |

## Fonctionnalités

- **Dans les deux sens :** TXT → SDOCX et SDOCX → TXT. Le sens est choisi automatiquement si la sélection est sans ambiguïté.
- **Conversion par lots :** choisissez plusieurs fichiers ou des dossiers entiers (avec ou sans sous-dossiers) et conservez l'arborescence dans le dossier de sortie. Des fichiers peuvent aussi être partagés vers l'application depuis d'autres applications.
- **Options :** écraser les fichiers existants ou garder les deux, conserver l'arborescence, reprendre le titre de la note en première ligne du fichier TXT.
- **Barre de progression** avec pourcentage, temps écoulé et temps restant estimé – dans l'application et dans la notification.
- **Fonctionne en arrière-plan** : la conversion continue quand vous quittez l'application (dans la limite de 6 heures par jour fixée par Android 15 et plus récent pour ce type de travail ; si la limite est atteinte, l'application s'arrête proprement et vous le signale).
- **11 langues :** anglais, allemand, chinois mandarin, hindi, espagnol, français, arabe (de droite à gauche), bengali, portugais, russe et ourdou. Au premier démarrage, l'application demande la langue ; elle peut être changée à tout moment dans les paramètres.
- Boutons **Réinitialiser** (sélection, dossier de sortie, options et résultat) et **Quitter**.
- **Journal de débogage** sous forme de fichier texte (menu ⋮ → Journal de débogage : afficher, partager, enregistrer, supprimer).

## Confidentialité

- Pas d'autorisation Internet, pas de pistage, pas de publicité. Tout se passe sur l'appareil.
- Les fichiers sont ouverts uniquement via le sélecteur de fichiers d'Android ; l'application n'a pas d'accès général au stockage.
- La sauvegarde de l'application et le transfert vers un autre appareil sont désactivés : les paramètres et le journal restent sur le téléphone.

## Journal de débogage

Le journal aide à trouver les problèmes. Il est stocké dans l'espace privé de l'application et ne quitte l'appareil que si vous le partagez ou l'enregistrez.

- Actif pendant les 24 premières heures après la première installation.
- Ensuite seulement pendant la première minute après chaque démarrage de l'application (durée réglable en minutes).
- Dans les paramètres, il peut être activé immédiatement (jusqu'à la fermeture de l'application) ou en permanence.
- Il contient des noms de fichiers, les réglages, des durées, des détails d'erreur et des informations de base sur l'appareil (version d'Android, modèle) – jamais le contenu de vos notes ou fichiers texte.

## Autorisations

| Autorisation | Pourquoi |
|---|---|
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Poursuivre la conversion quand l'application est en arrière-plan |
| `POST_NOTIFICATIONS` | Afficher la progression et un bouton d'annulation dans la notification (facultatif) |
| `WAKE_LOCK` | Garder le processeur actif pendant une conversion |

## Vérifier le téléchargement

L'APK est signé avec ce certificat (empreinte SHA-256) :

```
BB:BA:D9:2A:8A:2A:BC:4D:4B:6A:85:47:47:70:32:BB:7F:B7:94:AC:C9:87:9E:0D:95:8C:15:39:EB:18:57:72
```

Vérification avec `apksigner verify --print-certs`.

## Compiler depuis les sources

Prérequis : JDK 17 ou plus récent, Android SDK 35. Le wrapper Gradle télécharge Gradle 8.14.3.

Compiler et tester :

```
./gradlew assembleGithubDebug          (Windows: gradlew.bat assembleGithubDebug)
./gradlew testGithubDebugUnitTest
```

Pour une version signée, créez `github-signing.properties` à côté de `settings.gradle` (ignoré par Git) avec `storeFile`, `storePassword`, `keyAlias` et `keyPassword`, puis lancez `./gradlew assembleGithubRelease`. Sans ce fichier, l'APK de version n'est pas signé.

`ReadmeScreenshotTest` crée l'icône et les captures de cette page dans `app/build/readme-screens`.

Technologie : Java, vues du framework Android (aucune bibliothèque AndroidX dans l'application), `minSdk 26`, `targetSdk 35`. Le lecteur et l'écrivain `.sdocx` sont écrits entièrement en Java (`app/src/main/java/app/sdocx/core`).

## Remarques

- Samsung Notes et son format `.sdocx` appartiennent à Samsung. Ce projet n'est ni affilié à Samsung ni approuvé par Samsung.
- Le format n'est pas documenté publiquement. Le convertisseur traite le texte des notes ; l'écriture manuscrite, les images et les autres contenus ne sont pas convertis. Les notes verrouillées ne peuvent pas être lues.
- Merci aux projets libres [twangodev/sdocx](https://github.com/twangodev/sdocx) et [squ1dd13/sdocx2pdf](https://github.com/squ1dd13/sdocx2pdf), dont le travail a aidé à comprendre le format.

## Licence

Apache License 2.0 – voir [LICENSE](LICENSE).

---

*Les traductions de cette page ont été réalisées avec l'aide de l'IA.*
