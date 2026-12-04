package es.prometeo.pmdm.ud3.e5;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import es.prometeo.pmdm.ud3.e5.databinding.ActivityMainBinding;

/**
 * E5 · Editor de fotos con filtros y exportación.
 * <ul>
 *   <li>Nivel 1: selector de fotos del sistema, carga reducida (lado mayor &lt; 1080 px,
 *       inSampleSize en Logcat) e interruptor de escala de grises.</li>
 *   <li>Nivel 2: SeekBar de brillo y contraste (una sola ColorMatrix) y botón de rotar 90°.</li>
 *   <li>Reto: comparar KB y ms de JPEG, PNG y WebP según la calidad y guardar en la galería
 *       (Pictures/UD3) con MediaStore.</li>
 * </ul>
 * Logcat: filtro tag:E5
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "E5";
    private static final int LADO_MAXIMO = 1080;     // el lado mayor debe quedar POR DEBAJO

    private static final String CLAVE_URI = "uri";
    private static final String CLAVE_GIROS = "giros";

    private ActivityMainBinding binding;

    private Uri uriFoto;          // null = imagen de ejemplo (paisaje.jpg)
    private Bitmap base;          // foto reducida y rotada, SIN filtros de color
    private Bitmap resultado;     // base + brillo/contraste/gris: lo que se ve, compara y guarda
    private int giros = 0;        // cuántas veces se ha rotado 90°

    // ---- Nivel 1: selector de fotos del sistema (no necesita permisos) ----
    private final ActivityResultLauncher<PickVisualMediaRequest> elegirFoto =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri == null) {
                    Log.d(TAG, "Selector cerrado sin elegir foto");
                    return;
                }
                Log.d(TAG, "Foto elegida: " + uri);
                uriFoto = uri;
                giros = 0;
                cargarYMostrar();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnElegir.setOnClickListener(v -> elegirFoto.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build()));

        // Nivel 1: gris · Nivel 2: brillo y contraste → todos recalculan la misma matriz
        binding.swGris.setOnCheckedChangeListener((b, marcado) -> aplicarFiltros());
        SeekBar.OnSeekBarChangeListener cambio = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progreso, boolean fromUser) {
                actualizarTextos();
                if (sb != binding.seekCalidad) aplicarFiltros();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        };
        binding.seekBrillo.setOnSeekBarChangeListener(cambio);
        binding.seekContraste.setOnSeekBarChangeListener(cambio);
        binding.seekCalidad.setOnSeekBarChangeListener(cambio);

        // Nivel 2: rotar 90°
        binding.btnRotar.setOnClickListener(v -> {
            if (base == null) return;
            giros = (giros + 1) % 4;
            base = rotar(base);
            aplicarFiltros();
        });

        // Reto
        binding.btnComparar.setOnClickListener(v -> comparar());
        binding.btnGuardar.setOnClickListener(v -> guardarEnGaleria());

        // Al girar la pantalla recupero qué foto era y cuántas veces estaba rotada.
        // Las SeekBar y el interruptor guardan su valor solos.
        if (savedInstanceState != null) {
            String u = savedInstanceState.getString(CLAVE_URI);
            uriFoto = u != null ? Uri.parse(u) : null;
            giros = savedInstanceState.getInt(CLAVE_GIROS, 0);
        }
        actualizarTextos();
        cargarYMostrar();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (uriFoto != null) outState.putString(CLAVE_URI, uriFoto.toString());
        outState.putInt(CLAVE_GIROS, giros);
    }

    // ===================== Nivel 1 · Carga reducida =====================

    private void cargarYMostrar() {
        try {
            base = cargarReducida();
        } catch (IOException | SecurityException e) {
            Log.e(TAG, "No se pudo abrir la foto", e);
            Toast.makeText(this, R.string.error_abrir, Toast.LENGTH_SHORT).show();
            uriFoto = null;
            return;
        }
        if (base == null) {
            Toast.makeText(this, R.string.error_abrir, Toast.LENGTH_SHORT).show();
            return;
        }
        for (int i = 0; i < giros; i++) base = rotar(base);
        binding.txtResultados.setText("");
        aplicarFiltros();
    }

    /**
     * Carga en dos pasadas: la primera solo mide (inJustDecodeBounds) y la segunda
     * decodifica con un inSampleSize (potencia de 2) para que el lado mayor quede por debajo de 1080 px.
     */
    private Bitmap cargarReducida() throws IOException {
        // 1ª pasada: solo medidas, no reserva memoria para los píxeles
        BitmapFactory.Options opciones = new BitmapFactory.Options();
        opciones.inJustDecodeBounds = true;
        decodificar(opciones);
        int ancho = opciones.outWidth, alto = opciones.outHeight;

        int inSampleSize = 1;
        while (Math.max(ancho, alto) / inSampleSize >= LADO_MAXIMO) inSampleSize *= 2;

        // 2ª pasada: ahora sí, reducida
        opciones.inJustDecodeBounds = false;
        opciones.inSampleSize = inSampleSize;
        Bitmap bmp = decodificar(opciones);
        if (bmp != null) {
            Log.d(TAG, "Original " + ancho + "x" + alto + " › inSampleSize=" + inSampleSize
                    + " › cargada " + bmp.getWidth() + "x" + bmp.getHeight()
                    + " (" + bmp.getByteCount() / 1024 + " KB en memoria)");
            binding.txtInfo.setText(getString(R.string.info_carga, ancho, alto, inSampleSize,
                    bmp.getWidth(), bmp.getHeight()));
        }
        return bmp;
    }

    /** Decodifica la foto elegida o, si no hay, la imagen de ejemplo paisaje.jpg. */
    private Bitmap decodificar(BitmapFactory.Options opciones) throws IOException {
        if (uriFoto == null) return BitmapFactory.decodeResource(getResources(), R.drawable.paisaje, opciones);
        try (InputStream in = getContentResolver().openInputStream(uriFoto)) {
            return BitmapFactory.decodeStream(in, null, opciones);
        }
    }

    // ===================== Nivel 2 · Filtros y rotación =====================

    private float brillo() {            // SeekBar 0..200 → -100..100
        return binding.seekBrillo.getProgress() - 100f;
    }

    private float contraste() {         // SeekBar 0..150 → 0,5..2,0
        return 0.5f + binding.seekContraste.getProgress() / 100f;
    }

    private int calidad() {             // SeekBar 0..95 → 5..100
        return binding.seekCalidad.getProgress() + 5;
    }

    /** Brillo, contraste y gris en una sola ColorMatrix, dibujada sobre un Bitmap nuevo. */
    private void aplicarFiltros() {
        if (base == null) return;
        float c = contraste();
        float b = brillo();
        float t = (1f - c) * 128f + b;   // desplazamiento: centra el contraste en 128 y suma el brillo
        ColorMatrix m = new ColorMatrix(new float[]{
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f});
        if (binding.swGris.isChecked()) {
            ColorMatrix g = new ColorMatrix();
            g.setSaturation(0f);          // saturación 0 = escala de grises
            m.postConcat(g);
        }
        Bitmap salida = Bitmap.createBitmap(base.getWidth(), base.getHeight(), Bitmap.Config.ARGB_8888);
        Paint pincel = new Paint(Paint.FILTER_BITMAP_FLAG);
        pincel.setColorFilter(new ColorMatrixColorFilter(m));
        new Canvas(salida).drawBitmap(base, 0f, 0f, pincel);
        resultado = salida;
        binding.img.setImageBitmap(resultado);
    }

    private static Bitmap rotar(Bitmap origen) {
        Matrix giro = new Matrix();
        giro.postRotate(90f);
        return Bitmap.createBitmap(origen, 0, 0, origen.getWidth(), origen.getHeight(), giro, true);
    }

    private void actualizarTextos() {
        binding.txtBrillo.setText(getString(R.string.brillo, (int) brillo()));
        binding.txtContraste.setText(getString(R.string.contraste, contraste()));
        binding.txtCalidad.setText(getString(R.string.calidad, calidad()));
    }

    // ===================== Reto · Comparar formatos =====================

    private void comparar() {
        if (resultado == null) return;
        int q = calidad();
        StringBuilder sb = new StringBuilder(getString(R.string.cabecera_tabla, q,
                resultado.getWidth(), resultado.getHeight()));
        sb.append(medir("JPEG", Bitmap.CompressFormat.JPEG, q));
        sb.append(medir("PNG ", Bitmap.CompressFormat.PNG, q));      // PNG ignora la calidad
        sb.append(medir("WebP", formatoWebp(), q));
        binding.txtResultados.setText(sb.toString());
    }

    /** Comprime en memoria y devuelve una línea con KB y milisegundos. */
    private String medir(String nombre, Bitmap.CompressFormat formato, int q) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        long t0 = System.nanoTime();
        resultado.compress(formato, q, salida);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        long kb = salida.size() / 1024;
        Log.d(TAG, nombre.trim() + " calidad " + q + " › " + kb + " KB en " + ms + " ms");
        return String.format(Locale.getDefault(), "%s  %6d KB  %5d ms%n", nombre, kb, ms);
    }

    /** WEBP_LOSSY existe desde Android 11; antes, WEBP (también con pérdida). */
    @SuppressWarnings("deprecation")
    private static Bitmap.CompressFormat formatoWebp() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP;
    }

    // ===================== Reto · Guardar en la galería =====================

    private void guardarEnGaleria() {
        if (resultado == null) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Toast.makeText(this, R.string.requiere_android10, Toast.LENGTH_LONG).show();
            return;
        }
        String nombre = "UD3_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".jpg";
        ContentValues valores = new ContentValues();
        valores.put(MediaStore.Images.Media.DISPLAY_NAME, nombre);
        valores.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        valores.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/UD3");
        valores.put(MediaStore.Images.Media.IS_PENDING, 1);     // oculta hasta terminar de escribir

        ContentResolver resolver = getContentResolver();
        Uri destino = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores);
        if (destino == null) {
            Toast.makeText(this, R.string.error_guardar, Toast.LENGTH_SHORT).show();
            return;
        }
        try (OutputStream out = resolver.openOutputStream(destino)) {
            if (out == null || !resultado.compress(Bitmap.CompressFormat.JPEG, calidad(), out)) {
                throw new IOException("compress() falló");
            }
        } catch (IOException e) {
            Log.e(TAG, "No se pudo guardar", e);
            resolver.delete(destino, null, null);
            Toast.makeText(this, R.string.error_guardar, Toast.LENGTH_SHORT).show();
            return;
        }
        valores.clear();
        valores.put(MediaStore.Images.Media.IS_PENDING, 0);      // ya visible en la galería
        resolver.update(destino, valores, null, null);
        Log.d(TAG, "Guardada en Pictures/UD3/" + nombre + " › " + destino);
        Toast.makeText(this, getString(R.string.guardada, nombre), Toast.LENGTH_LONG).show();
    }
}
