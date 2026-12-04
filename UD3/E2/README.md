# E2 · Lista de reproducción

Alfonso Bercedo Núñez · DAM2 · PMDM · UD3 · Sesión 2 (04/12/2026)

Proyecto de partida: P2_Reproductor. Paquete `es.prometeo.pmdm.ud3.e2`. Logcat: `tag:E2`.

## Niveles completados

| Nivel | Qué hace | Hecho |
|---|---|---|
| Nivel 1 (5) | La `SeekBar` avanza con un `Handler` cada 200 ms y, si la mueves con el dedo (`fromUser`), la música salta a ese punto. Debajo se ve el tiempo `0:12 / 0:20` | ✅ |
| Nivel 2 (3) | Lista de objetos `Pista` (título + `resId`), botones Anterior/Siguiente circulares, texto «2/4 · Título» y paso automático a la siguiente en `onCompletion` | ✅ |
| Reto (2) | `pista_rota.mp3` está en la lista: al llegar a ella sale un aviso y se salta a la siguiente sin cerrar la app. El disco gira solo mientras suena, también tras saltar o pausar. Al girar la pantalla se conservan la pista, la posición y si estaba sonando (`onSaveInstanceState`) | ✅ |

## Captura

![Captura de E2](captura.png)

## ¿Qué pasa si `onError` devuelve `false`?

Devolver `true` significa «el error ya lo he gestionado yo». Si devuelve `false`, `MediaPlayer` considera que nadie lo ha gestionado y **llama al `OnCompletionListener`**, como si la pista hubiera terminado bien. Si no hay `OnCompletionListener`, no pasa nada más: el reproductor se queda en estado *Error* sin avisar.

En esta app, con `false` se ejecutaría mi `onCompletion`. Ese método marca COMPLETADO y pasa a la siguiente pista, pero sin mostrar el aviso de pista dañada y reproduciendo aunque estuviera en pausa. Por eso devuelvo `true` y hago el salto yo, con el aviso.

## Cómo funciona

- **Lista:** se guarda como `List<Pista>`. Con `(indice + 1) % tamaño` se avanza y con `(indice - 1 + tamaño) % tamaño` se retrocede, así la lista es circular.
- **Pista rota:** `prepareAsync()` falla y salta `onError`. Muestro un `Toast`, lo apunto en Logcat y llamo a `siguiente()`. Si fallara `setDataSource()` con `IOException`, se hace lo mismo. Un contador `erroresSeguidos` evita un bucle infinito si todas las pistas estuvieran rotas.
- **Disco:** `ObjectAnimator` sobre `View.ROTATION` con `LinearInterpolator` y repetición infinita. Se usa `start()`/`resume()` al reproducir y `pause()` al pausar, terminar o fallar. Al cambiar de pista se reinicia a 0°.
- **Girar la pantalla:** en `onSaveInstanceState` se guardan el índice, la posición y si sonaba. En `onCreate` se recuperan y la pista se prepara en ese mismo punto.

## Secuencia en Logcat al llegar a la pista rota

```
Estado › COMPLETADO
Fin de «Pista 2 · Arpegio en Do» › paso a la siguiente
Estado › INACTIVO
Estado › PREPARANDO
Error en «Pista rota · Archivo dañado»: what=1 extra=-1004
Estado › ERROR
Estado › INACTIVO
Estado › PREPARANDO
Estado › PREPARADO
Estado › REPRODUCIENDO
```

Los valores de `what` y `extra` pueden cambiar según el emulador.

## Nota sobre el audio

P2_Reproductor solo trae `pista1.mp3` y `pista_rota.mp3`. He generado `pista2.mp3` (20 s) y `pista3.mp3` (18 s) para completar la lista de tres pistas buenas.
