package es.prometeo.pmdm.ud3.e2;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import es.prometeo.pmdm.ud3.e2.databinding.ActivityMainBinding;

/**
 * E2 · Lista de reproducción que no se rompe con errores.
 * <ul>
 *   <li>Nivel 1: barra de progreso que avanza y permite saltar, con el tiempo 0:12 / 0:20.</li>
 *   <li>Nivel 2: lista circular con Anterior/Siguiente, «2/4 · Título» y paso automático.</li>
 *   <li>Reto: pista_rota.mp3 avisada y saltada sin cerrar la app, disco que gira solo
 *       mientras suena y pista (y posición) conservadas al girar la pantalla.</li>
 * </ul>
 * Logcat: filtro tag:E2
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "E2";

    // Claves para guardar el estado al girar la pantalla
    private static final String CLAVE_INDICE = "indice";
    private static final String CLAVE_POSICION = "posicion";
    private static final String CLAVE_SONANDO = "sonando";

    private enum Estado { INACTIVO, PREPARANDO, PREPARADO, REPRODUCIENDO, PAUSADO, COMPLETADO, ERROR }

    private ActivityMainBinding binding;
    private MediaPlayer player;
    private ObjectAnimator giro;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Estado estado = Estado.INACTIVO;

    // ---- La lista ----
    private final List<Pista> lista = new ArrayList<>();
    private int indice = 0;

    // Para no entrar en un bucle infinito si TODAS las pistas estuvieran rotas
    private int erroresSeguidos = 0;

    // Al pasar a segundo plano recuerdo si sonaba, para seguir al volver o tras girar
    private boolean seguirAlVolver = false;

    // Cada 200 ms se lee la posición y se mueve la barra
    private final Runnable actualizador = new Runnable() {
        @Override
        public void run() {
            if (player != null && estado == Estado.REPRODUCIENDO) {
                int actual = player.getCurrentPosition();
                binding.seek.setProgress(actual);
                binding.txtTiempo.setText(tiempo(actual, player.getDuration()));
            }
            handler.postDelayed(this, 200);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // ---- Nivel 2: la lista (la pista rota va metida a propósito para el reto) ----
        lista.add(new Pista("Pista 1 · Demo de clase", R.raw.pista1));
        lista.add(new Pista("Pista 2 · Arpegio en Do", R.raw.pista2));
        lista.add(new Pista("Pista rota · Archivo dañado", R.raw.pista_rota));
        lista.add(new Pista("Pista 3 · Paseo en La menor", R.raw.pista3));

        // ---- Reto: disco que gira con una animación de propiedad ----
        giro = ObjectAnimator.ofFloat(binding.imgDisco, View.ROTATION, 0f, 360f);
        giro.setDuration(4000);
        giro.setRepeatCount(ValueAnimator.INFINITE);
        giro.setInterpolator(new LinearInterpolator());   // velocidad constante

        binding.btnPlayPausa.setOnClickListener(v -> {
            switch (estado) {
                case PREPARADO:
                case PAUSADO:
                case COMPLETADO:
                    reproducir();
                    break;
                case REPRODUCIENDO:
                    pausar();
                    break;
                default:
                    Toast.makeText(this, getString(R.string.no_disponible, estado.name()), Toast.LENGTH_SHORT).show();
            }
        });

        // Si estaba sonando, la nueva pista también empieza a sonar
        binding.btnAnterior.setOnClickListener(v -> anterior(estado == Estado.REPRODUCIENDO));
        binding.btnSiguiente.setOnClickListener(v -> siguiente(estado == Estado.REPRODUCIENDO));

        // ---- Nivel 1: la barra permite saltar ----
        binding.seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                // Solo si la mueve la persona: si no, el Handler provocaría saltos constantes
                if (fromUser && player != null && estadoConDuracion()) {
                    player.seekTo(progress);
                    binding.txtTiempo.setText(tiempo(progress, player.getDuration()));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });

        // ---- Reto: recuperar la pista tras girar la pantalla ----
        int posicion = 0;
        boolean sonando = false;
        if (savedInstanceState != null) {
            indice = savedInstanceState.getInt(CLAVE_INDICE, 0);
            posicion = savedInstanceState.getInt(CLAVE_POSICION, 0);
            sonando = savedInstanceState.getBoolean(CLAVE_SONANDO, false);
            Log.d(TAG, "Recupero tras girar: pista " + indice + " en " + mmss(posicion) + " sonando=" + sonando);
        }
        preparar(sonando, posicion);
    }

    // ===================== Lista circular =====================

    private void siguiente(boolean reproducirAlPreparar) {
        indice = (indice + 1) % lista.size();                     // después de la última, la primera
        preparar(reproducirAlPreparar, 0);
    }

    private void anterior(boolean reproducirAlPreparar) {
        indice = (indice - 1 + lista.size()) % lista.size();      // antes de la primera, la última
        preparar(reproducirAlPreparar, 0);
    }

    /** «2/4 · Título» */
    private void mostrarPista() {
        Pista p = lista.get(indice);
        binding.txtPista.setText(getString(R.string.pista_actual, indice + 1, lista.size(), p.getTitulo()));
    }

    // ===================== MediaPlayer =====================

    /**
     * Prepara la pista {@link #indice}. Si reproducirAlPreparar es verdadero, empieza a
     * sonar en cuanto esté lista; posicionInicial sirve para continuar tras girar.
     */
    private void preparar(boolean reproducirAlPreparar, int posicionInicial) {
        liberar();
        mostrarPista();
        Pista pista = lista.get(indice);
        Uri uri = Uri.parse("android.resource://" + getPackageName() + "/" + pista.getResId());

        player = new MediaPlayer();
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());

        // Ya se puede reproducir: ajusto la barra con la duración
        player.setOnPreparedListener(mp -> {
            erroresSeguidos = 0;
            setEstado(Estado.PREPARADO);
            binding.seek.setMax(mp.getDuration());
            if (posicionInicial > 0) mp.seekTo(posicionInicial);
            binding.seek.setProgress(posicionInicial);
            binding.txtTiempo.setText(tiempo(posicionInicial, mp.getDuration()));
            if (reproducirAlPreparar) reproducir();
        });

        // Terminó la pista: paso automático a la siguiente
        player.setOnCompletionListener(mp -> {
            setEstado(Estado.COMPLETADO);
            giro.pause();
            Log.d(TAG, "Fin de «" + pista.getTitulo() + "» › paso a la siguiente");
            siguiente(true);
        });

        // Archivo dañado o formato no admitido: aviso y salto
        player.setOnErrorListener((mp, what, extra) -> {
            Log.e(TAG, "Error en «" + pista.getTitulo() + "»: what=" + what + " extra=" + extra);
            saltarPistaConError(pista, reproducirAlPreparar);
            return true;   // true = error gestionado: no se llama a onCompletion
        });

        try {
            player.setDataSource(this, uri);
            setEstado(Estado.PREPARANDO);
            player.prepareAsync();            // no bloquea la interfaz: avisa en onPrepared
        } catch (IOException e) {
            // El archivo no existe o no se puede abrir
            Log.e(TAG, "No se pudo abrir «" + pista.getTitulo() + "»", e);
            saltarPistaConError(pista, reproducirAlPreparar);
        }
    }

    private void saltarPistaConError(Pista pista, boolean reproducirAlPreparar) {
        setEstado(Estado.ERROR);
        giro.pause();
        erroresSeguidos++;
        if (erroresSeguidos >= lista.size()) {
            // Todas han fallado: me paro aquí en vez de dar vueltas sin fin
            Toast.makeText(this, R.string.todas_rotas, Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, getString(R.string.error_pista, pista.getTitulo()), Toast.LENGTH_LONG).show();
        // post(): salto después de salir del escuchador, no dentro de él
        handler.post(() -> siguiente(reproducirAlPreparar));
    }

    private void reproducir() {
        if (player == null) return;
        player.start();
        setEstado(Estado.REPRODUCIENDO);
        binding.btnPlayPausa.setText(R.string.pausa);
        // El disco gira solo mientras suena
        if (giro.isStarted()) giro.resume(); else giro.start();
    }

    private void pausar() {
        if (player == null) return;
        player.pause();
        setEstado(Estado.PAUSADO);
        binding.btnPlayPausa.setText(R.string.play);
        giro.pause();
    }

    private void liberar() {
        if (player != null) {
            player.release();
            player = null;
        }
        giro.cancel();
        binding.imgDisco.setRotation(0f);
        binding.btnPlayPausa.setText(R.string.play);
        binding.seek.setProgress(0);
        setEstado(Estado.INACTIVO);
    }

    /** Estados en los que getDuration() y seekTo() son válidos. */
    private boolean estadoConDuracion() {
        return estado == Estado.PREPARADO || estado == Estado.REPRODUCIENDO
                || estado == Estado.PAUSADO || estado == Estado.COMPLETADO;
    }

    // Cada cambio de estado se ve en pantalla y en Logcat (filtro: E2)
    private void setEstado(Estado nuevo) {
        estado = nuevo;
        binding.txtEstado.setText(getString(R.string.estado, nuevo.name()));
        Log.d(TAG, "Estado › " + nuevo);
    }

    // ===================== Tiempo =====================

    private static String mmss(int ms) {
        return String.format(Locale.getDefault(), "%d:%02d", ms / 60000, ms / 1000 % 60);
    }

    private static String tiempo(int actualMs, int totalMs) {
        return mmss(actualMs) + " / " + mmss(totalMs);
    }

    // ===================== Ciclo de vida =====================

    @Override
    protected void onStart() {
        super.onStart();
        handler.post(actualizador);
        // Si sonaba al salir, sigue sonando al volver
        if (seguirAlVolver && estado == Estado.PAUSADO) reproducir();
        seguirAlVolver = false;
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(actualizador);
        seguirAlVolver = (estado == Estado.REPRODUCIENDO);
        if (seguirAlVolver) pausar();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        int posicion = (player != null && estadoConDuracion()) ? player.getCurrentPosition() : 0;
        // Según la versión de Android esto se llama antes o después de onStop: miro las dos cosas
        boolean sonando = estado == Estado.REPRODUCIENDO || seguirAlVolver;
        outState.putInt(CLAVE_INDICE, indice);
        outState.putInt(CLAVE_POSICION, posicion);
        outState.putBoolean(CLAVE_SONANDO, sonando);
        Log.d(TAG, "Guardo: pista " + indice + " en " + mmss(posicion) + " sonando=" + sonando);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        liberar();
        super.onDestroy();
    }
}
