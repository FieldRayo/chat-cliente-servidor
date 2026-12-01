package chat.cliente.chatamigos;

import chat.comun.modelo.Usuario;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * Quiénes son mis amigos y cuáles están conectados. Es solo datos (sin Swing), para que
 * {@link VentanaAmigos} se limite a dibujarlo.
 *
 * <p>La diferencia con el directorio de la ventana 1 es que aquí solo entran los usuarios que
 * ya aceptaron la amistad, y que estar desconectado no impide escribirles.
 */
class DirectorioAmigos {
    /**
     * Alfabético sin importar mayúsculas, pero «Ana» y «ana» son usuarios distintos (la BD distingue
     * mayúsculas en nombre_usuario), así que el desempate los mantiene separados.
     */
    private static final Comparator<String> ORDEN =
            String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());

    private final String yo;
    private final TreeSet<String> conectados = new TreeSet<>(ORDEN);
    private final TreeSet<String> desconectados = new TreeSet<>(ORDEN);

    DirectorioAmigos(String yo) {
        this.yo = yo;
    }

    /** Reemplaza todo con la lista que mandó el servidor (respuesta a LISTA_AMIGOS). */
    void cargar(Collection<Usuario> amigos) {
        conectados.clear();
        desconectados.clear();
        for (Usuario u : amigos) {
            if (u.getNombreUsuario().equals(yo)) continue;
            (u.isConectado() ? conectados : desconectados).add(u.getNombreUsuario());
        }
    }

    /** USUARIO_CONECTADO. Solo mueve de lista a quien YA es amigo: los demás no salen aquí. */
    void marcarConectado(String nombre) {
        if (nombre == null || nombre.equals(yo) || !esAmigo(nombre)) return;
        desconectados.remove(nombre);
        conectados.add(nombre);
    }

    /** USUARIO_DESCONECTADO. El amigo sigue en la lista: aquí sí se le puede escribir. */
    void marcarDesconectado(String nombre) {
        if (nombre == null || nombre.equals(yo) || !esAmigo(nombre)) return;
        conectados.remove(nombre);
        desconectados.add(nombre);
    }

    /** Lo usa ELIMINAR_AMIGO: deja de ser amigo y desaparece de las dos listas. */
    void quitar(String nombre) {
        if (nombre == null) return;
        conectados.remove(nombre);
        desconectados.remove(nombre);
    }

    boolean esAmigo(String nombre) {
        return conectados.contains(nombre) || desconectados.contains(nombre);
    }

    boolean estaConectado(String nombre) {
        return conectados.contains(nombre);
    }

    List<String> getConectados() {
        return new ArrayList<>(conectados);
    }

    List<String> getDesconectados() {
        return new ArrayList<>(desconectados);
    }
}
