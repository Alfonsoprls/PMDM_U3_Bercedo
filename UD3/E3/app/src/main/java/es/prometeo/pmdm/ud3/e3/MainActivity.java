package es.prometeo.pmdm.ud3.e3;

import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import java.util.Arrays;
import java.util.Collections;

import es.prometeo.pmdm.ud3.e3.databinding.ActivityMainBinding;

/**
 * E3 · Reproductor de vídeo con subtítulos.
 * <ul>
 *   <li>Nivel 1: PlayerView que reproduce video_prueba.mp4 al abrir la app.</li>
 *   <li>Nivel 2: lista con vídeo local y en red, Anterior/Siguiente, título y estado en español.</li>
 *   <li>Reto: subtítulos VTT, mensaje de error comprensible con botón Reintentar
 *       y posición conservada al girar la pantalla.</li>
 * </ul>
 * El reproductor se crea en onStart() y se libera en onStop(). Logcat: filtro tag:E3
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "E3";
    // Vídeo de prueba que usa la app de demostración oficial de Media3
    private static final String URL_RED = "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4";

    private static final String CLAVE_INDICE = "indice";
    private static final String CLAVE_POSICION = "posicion";
    private static final String CLAVE_REPRODUCIR = "reproducir";

    private ActivityMainBinding binding;
    private ExoPlayer player;

    // Lo que hay que recordar para continuar donde se quedó (al volver o al girar)
    private int indice = 0;
    private long posicion = 0L;
    private boolean reproducirAlVolver = true;

    private final Player.Listener escucha = new Player.Listener() {
        @Override
        public void onPlaybackStateChanged(int playbackState) {
            String texto;
            switch (playbackState) {
                case Player.STATE_IDLE:      texto = getString(R.string.estado_idle); break;
                case Player.STATE_BUFFERING: texto = getString(R.string.estado_cargando); break;
                case Player.STATE_READY:     texto = getString(R.string.estado_listo); break;
                case Player.STATE_ENDED:     texto = getString(R.string.estado_terminado); break;
                default:                     texto = "?";
            }
            Log.d(TAG, "Estado › " + nombreEstado(playbackState) + " (" + texto + ")");
            // En IDLE tras un error dejo visible el mensaje de error, no lo piso
            if (playbackState == Player.STATE_IDLE && player != null && player.getPlayerError() != null) return;
            mostrarEstado(texto);
            if (playbackState != Player.STATE_IDLE) binding.btnReintentar.setVisibility(View.GONE);
        }

        @Override
        public void onIsPlayingChanged(boolean isPlaying) {
            Log.d(TAG, "¿Reproduciendo? " + isPlaying);
        }

        @Override
        public void onMediaItemTransition(@Nullable MediaItem mediaItem, int reason) {
            CharSequence titulo = mediaItem != null ? mediaItem.mediaMetadata.title : "";
            binding.txtTitulo.setText(titulo);
            Log.d(TAG, "Vídeo actual › " + titulo);
        }

        @Override
        public void onPlayerError(@NonNull PlaybackException error) {
            // Tras un error el reproductor vuelve a IDLE: para reintentar hay que llamar a prepare()
            Log.e(TAG, "Error de reproducción: " + error.getErrorCodeName(), error);
            mostrarEstado(mensajeError(error));
            binding.btnReintentar.setVisibility(View.VISIBLE);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Reto: al girar la pantalla la actividad se recrea; recupero dónde iba
        if (savedInstanceState != null) {
            indice = savedInstanceState.getInt(CLAVE_INDICE, 0);
            posicion = savedInstanceState.getLong(CLAVE_POSICION, 0L);
            reproducirAlVolver = savedInstanceState.getBoolean(CLAVE_REPRODUCIR, true);
            Log.d(TAG, "Recupero tras girar: vídeo " + indice + " en " + posicion + " ms");
        }

        // Nivel 2: botones de la lista
        binding.btnAnterior.setOnClickListener(v -> {
            if (player != null && player.hasPreviousMediaItem()) player.seekToPreviousMediaItem();
        });
        binding.btnSiguiente.setOnClickListener(v -> {
            if (player != null && player.hasNextMediaItem()) player.seekToNextMediaItem();
        });

        // Reto: reintentar tras un error
        binding.btnReintentar.setOnClickListener(v -> {
            if (player != null) {
                Log.d(TAG, "Reintentar › prepare()");
                binding.btnReintentar.setVisibility(View.GONE);
                player.prepare();
                player.play();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        iniciarReproductor();
    }

    @Override
    protected void onStop() {
        super.onStop();
        liberarReproductor();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // En Android 9+ esto se llama después de onStop (player ya liberado y datos guardados);
        // en versiones antiguas, antes: entonces leo los datos del reproductor
        if (player != null) guardarPosicion();
        outState.putInt(CLAVE_INDICE, indice);
        outState.putLong(CLAVE_POSICION, posicion);
        outState.putBoolean(CLAVE_REPRODUCIR, reproducirAlVolver);
    }

    private void iniciarReproductor() {
        Uri uriVideo = Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.video_prueba);
        Uri uriSubtitulos = Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.subtitulos);

        // Reto: subtítulos VTT en español, activos por defecto
        MediaItem.SubtitleConfiguration subs =
                new MediaItem.SubtitleConfiguration.Builder(uriSubtitulos)
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage("es")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build();

        MediaItem local = new MediaItem.Builder()
                .setUri(uriVideo)
                .setSubtitleConfigurations(Collections.singletonList(subs))
                .setMediaMetadata(new MediaMetadata.Builder().setTitle(getString(R.string.titulo_local)).build())
                .build();
        MediaItem red = new MediaItem.Builder()
                .setUri(URL_RED)
                .setMediaMetadata(new MediaMetadata.Builder().setTitle(getString(R.string.titulo_red)).build())
                .build();

        player = new ExoPlayer.Builder(this).build();
        binding.playerView.setPlayer(player);           // la vista muestra el vídeo, controles y subtítulos
        player.addListener(escucha);
        player.setMediaItems(Arrays.asList(local, red), indice, posicion);
        player.setPlayWhenReady(reproducirAlVolver);
        player.prepare();                               // IDLE › BUFFERING › READY
        Log.d(TAG, "Reproductor creado (vídeo " + indice + ", " + posicion + " ms)");
    }

    private void liberarReproductor() {
        if (player != null) {
            guardarPosicion();
            player.removeListener(escucha);
            player.release();                           // libera decodificadores: ¡imprescindible!
            player = null;
            Log.d(TAG, "Reproductor liberado (vídeo " + indice + ", " + posicion + " ms)");
        }
        binding.playerView.setPlayer(null);
    }

    private void guardarPosicion() {
        indice = player.getCurrentMediaItemIndex();
        posicion = player.getCurrentPosition();
        reproducirAlVolver = player.getPlayWhenReady();
    }

    private void mostrarEstado(String texto) {
        binding.txtEstado.setText(getString(R.string.estado, texto));
    }

    /** Traduce el código de error a algo que entienda cualquiera. */
    private String mensajeError(PlaybackException error) {
        switch (error.errorCode) {
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:
                return getString(R.string.error_sin_red);
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:
                return getString(R.string.error_tiempo);
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS:
            case PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND:
                return getString(R.string.error_no_encontrado);
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
                return getString(R.string.error_formato);
            default:
                return getString(R.string.error_generico, error.getErrorCodeName());
        }
    }

    private static String nombreEstado(int estado) {
        switch (estado) {
            case Player.STATE_IDLE: return "IDLE";
            case Player.STATE_BUFFERING: return "BUFFERING";
            case Player.STATE_READY: return "READY";
            case Player.STATE_ENDED: return "ENDED";
            default: return "?";
        }
    }
}
