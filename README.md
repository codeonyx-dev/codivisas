# Codivisas

App Android 100% nativa (Kotlin + Jetpack Compose) que muestra las tasas oficiales del Banco Central de Venezuela (BCV) y Binance P2P USDT/VES, con widgets de tasa y brecha, notificaciones y utilidades de pago.

## Requisitos

- Android Studio Meerkat (2024.3) o superior
- JDK 17
- Android SDK 36
- Dispositivo/emulador con API 26+

## Cómo abrir y ejecutar

1. Clona o abre esta carpeta en Android Studio.
2. Espera a que Gradle sincronice las dependencias.
3. Conecta un dispositivo o inicia un emulador.
4. Pulsa **Run** (▶) sobre el módulo `app`.

Desde terminal (con Gradle wrapper):

```bash
./gradlew assembleDebug
./gradlew installDebug
```

## Fuentes de datos

| Mercado | Fuente | API | Autenticación |
|---------|--------|-----|---------------|
| BCV oficial | bcv.today | `GET https://bcv.today/api/v1/rate.json` | No |
| Binance P2P | Binance (interno) | `POST https://p2p.binance.com/bapi/c2c/v2/friendly/c2c/adv/search` | No |

Monedas BCV soportadas: **USD, EUR, CNY, TRY, RUB**.

## Cambiar endpoints o intervalos

Edita `app/src/main/java/com/codeonyx/codivisas/data/ApiConfig.kt`:

```kotlin
const val BCV_RATE_URL = "https://bcv.today/api/v1/"
const val WIDGET_UPDATE_INTERVAL_MINUTES = 30L   // mínimo WorkManager: 15
const val DEFAULT_BACKGROUND_INTERVAL_HOURS = 4L
```

Los intervalos de notificación se configuran desde **Ajustes** en la app (1, 2, 4, 6, 12, 24 h o desactivado).

## Funcionalidades

### Pantalla principal
- Tasa grande con 2 decimales (`1 USD = 785.07 VES`)
- Selector de moneda (USD, EUR, CNY, TRY, RUB)
- Botón **Copiar tasa**
- Convertidor entre monedas BCV y VES
- Mensaje amigable sin internet + última tasa en caché

### Widgets (pantalla de inicio)
- **Tasa:** dólar BCV, variación vs el día anterior, botón de actualizar
- **Brecha:** columnas BCV · P2P · brecha % con tasas en caché
- Tamaños adaptativos; tap abre la app

### Notificaciones
- Cambios de tasa (subió/bajó) con valor anterior y nuevo
- Alertas de desviación configurable (ej. ±5% vs BCV)
- WorkManager en segundo plano

## Estructura del proyecto

```
app/src/main/java/com/codeonyx/codivisas/
├── data/
│   ├── ApiConfig.kt          # URLs e intervalos
│   ├── api/                  # Retrofit clients
│   ├── model/                # DTOs y modelos
│   ├── local/                # DataStore
│   └── repository/           # Capa de datos
├── domain/FxCalculator.kt    # Conversión y cálculos
├── ui/                       # Compose screens
├── widget/                   # Home screen widget
├── worker/                   # WorkManager
└── notification/             # Notificaciones locales
```

## Distribución

Las versiones de producción se publican **solo en Google Play** ([ficha de Codivisas](https://play.google.com/store/apps/details?id=com.codeonyx.codivisas)). El `applicationId` es `com.codeonyx.codivisas`. Las actualizaciones las reciben los usuarios desde Play Store; no hay descarga ni instalación de APK fuera de la tienda.

Para compilar y firmar un bundle de release localmente, consulta [RELEASE.md](RELEASE.md).

## Notas legales

Las tasas BCV provienen de fuentes públicas que reflejan datos del Banco Central de Venezuela. Binance P2P es referencia de mercado, **no oficial**. Esta app es informativa; verifica siempre antes de operaciones financieras.

## Licencia

Proyecto personal — libre para modificar y usar.