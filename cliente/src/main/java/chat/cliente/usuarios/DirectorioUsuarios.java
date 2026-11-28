package chat.cliente.usuarios;

import chat.comun.modelo.Usuario;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

/**
 * Quién está conectado y quién no, según lo que avisa el servidor. Es solo datos (sin Swing),
 * para que {@link VentanaUsuarios} se limite a dibujarlo.
 * Nunca incluye al usuario de esta sesión: uno no se escribe a sí mismo.
 */
class DirectorioUsuarios {
    private final String yo;
    private final TreeSet<String> conectados = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private final TreeSet<String> desconectados = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

    DirectorioUsuarios(String yo) {
        this.yo = yo;
    }

    /** Reemplaza todo con la lista completa que mandó el servidor (respuesta a LISTA_USUARIOS). */
    void cargar(Collection<Usuario> todos) {
        conectados.clear();
        desconectados.clear();
        for (Usuario u : todos) {
            if (u.getNombreUsuario().equals(yo)) continue;
            (u.isConectado() ? conectados : desconectados).add(u.getNombreUsuario());
        }
    }

    /** USUARIO_CONECTADO. Un usuario que no estaba en la lista (se registró hace poco) se agrega. */
    void marcarConectado(String nombre) {
        if (nombre == null || nombre.equals(yo)) return;
        desconectados.remove(nombre);
        conectados.add(nombre);
    }

    /** USUARIO_DESCONECTADO. */
    void marcarDesconectado(String nombre) {
        if (nombre == null || nombre.equals(yo)) return;
        conectados.remove(nombre);
        desconectados.add(nombre);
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
