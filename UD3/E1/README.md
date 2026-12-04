# E1 · Botonera de sonidos

Alfonso Bercedo Núñez · DAM2 · PMDM · UD3 · Sesión 1 (01/12/2026)

Proyecto de partida: P1_Sonidos. Paquete `es.prometeo.pmdm.ud3.e1`. Logcat: `tag:E1`.

## Niveles completados

| Nivel | Qué hace | Hecho |
|---|---|---|
| Nivel 1 (5) | Tres botones de 96 dp (beep, boing, tambor) con un único `SoundPool`; si pulsas seguido, los sonidos se solapan | ✅ |
| Nivel 2 (3) | Botón Play/Pausa de `pista2.mp3` en bucle (`setLooping(true)`) y `SeekBar` de volumen 0–100 con el porcentaje | ✅ |
| Reto (2) | `SeekBar` de velocidad de efectos 0,5x–2,0x, interruptor «Silencio» (efectos y música) y `SoundPool`/`MediaPlayer` creados en `onStart()` y liberados en `onStop()` | ✅ |

## Captura

![Captura de E1](captura.png)

## ¿Qué hace `setMaxStreams()`?

Fija cuántos sonidos puede reproducir el `SoundPool` **a la vez**. Cada llamada a `play()` ocupa un *stream*. En esta app he puesto `setMaxStreams(6)`: si pulsas los botones muy seguido, se pueden oír hasta seis efectos solapados. Si llega un séptimo `play()` con todos ocupados, `SoundPool` para el stream de menor prioridad (y, si empatan, el más antiguo) para dejar sitio al nuevo. Si pusiera `setMaxStreams(1)`, cada pulsación cortaría el sonido anterior y no habría solapamiento.

## Cómo se calculan los valores

- **Volumen:** la `SeekBar` va de 0 a 100 y `MediaPlayer.setVolume()` espera de 0 a 1, así que se divide: `setVolume(progreso / 100f, progreso / 100f)`.
- **Velocidad:** la `SeekBar` va de 0 a 150 y la velocidad es `0,5 + progreso / 100`. Con 0 sale 0,5x, con 50 sale 1,0x y con 150 sale 2,0x. Es el último parámetro de `soundPool.play(id, 1f, 1f, 1, 0, velocidad)`.
- **Silencio:** si está activado, `sonarEfecto()` no llama a `play()` y la música se pone a volumen 0. Al quitarlo, vuelve el volumen de la barra.

## Ciclo de vida (reto)

Al salir de la app y volver, Logcat (`tag:E1`) muestra:

```
onStop › libero SoundPool y MediaPlayer
SoundPool liberado
MediaPlayer liberado
onStart › creo el SoundPool y cargo los efectos
Efecto 1 cargado (status=0)
Efecto 2 cargado (status=0)
Efecto 3 cargado (status=0)
```

`MediaPlayer` solo se libera si se había creado, es decir, si se había pulsado Play.

## Nota sobre el audio

El enunciado pide `pista2.mp3`, pero P1_Sonidos solo trae `pista1.mp3`. He generado una `pista2.mp3` propia (arpegio de 20 s, MP3 44,1 kHz) en `res/raw`.
