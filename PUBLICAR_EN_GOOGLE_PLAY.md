# Zapeo: ¿se puede publicar en Google Play?

Revisión hecha el 15 de diciembre de 2026 sobre la versión 4.0 (versionCode 11).

**Respuesta corta:** todavía no. La app funciona y no tiene nada que Google
prohíba, pero hay **tres bloqueos** que hay que resolver antes de subirla y
varios trámites de la consola que solo puedes hacer tú.

---

## 1. Bloqueos (sin esto Google rechaza la subida)

| # | Problema | Qué hacer |
|---|----------|-----------|
| 1 | **API de destino 34 (Android 14).** Google Play exige que las apps nuevas apunten a la versión de Android del año anterior; hoy eso es Android 16 (API 36). | Subir `compileSdk` y `targetSdk` a 36. Requiere actualizar Android Gradle Plugin (8.3.2 → 8.9 o más nuevo), Gradle (8.7 → 8.11+), Kotlin y descargar la plataforma 36 del SDK. Después hay que probar la app en un teléfono, porque Android 15/16 cambian el comportamiento de pantalla completa (la app ya usa `enableEdgeToEdge`, así que debería ir bien). |
| 2 | **Sin firma de publicación.** Solo se compila la versión de depuración. | Crear una llave de subida (ver sección 4) y generar un **App Bundle (.aab)**, que es el formato que pide Play. |
| 3 | **Sin política de privacidad publicada.** Es obligatoria porque la app pide el micrófono (`RECORD_AUDIO`). | Publicar el texto de `POLITICA_DE_PRIVACIDAD.md` en una página web pública (Google Sites, GitHub Pages, Notion…) y pegar la URL en la consola. |

## 2. Recomendado antes de la primera subida

- **Cambiar el identificador `com.remote.lg`.** Lleva la marca «LG» y,
  una vez publicado, **no se puede cambiar nunca**. Algo como
  `com.zapeo.mando` evita problemas de marca registrada. Ojo: en tu teléfono
  se instalaría como una app distinta (perderías los televisores guardados de
  la versión de prueba).
- **No poner logos de Netflix, YouTube, etc. en las capturas ni en el ícono
  de la ficha.** Dentro de la app están bien para reconocer cada app, pero en
  la ficha de Play pueden provocar un rechazo por marcas de terceros.
- **No decir «mando oficial» ni «LG Remote».** Se puede decir «compatible con
  televisores LG webOS, Android TV y Google TV».
- **Activar R8 (`isMinifyEnabled = true`)** para reducir el tamaño (~18 MB
  hoy). Hay que probarlo en un teléfono porque Gson y BouncyCastle necesitan
  reglas; `proguard-rules.pro` ya conserva las clases propias.

## 3. Lo que ya está bien

- Sin anuncios, sin cuentas, sin servidores propios: todo es red local.
- Sin librerías nativas → cumple el requisito de páginas de 16 KB.
- Permisos justificados: Internet y estado de red/Wi-Fi (buscar y controlar
  la TV), multicast (descubrimiento), micrófono (voz, se pide al usarlo),
  infrarrojo (opcional), notificaciones (controles rápidos).
- Se eliminó el permiso `WAKE_LOCK`, que no se usaba.
- El widget, el mosaico de ajustes rápidos y la notificación cumplen las
  reglas de `PendingIntent` inmutables.

## 4. Firma: crear la llave de subida (una sola vez)

```bash
keytool -genkeypair -v -keystore zapeo-upload.jks -alias zapeo -keyalg RSA -keysize 2048 -validity 10000
```

Crea `keystore.properties` en la carpeta del proyecto (no lo compartas):

```properties
storeFile=zapeo-upload.jks
storePassword=TU_CONTRASEÑA
keyAlias=zapeo
keyPassword=TU_CONTRASEÑA
```

`app/build.gradle.kts` ya lee ese archivo. Luego:

```bash
gradle bundleRelease
```

El archivo queda en `app/build/outputs/bundle/release/app-release.aab`.
Guarda la llave y las contraseñas en un lugar seguro: si las pierdes, tendrás
que pedir a Google un reinicio de llave.

## 5. Trámites en Play Console (los haces tú)

1. Cuenta de desarrollador (pago único de 25 USD) y verificación de identidad.
2. **Prueba cerrada obligatoria** si la cuenta es personal y nueva: al menos
   12 personas probando durante 14 días seguidos antes de poder publicar.
3. Ficha: nombre «Zapeo», descripción corta y larga, ícono 512×512 (ya está
   en `branding/zapeo-play-store-512.png`), imagen destacada 1024×500 y al
   menos 2 capturas de teléfono (puedes usar las de `capturas/`, sin logos
   de terceros).
4. **Seguridad de los datos:** la app no recopila ni comparte datos con el
   desarrollador. El reconocimiento de voz lo hace el servicio de voz del
   teléfono (normalmente Google); decláralo así.
5. Clasificación de contenido (cuestionario), público objetivo (mayores de
   13 está bien) y declaración de anuncios: «no contiene anuncios».
6. Categoría sugerida: Herramientas o Reproductores y editores de video.

## 6. Riesgos menores a tener presentes

- Para registrarse en televisores LG, la app usa el mismo manifiesto de
  permisos que las librerías libres (pywebostv, LGWebOSRemote). Es la práctica
  habitual y no se ve en la ficha, pero el nombre interno que muestra la TV
  dice «LG Remote App».
- Android 17 empezará a pedir permiso explícito para la red local a las apps
  que apunten a esa versión. Con API 36 todavía no aplica, pero será necesario
  en la actualización del año que viene.
