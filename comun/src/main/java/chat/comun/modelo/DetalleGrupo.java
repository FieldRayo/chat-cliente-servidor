package chat.comun.modelo;

import java.io.Serializable;
import java.util.ArrayList;

/**
 * Un grupo con sus integrantes y su historial, para la Ventana 3.
 *
 * <ul>
 *   <li>Respuesta a {@code GRUPO_HISTORIAL} con el id del grupo en {@code para}: todo lleno.</li>
 *   <li>Petición {@code GRUPO_CREAR}: solo {@code grupo} (id 0 y el nombre) e {@code invitados}.</li>
 * </ul>
 */
public class DetalleGrupo implements Serializable {
    private static final long serialVersionUID = 1L;

    private final Grupo grupo;
    private final ArrayList<String> miembros;
    private final ArrayList<String> invitados;
    private final ArrayList<Mensaje> mensajes;

    public DetalleGrupo(Grupo grupo, ArrayList<String> miembros, ArrayList<String> invitados,
                        ArrayList<Mensaje> mensajes) {
        this.grupo = grupo;
        this.miembros = miembros;
        this.invitados = invitados;
        this.mensajes = mensajes;
    }

    /** Lo que manda el cliente para crear un grupo. */
    public static DetalleGrupo paraCrear(String nombre, ArrayList<String> invitados) {
        return new DetalleGrupo(new Grupo(0, nombre, 0, null), new ArrayList<>(), invitados, new ArrayList<>());
    }

    public Grupo getGrupo() { return grupo; }
    /** Integrantes que ya aceptaron, incluido el dueño. */
    public ArrayList<String> getMiembros() { return miembros; }
    /** Invitados que todavía no contestan; cuentan para la regla de mínimo 3. */
    public ArrayList<String> getInvitados() { return invitados; }
    /** Todo el historial del grupo, del más viejo al más nuevo. */
    public ArrayList<Mensaje> getMensajes() { return mensajes; }
}
