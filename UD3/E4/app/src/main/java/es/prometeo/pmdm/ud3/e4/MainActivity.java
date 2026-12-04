package es.prometeo.pmdm.ud3.e4;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import es.prometeo.pmdm.ud3.e4.databinding.ActivityMainBinding;

/**
 * E4 · Grabadora de notas de voz.
 * <ul>
 *   <li>Nivel 1: RECORD_AUDIO en el manifiesto y pedido al pulsar Grabar, con explicación
 *       si ya se denegó antes; si se deniega, la app sigue funcionando.</li>
 *   <li>Nivel 2: graba nota_AAAAMMDD_HHMMSS.m4a (MPEG_4 + AAC), muestra nombre y tamaño en KB
 *       y permite escuchar la última nota con MediaPlayer.</li>
 *   <li>Reto: cronómetro, medidor de nivel cada 100 ms, grabaciones de menos de 1 s
 *       descartadas y parada automática al pasar a segundo plano.</li>
 * </ul>
 * Patrón de permisos tomado de P4_Camara. Logcat: filtro tag:E4
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "E4";
    private static final long DURACION_MINIMA_MS = 1000;
    private static final long INTERVALO_MS = 100;

    private ActivityMainBinding binding;

    private MediaRecorder grabadora;
    private MediaPlayer reproductor;
    private File archivoActual;          // el que se está grabando
    private File ultimaNota;             // la última guardada bien
    private long inicioGrabacion;        // SystemClock.elapsedRealtime() al empezar

    private final Handler handler = new Handler(Looper.getMainLooper());

    // ---- Nivel 1: contrato moderno para pedir un permiso (igual que en P4) ----
    private final ActivityResultLauncher<String> pedirPermiso =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), concedido -> {
                Log.d(TAG, "Permiso de micrófono concedido: " + concedido);
                if (concedido) {
                    grabar();
                } else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                    // Denegado y el sistema ya no volverá a preguntar: solo queda ir a Ajustes
                    binding.txtEstado.setText(R.string.sin_permiso_ajustes);
                } else {
                    binding.txtEstado.setText(R.string.sin_permiso);
                    Toast.makeText(this, R.string.sin_permiso, Toast.LENGTH_SHORT).show();
                }
            });

    // ---- Reto: cada 100 ms actualizo cronómetro y nivel del micrófono ----
    private final Runnable medidor = new Runnable() {
        @Override
        public void run() {
            if (grabadora == null) return;
            long ms = SystemClock.elapsedRealtime() - inicioGrabacion;
            binding.txtCronometro.setText(mmss(ms));
            // Amplitud máxima desde la última llamada: de 0 (silencio) a 32767
            binding.barNivel.setProgress(grabadora.getMaxAmplitude());
            handler.postDelayed(this, INTERVALO_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnGrabar.setOnClickListener(v -> {
            if (grabadora != null) parar();          // el mismo botón pasa a «Parar»
            else comprobarPermisoYGrabar();
        });
        binding.btnEscuchar.setOnClickListener(v -> {
            if (reproductor != null) pararEscucha();
            else escuchar();
        });

        buscarUltimaNota();
    }

    // ===================== Nivel 1 · Permiso =====================

    private void comprobarPermisoYGrabar() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            // 1) Ya hay permiso: grabo
            grabar();
        } else if (shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            // 2) Lo denegó antes: explico para qué lo quiero y después lo pido
            new AlertDialog.Builder(this)
                    .setTitle(R.string.dialogo_titulo)
                    .setMessage(R.string.dialogo_texto)
                    .setPositiveButton(R.string.dialogo_ok,
                            (d, w) -> pedirPermiso.launch(Manifest.permission.RECORD_AUDIO))
                    .setNegativeButton(R.string.dialogo_cancelar,
                            (d, w) -> binding.txtEstado.setText(R.string.sin_permiso))
                    .show();
        } else {
            // 3) Primera vez (o denegado para siempre): lo pido directamente
            pedirPermiso.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    // ===================== Nivel 2 · Grabar =====================

    private void grabar() {
        pararEscucha();

        // Carpeta propia de la app: no necesita permiso de almacenamiento
        File carpeta = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        String fecha = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        archivoActual = new File(carpeta, "nota_" + fecha + ".m4a");

        grabadora = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new MediaRecorder(this) : new MediaRecorder();
        try {
            // El orden es obligatorio: fuente › contenedor › códec › archivo › prepare › start
            grabadora.setAudioSource(MediaRecorder.AudioSource.MIC);
            grabadora.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);   // contenedor .m4a
            grabadora.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);      // códec
            grabadora.setOutputFile(archivoActual.getAbsolutePath());
            grabadora.prepare();
            grabadora.start();
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "No se pudo empezar a grabar", e);
            liberarGrabadora();
            borrar(archivoActual);
            Toast.makeText(this, R.string.error_grabar, Toast.LENGTH_SHORT).show();
            return;
        }

        inicioGrabacion = SystemClock.elapsedRealtime();
        Log.d(TAG, "Grabando en " + archivoActual.getAbsolutePath());
        binding.btnGrabar.setText(R.string.parar);
        binding.btnEscuchar.setEnabled(false);
        binding.txtEstado.setText(getString(R.string.grabando, archivoActual.getName()));
        handler.post(medidor);
    }

    private void parar() {
        if (grabadora == null) return;
        handler.removeCallbacks(medidor);
        long duracion = SystemClock.elapsedRealtime() - inicioGrabacion;
        boolean correcta = true;
        try {
            grabadora.stop();
        } catch (RuntimeException e) {
            // stop() lanza RuntimeException si no llegó a grabar datos válidos (muy corta)
            Log.w(TAG, "stop() falló: grabación sin datos", e);
            correcta = false;
        }
        liberarGrabadora();

        if (!correcta || duracion < DURACION_MINIMA_MS) {
            // Reto: menos de 1 s → se descarta
            borrar(archivoActual);
            Log.d(TAG, "Grabación de " + duracion + " ms descartada");
            Toast.makeText(this, R.string.demasiado_corta, Toast.LENGTH_SHORT).show();
            binding.txtEstado.setText(R.string.demasiado_corta);
        } else {
            ultimaNota = archivoActual;
            long kb = ultimaNota.length() / 1024;
            Log.d(TAG, "Guardada " + ultimaNota.getAbsolutePath() + " (" + kb + " KB, " + duracion + " ms)");
            binding.txtEstado.setText(getString(R.string.guardada, ultimaNota.getName(), kb));
        }
        archivoActual = null;
        binding.btnGrabar.setText(R.string.grabar);
        binding.barNivel.setProgress(0);
        binding.btnEscuchar.setEnabled(ultimaNota != null);
    }

    private void liberarGrabadora() {
        if (grabadora != null) {
            grabadora.release();
            grabadora = null;
        }
    }

    // ===================== Nivel 2 · Escuchar =====================

    private void escuchar() {
        if (ultimaNota == null || !ultimaNota.exists()) return;
        reproductor = new MediaPlayer();
        try {
            reproductor.setDataSource(ultimaNota.getAbsolutePath());
            reproductor.prepare();            // archivo local y corto: se puede preparar de forma síncrona
        } catch (IOException e) {
            Log.e(TAG, "No se pudo reproducir la nota", e);
            pararEscucha();
            Toast.makeText(this, R.string.error_escuchar, Toast.LENGTH_SHORT).show();
            return;
        }
        reproductor.setOnCompletionListener(mp -> pararEscucha());
        reproductor.start();
        Log.d(TAG, "Escuchando " + ultimaNota.getName());
        binding.btnEscuchar.setText(R.string.detener_escucha);
        binding.txtEstado.setText(getString(R.string.reproduciendo, ultimaNota.getName()));
    }

    private void pararEscucha() {
        if (reproductor != null) {
            reproductor.release();
            reproductor = null;
        }
        binding.btnEscuchar.setText(R.string.escuchar);
    }

    // ===================== Utilidades =====================

    /** Al abrir la app, busca la nota más reciente que ya hubiera en la carpeta. */
    private void buscarUltimaNota() {
        File carpeta = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        File[] notas = carpeta != null
                ? carpeta.listFiles((dir, nombre) -> nombre.startsWith("nota_") && nombre.endsWith(".m4a"))
                : null;
        if (notas == null) return;
        for (File f : notas) {
            if (ultimaNota == null || f.lastModified() > ultimaNota.lastModified()) ultimaNota = f;
        }
        if (ultimaNota != null) {
            binding.btnEscuchar.setEnabled(true);
            binding.txtEstado.setText(getString(R.string.ultima, ultimaNota.getName(), ultimaNota.length() / 1024));
        }
    }

    private void borrar(File f) {
        if (f != null && f.exists() && !f.delete()) Log.w(TAG, "No se pudo borrar " + f);
    }

    private static String mmss(long ms) {
        return String.format(Locale.getDefault(), "%d:%02d", ms / 60000, ms / 1000 % 60);
    }

    // ===================== Ciclo de vida =====================

    @Override
    protected void onStop() {
        super.onStop();
        // Reto: si la app pasa a segundo plano mientras graba, se para la grabación
        if (grabadora != null) {
            Log.d(TAG, "onStop › paro la grabación");
            parar();
        }
        pararEscucha();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        liberarGrabadora();
        pararEscucha();
        super.onDestroy();
    }
}
