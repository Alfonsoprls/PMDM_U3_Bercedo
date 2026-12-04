package es.prometeo.pmdm.ud3.e1;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Bundle;
import android.util.Log;
import android.widget.SeekBar;

import androidx.appcompat.app.AppCompatActivity;

import es.prometeo.pmdm.ud3.e1.databinding.ActivityMainBinding;

/**
 * E1 · Botonera de sonidos con música de fondo.
 * <ul>
 *   <li>Nivel 1: tres efectos con un único SoundPool que se pueden solapar.</li>
 *   <li>Nivel 2: música en bucle con MediaPlayer (Play/Pausa) y volumen de 0 a 100.</li>
 *   <li>Reto: velocidad de los efectos (0,5x–2,0x), interruptor de silencio y recursos
 *       creados en onStart() y liberados en onStop().</li>
 * </ul>
 * Logcat: filtro tag:E1
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "E1";

    private ActivityMainBinding binding;

    // ---- SoundPool (efectos cortos) ----
    private SoundPool soundPool;
    private int idBeep, idBoing, idTambor;
    private int efectosListos = 0;
    private float velocidad = 1.0f;          // último parámetro de play(): 0,5 a 2,0

    // ---- MediaPlayer (música) ----
    private MediaPlayer musica;
    private int volumen = 80;                // 0..100, lo que marca la SeekBar
    private boolean silencio = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // ---- Nivel 1: cada botón lanza su efecto ----
        binding.btnBeep.setOnClickListener(v -> sonarEfecto(idBeep));
        binding.btnBoing.setOnClickListener(v -> sonarEfecto(idBoing));
        binding.btnTambor.setOnClickListener(v -> sonarEfecto(idTambor));

        // ---- Reto: velocidad de los efectos ----
        binding.seekVelocidad.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progreso, boolean fromUser) {
                velocidad = 0.5f + progreso / 100f;       // 0 → 0,5x · 50 → 1,0x · 150 → 2,0x
                binding.txtVelocidad.setText(getString(R.string.velocidad, velocidad));
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });

        // ---- Nivel 2: Play / Pausa de la música ----
        binding.btnPlayPausa.setOnClickListener(v -> alternarMusica());

        // ---- Nivel 2: volumen de 0 a 100 ----
        binding.seekVolumen.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progreso, boolean fromUser) {
                volumen = progreso;
                binding.txtVolumen.setText(getString(R.string.volumen, progreso));
                aplicarVolumen();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });

        // ---- Reto: silencio para efectos y música ----
        binding.swSilencio.setOnCheckedChangeListener((boton, marcado) -> {
            silencio = marcado;
            Log.d(TAG, "Silencio: " + marcado);
            aplicarVolumen();
        });
    }

    // ===================== Ciclo de vida (reto) =====================

    @Override
    protected void onStart() {
        super.onStart();
        Log.d(TAG, "onStart › creo el SoundPool y cargo los efectos");
        crearSoundPool();
    }

    @Override
    protected void onStop() {
        super.onStop();
        Log.d(TAG, "onStop › libero SoundPool y MediaPlayer");
        liberarSoundPool();
        liberarMusica();
        binding.btnPlayPausa.setText(R.string.play);
        mostrarMusica("parada");
    }

    // ===================== SoundPool =====================

    private void crearSoundPool() {
        AudioAttributes atributos = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        soundPool = new SoundPool.Builder()
                .setMaxStreams(6)                 // hasta 6 efectos sonando a la vez
                .setAudioAttributes(atributos)
                .build();

        efectosListos = 0;
        binding.txtEfectos.setText(R.string.efectos_cargando);
        // load() es asíncrono: hay que esperar a este aviso antes de poder reproducir
        soundPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
            Log.d(TAG, "Efecto " + sampleId + " cargado (status=" + status + ")");
            if (status == 0) efectosListos++;
            binding.txtEfectos.setText(getString(R.string.efectos_listos, efectosListos));
        });
        idBeep = soundPool.load(this, R.raw.efecto_beep, 1);
        idBoing = soundPool.load(this, R.raw.efecto_boing, 1);
        idTambor = soundPool.load(this, R.raw.efecto_tambor, 1);
    }

    private void sonarEfecto(int id) {
        if (soundPool == null || efectosListos < 3) return;
        if (silencio) return;                     // en silencio no suena nada
        // play(id, volIzq, volDer, prioridad, repeticiones, velocidad)
        int stream = soundPool.play(id, 1f, 1f, 1, 0, velocidad);
        Log.d(TAG, "Efecto " + id + " › stream " + stream + " a " + velocidad + "x");
    }

    private void liberarSoundPool() {
        if (soundPool != null) {
            soundPool.release();                  // libera la memoria nativa de los efectos
            soundPool = null;
            Log.d(TAG, "SoundPool liberado");
        }
    }

    // ===================== MediaPlayer =====================

    private void alternarMusica() {
        if (musica == null) {
            // create() devuelve el reproductor ya PREPARADO
            musica = MediaPlayer.create(this, R.raw.pista2);
            if (musica == null) {
                Log.e(TAG, "No se pudo crear el MediaPlayer");
                return;
            }
            musica.setLooping(true);              // al terminar vuelve a empezar
            aplicarVolumen();
        }
        if (musica.isPlaying()) {
            musica.pause();
            binding.btnPlayPausa.setText(R.string.play);
            mostrarMusica("en pausa");
        } else {
            musica.start();
            binding.btnPlayPausa.setText(R.string.pausa);
            mostrarMusica("sonando en bucle");
        }
    }

    /** setVolume espera de 0 a 1, la SeekBar va de 0 a 100. Con silencio, 0. */
    private void aplicarVolumen() {
        if (musica == null) return;
        float v = silencio ? 0f : volumen / 100f;
        musica.setVolume(v, v);
    }

    private void mostrarMusica(String estado) {
        binding.txtMusica.setText(getString(R.string.musica_estado, estado));
        Log.d(TAG, "Música › " + estado);
    }

    private void liberarMusica() {
        if (musica != null) {
            musica.release();                     // libera el decodificador
            musica = null;
            Log.d(TAG, "MediaPlayer liberado");
        }
    }
}
