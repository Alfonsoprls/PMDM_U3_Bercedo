# E4 · Grabadora de notas de voz

Alfonso Bercedo Núñez · DAM2 · PMDM · UD3 · Sesión 4 (15/12/2026)

Proyecto nuevo con el patrón de permisos de P4_Camara (sin CameraX). Paquete `es.prometeo.pmdm.ud3.e4`. Logcat: `tag:E4`.

Antes de probar en el emulador: **Extended controls › Microphone › «Virtual microphone uses host audio input»**.

## Niveles completados

| Nivel | Qué hace | Hecho |
|---|---|---|
| Nivel 1 (5) | `RECORD_AUDIO` en el manifiesto. Al pulsar Grabar: si hay permiso, graba. Si se denegó antes (`shouldShowRequestPermissionRationale`), sale un diálogo explicando el uso y después se pide. Si no, se pide directamente. Si se deniega, se muestra un mensaje y la app no se cierra (y si es «para siempre», indica cómo activarlo en Ajustes) | ✅ |
| Nivel 2 (3) | Graba en `nota_AAAAMMDD_HHMMSS.m4a` con `MPEG_4` + `AAC`. El mismo botón pasa a «Parar». Al parar muestra nombre y tamaño en KB. El botón «Escuchar la última nota» la reproduce con `MediaPlayer` | ✅ |
| Reto (2) | Cronómetro `0:07` y `ProgressBar` con `getMaxAmplitude()` (0–32767) cada 100 ms. Si dura menos de 1 s (o `stop()` lanza `RuntimeException`), se borra el archivo y avisa «Grabación demasiado corta». En `onStop()` la grabación se para sola | ✅ |

## Captura

![Captura de E4](captura.png)

## Ruta del archivo vista en el Device Explorer

En Android Studio: **View › Tool Windows › Device Explorer**:

```
/sdcard/Android/data/es.prometeo.pmdm.ud3.e4/files/Music/nota_20261215_101530.m4a
```

(`/sdcard` es un enlace a `/storage/emulated/0`). Es la carpeta que devuelve `getExternalFilesDir(Environment.DIRECTORY_MUSIC)`. No necesita permiso de almacenamiento y se borra al desinstalar la app. Logcat también imprime la ruta completa al empezar y al guardar.

> Cambiar el nombre del ejemplo por el de mi grabación real.

## Cómo funciona

- **Permiso, en orden:** (1) `checkSelfPermission` → ¿ya lo tengo? (2) `shouldShowRequestPermissionRationale` → ¿lo denegó antes? Entonces explico con un `AlertDialog`. (3) `pedirPermiso.launch(RECORD_AUDIO)`. (4) El resultado llega a la lambda de `registerForActivityResult`: si es `true` grabo, si es `false` muestro un aviso.
- **MediaRecorder:** el orden es obligatorio: fuente (`MIC`) › contenedor (`MPEG_4`) › códec (`AAC`) › archivo › `prepare()` › `start()`. Al acabar: `stop()` y `release()`.
- **Contenedor y códec:** `.m4a` es un contenedor MPEG-4 solo de audio y AAC es el códec que comprime el sonido.
- **Grabaciones cortas:** se mide el tiempo con `SystemClock.elapsedRealtime()`. Si hay menos de 1000 ms, o si `stop()` lanza `RuntimeException` (no llegó a escribir datos), se borra el archivo.
- **Segundo plano:** en `onStop()`, si se está grabando, se llama a `parar()`. La nota se guarda si dura 1 s o más.
