package es.prometeo.pmdm.ud3.e2;

/**
 * Una pista de la lista: el título que se ve y el recurso de res/raw que suena.
 */
public class Pista {

    private final String titulo;
    private final int resId;

    public Pista(String titulo, int resId) {
        this.titulo = titulo;
        this.resId = resId;
    }

    public String getTitulo() {
        return titulo;
    }

    public int getResId() {
        return resId;
    }
}
