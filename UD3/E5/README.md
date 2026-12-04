# E5 · Editor de fotos

Alfonso Bercedo Núñez · DAM2 · PMDM · UD3 · Sesión 5 (18/12/2026)

Paquete `es.prometeo.pmdm.ud3.e5`. Logcat: `tag:E5`. Al abrir, se carga la imagen de ejemplo `paisaje.jpg` (3000×2000) de `res/drawable-nodpi`.

## Niveles completados

| Nivel | Qué hace | Hecho |
|---|---|---|
| Nivel 1 (5) | Botón «Elegir foto» con el selector del sistema (`PickVisualMedia` + `ImageOnly.INSTANCE`, sin permisos). Carga reducida en dos pasadas (`inJustDecodeBounds` + `inSampleSize`) para que el lado mayor quede por debajo de 1080 px; el `inSampleSize` sale en Logcat y en pantalla. Interruptor «Escala de grises» | ✅ |
| Nivel 2 (3) | `SeekBar` de brillo (−100…100) y contraste (0,5…2,0) que actualizan la imagen con una sola `ColorMatrix`. Botón «Rotar 90°» con `Matrix.postRotate(90f)` | ✅ |
| Reto (2) | Barra de calidad 5–100 y botón Comparar que muestra KB y ms de JPEG, PNG y WebP. Botón Guardar que, en Android 10+, guarda la imagen editada en la galería (`Pictures/UD3`) con `MediaStore` | ✅ |

## Captura

![Captura de E5](captura.png)

## Carga reducida (Logcat)

```
Original 3000x2000 › inSampleSize=4 › cargada 750x500 (1464 KB en memoria)
```

Con `inSampleSize=2` quedaría 1500×1000, que pasa de 1080. Por eso se duplica hasta 4. Cargada entera, la foto ocuparía 3000 × 2000 × 4 B = 24 MB en memoria; reducida ocupa unos 1,4 MB.

## Tabla de tamaños

Medidos con el botón Comparar sobre la imagen ya editada (ver también Logcat `tag:E5`):

| Formato | Calidad 25 | Calidad 75 | Calidad 100 | Tiempo (calidad 75) |
|---|---|---|---|---|
| JPEG | … KB | … KB | … KB | … ms |
| PNG | … KB | … KB | … KB | … ms |
| WebP (lossy) | … KB | … KB | … KB | … ms |

> Rellenar con mis medidas del emulador. PNG debe dar el mismo tamaño con cualquier calidad, porque no tiene pérdida e ignora ese parámetro.

## ¿Qué formato para una galería y cuál para un icono con transparencia?

- **Galería de fotos → WebP con pérdida (o JPEG).** Las fotos tienen muchos colores y degradados. Un formato con pérdida las reduce mucho sin que se note a calidad 75–85. WebP ocupa menos que JPEG a la misma calidad visual. JPEG es la opción más compatible si las fotos salen de la app.
- **Icono con transparencia → PNG (o WebP sin pérdida).** JPEG no tiene canal alfa, así que la transparencia se perdería. Además, un icono tiene bordes nítidos y pocos colores, y un formato sin pérdida no mete artefactos alrededor de los bordes. PNG lo admite todo; WebP sin pérdida también y suele ocupar menos.

## Cómo funciona

- **Filtros:** una matriz de 4×5 en la que cada fila calcula un canal. Con `c` = contraste y `b` = brillo, cada canal es `c·valor + t`, con `t = (1 − c)·128 + b`. Así el contraste se centra en el gris medio (128) y el brillo suma o resta. Para el gris se concatena `setSaturation(0)` con `postConcat`. La matriz se aplica con un `Paint` + `ColorMatrixColorFilter` al dibujar la base en un `Bitmap` nuevo. Así la imagen procesada se puede comparar y guardar.
- **Rotar:** `Bitmap.createBitmap(origen, 0, 0, w, h, matriz, true)` con `postRotate(90f)`. La rotación se guarda en la base, y los filtros se aplican después.
- **Comparar:** `compress()` en un `ByteArrayOutputStream`, midiendo con `System.nanoTime()`. WebP usa `WEBP_LOSSY` en Android 11+ y `WEBP` en versiones anteriores.
- **Guardar:** `insert` en `MediaStore.Images` con `RELATIVE_PATH = Pictures/UD3` e `IS_PENDING = 1`, se escribe el JPEG y se pone `IS_PENDING = 0` para que aparezca en la galería. No necesita permisos en Android 10+.
- **Girar la pantalla:** se guardan la URI de la foto y las rotaciones. Las barras y el interruptor conservan su valor solos.
