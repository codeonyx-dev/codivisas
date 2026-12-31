# Publicar una nueva versión de Codivisas (Google Play)

## Firma (producción)

El release se firma con el keystore de subida a Play Console (no está en Git):

- `keystore/` — almacén de claves (`.jks` o `.keystore`)
- `keystore.properties` — contraseñas (ver `keystore.properties.example`)

**Guarda copia de seguridad de ambos en un lugar seguro.** Si los pierdes, no podrás publicar actualizaciones firmadas con la misma clave.

Nunca subas `keystore/` ni `keystore.properties` al repositorio.

## 1. Subir versión en Gradle

En `app/build.gradle.kts`:

```kotlin
versionCode = 9        // siempre +1 respecto al release anterior en Play
versionName = "1.5.0"
```

`versionCode` debe ser estrictamente mayor que el de cualquier APK/AAB ya publicado en la pista que uses.

## 2. Compilar el Android App Bundle firmado

Copia `keystore.properties.example` a `keystore.properties` y completa los valores.

```bash
./gradlew bundleRelease
```

El AAB queda en:

`app/build/outputs/bundle/release/app-release.aab`

Si falta `keystore.properties`, Gradle falla a propósito (el release no se firma con la clave de debug).

## 3. Subir a Google Play Console

1. Entra en [Google Play Console](https://play.google.com/console) → **Codivisas** (`applicationId` **com.codeonyx.codivisas**, [enlace público](https://play.google.com/store/apps/details?id=com.codeonyx.codivisas)).
2. **Producción** (o la pista interna/cerrada que uses) → **Crear nueva versión**.
3. Sube `app-release.aab`.
4. Redacta las **notas de la versión** (español recomendado).
5. Revisa la ficha (contenido, permisos, política de privacidad) y envía a revisión.

Las actualizaciones llegan a los usuarios por Play Store; no hace falta publicar APK ni manifiestos externos.

## 4. Tag en Git (opcional)

Para documentar el release en el repositorio:

```bash
git tag v1.4.0
git push origin v1.4.0
```

El workflow **Release** en GitHub Actions puede compilar el AAB firmado a partir de los secrets `ANDROID_*` cuando se crea un tag `v*` o se lanza manualmente.

## Verificación local

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew bundleRelease   # requiere keystore.properties
```

## Notas

- Usa siempre el **mismo keystore de subida** (o la firma gestionada por Play si migraste).
- Un `versionCode` duplicado o menor que una versión ya en Play será rechazado.
- Tras la aprobación de Google, la propagación a dispositivos puede tardar horas según la pista y el porcentaje de despliegue.