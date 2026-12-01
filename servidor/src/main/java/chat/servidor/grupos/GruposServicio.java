package chat.servidor.grupos;

import chat.comun.modelo.DetalleGrupo;
import chat.comun.modelo.Grupo;
import chat.comun.modelo.Usuario;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;
import chat.servidor.bd.AmistadDAO;
import chat.servidor.bd.GrupoDAO;
import chat.servidor.bd.UsuarioDAO;
import chat.servidor.nucleo.ManejadorCliente;
import chat.servidor.nucleo.Servicio;
import chat.servidor.nucleo.Sesiones;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Lógica de la Ventana 3: Grupos (servidor). Todas las reglas se validan aquí, no en el cliente.
 *
 * <p>Peticiones; {@code para} es el id del grupo como texto, salvo en las dos primeras:
 * <ul>
 *   <li>{@code GRUPO_HISTORIAL} sin {@code para}: mis grupos. Contesta OK con {@code ArrayList<Grupo>} y
 *       vuelve a mandar mis invitaciones pendientes como {@code GRUPO_INVITAR}.</li>
 *   <li>{@code GRUPO_CREAR}: {@code datos} = {@link DetalleGrupo#paraCrear}. Contesta OK con el {@link Grupo}.</li>
 *   <li>{@code GRUPO_HISTORIAL}: contesta OK con el {@link DetalleGrupo} completo (integrantes e historial).</li>
 *   <li>{@code GRUPO_MSG}: {@code datos} = texto. Se guarda siempre y se reenvía a los integrantes conectados.</li>
 *   <li>{@code GRUPO_RESPUESTA}: {@code datos} = Boolean (true = aceptar la invitación).</li>
 *   <li>{@code GRUPO_SALIR}: cualquiera. Si sale el dueño, el grupo pasa al integrante más antiguo.</li>
 *   <li>Solo el dueño: {@code GRUPO_INVITAR} ({@code datos} = amigo), {@code GRUPO_QUITAR} ({@code datos} =
 *       usuario), {@code GRUPO_RENOMBRAR} ({@code datos} = nombre nuevo) y {@code GRUPO_ELIMINAR}.</li>
 * </ul>
 *
 * <p>Avisos que manda el servidor sin que se los pidan:
 * <ul>
 *   <li>{@code GRUPO_INVITAR(de = dueño, para = invitado, datos = Grupo)}: la invitación, que se muestra en el
 *       chat de amigos (10), más un {@code NOTIFICACION} de texto.</li>
 *   <li>{@code GRUPO_MSG(de = emisor, para = id del grupo, datos = texto)}: mensaje nuevo.</li>
 *   <li>{@code GRUPO_HISTORIAL(datos = ArrayList<Grupo>)}: la lista de grupos de cada afectado por un cambio.</li>
 * </ul>
 *
 * <p>Regla de mínimo 3: los invitados cuentan como integrantes. Si alguien rechaza, sale o lo quitan y
 * quedan menos de 3, el grupo se elimina con todo su historial ({@link #revisarMinimo}).
 */
public class GruposServicio implements Servicio {
    /** Largo máximo de un mensaje; el mismo tope que en las otras ventanas. */
    public static final int MAX_LONGITUD = 1000;
    public static final int MAX_NOMBRE = 40;

    private static final UsuarioDAO USUARIOS = new UsuarioDAO();
    private static final GrupoDAO GRUPOS = new GrupoDAO();
    private final AmistadDAO amistades = new AmistadDAO();

    /** Sincronizado: la regla de mínimo 3 se revisa y se aplica sin que otra petición se cruce. */
    @Override
    public synchronized void atender(Paquete peticion, ManejadorCliente remitente) {
        Usuario yo = USUARIOS.buscarPorNombre(remitente.getUsuario());
        if (yo == null) {
            remitente.enviar(Paquete.error(peticion, "Tu cuenta ya no existe."));
            return;
        }
        if (peticion.getTipo() == Tipo.GRUPO_CREAR) {
            crear(peticion, remitente, yo);
            return;
        }
        if (peticion.getTipo() == Tipo.GRUPO_HISTORIAL && peticion.getPara() == null) {
            listar(peticion, remitente, yo);
            return;
        }
        Grupo grupo = grupoDe(peticion);
        if (grupo == null) {
            remitente.enviar(Paquete.error(peticion, "Ese grupo ya no existe."));
            return;
        }
        switch (peticion.getTipo()) {
            case GRUPO_HISTORIAL -> detalle(peticion, remitente, yo, grupo);
            case GRUPO_MSG -> mensaje(peticion, remitente, yo, grupo);
            case GRUPO_RESPUESTA -> responder(peticion, remitente, yo, grupo);
            case GRUPO_SALIR -> salir(peticion, remitente, yo, grupo);
            case GRUPO_INVITAR -> invitar(peticion, remitente, yo, grupo);
            case GRUPO_QUITAR -> quitar(peticion, remitente, yo, grupo);
            case GRUPO_RENOMBRAR -> renombrar(peticion, remitente, yo, grupo);
            case GRUPO_ELIMINAR -> eliminar(peticion, remitente, yo, grupo);
            default -> remitente.enviar(Paquete.error(peticion, "Petición no válida para grupos."));
        }
    }

    // ------------------------------------------------------------------ consultar

    private void listar(Paquete peticion, ManejadorCliente remitente, Usuario yo) {
        remitente.enviar(Paquete.ok(peticion, new ArrayList<>(GRUPOS.gruposDe(yo.getId()))));
        for (Grupo invitacion : GRUPOS.invitacionesDe(yo.getId())) {
            remitente.enviar(invitacion(invitacion, yo.getNombreUsuario()));
        }
    }

    private void detalle(Paquete peticion, ManejadorCliente remitente, Usuario yo, Grupo grupo) {
        ArrayList<String> miembros = nombres(GRUPOS.miembros(grupo.getId()));
        if (!miembros.contains(yo.getNombreUsuario())) {
            remitente.enviar(Paquete.error(peticion, "No eres integrante del grupo «" + grupo.getNombre() + "»."));
            return;
        }
        remitente.enviar(Paquete.ok(peticion, new DetalleGrupo(grupo, miembros,
                new ArrayList<>(GRUPOS.invitados(grupo.getId())), new ArrayList<>(GRUPOS.historial(grupo.getId())))));
    }

    // ------------------------------------------------------------------ crear e invitar

    private void crear(Paquete peticion, ManejadorCliente remitente, Usuario yo) {
        if (!(peticion.getDatos() instanceof DetalleGrupo pedido) || pedido.getGrupo() == null
                || pedido.getInvitados() == null) {
            remitente.enviar(Paquete.error(peticion, "Datos del grupo no válidos."));
            return;
        }
        String nombre = validarNombre(pedido.getGrupo().getNombre(), peticion, remitente);
        if (nombre == null) return;

        Set<String> elegidos = new LinkedHashSet<>();
        for (String invitado : pedido.getInvitados()) {
            if (invitado != null && !invitado.isBlank()) elegidos.add(invitado.trim());
        }
        elegidos.remove(yo.getNombreUsuario());
        if (elegidos.size() + 1 < GrupoDAO.MINIMO_MIEMBROS) {
            remitente.enviar(Paquete.error(peticion,
                    "Invita al menos a 2 amigos: el grupo necesita 3 integrantes contándote a ti."));
            return;
        }
        List<Usuario> invitados = new ArrayList<>();
        for (String nombreInvitado : elegidos) {
            Usuario amigo = USUARIOS.buscarPorNombre(nombreInvitado);
            if (amigo == null || !amistades.sonAmigos(yo.getId(), amigo.getId())) {
                remitente.enviar(Paquete.error(peticion, "Solo puedes invitar a tus amigos: "
                        + nombreInvitado + " no es tu amigo."));
                return;
            }
            invitados.add(amigo);
        }

        Grupo grupo = GRUPOS.buscar(GRUPOS.crear(nombre, yo.getId(), invitados.stream().map(Usuario::getId).toList()));
        remitente.enviar(Paquete.ok(peticion, grupo));
        actualizarListas(List.of(yo.getNombreUsuario()));
        for (Usuario invitado : invitados) {
            mandarInvitacion(grupo, invitado.getNombreUsuario());
        }
    }

    private void invitar(Paquete peticion, ManejadorCliente remitente, Usuario yo, Grupo grupo) {
        if (!soyDueno(peticion, remitente, yo, grupo, "agregar integrantes")) return;
        Usuario amigo = usuarioEnDatos(peticion);
        if (amigo == null || amigo.getId() == yo.getId() || !amistades.sonAmigos(yo.getId(), amigo.getId())) {
            remitente.enviar(Paquete.error(peticion, "Solo puedes invitar a tus amigos."));
            return;
        }
        if (!GRUPOS.agregarInvitado(grupo.getId(), amigo.getId())) {
            remitente.enviar(Paquete.error(peticion, amigo.getNombreUsuario() + " ya está en el grupo o ya fue invitado."));
            return;
        }
        remitente.enviar(Paquete.ok(peticion, "Invitaste a " + amigo.getNombreUsuario() + " al grupo «"
                + grupo.getNombre() + "»."));
        mandarInvitacion(grupo, amigo.getNombreUsuario());
        actualizarListas(GRUPOS.participantes(grupo.getId()));
    }

    private void responder(Paquete peticion, ManejadorCliente remitente, Usuario yo, Grupo grupo) {
        if (!(peticion.getDatos() instanceof Boolean aceptar)) {
            remitente.enviar(Paquete.error(peticion, "Respuesta no válida."));
            return;
        }
        boolean hecho = aceptar
                ? GRUPOS.aceptarInvitacion(grupo.getId(), yo.getId())
                : GRUPOS.rechazarInvitacion(grupo.getId(), yo.getId());
        if (!hecho) {
            remitente.enviar(Paquete.error(peticion, "Ya no tienes una invitación al grupo «" + grupo.getNombre() + "»."));
            return;
        }
        if (aceptar) {
            remitente.enviar(Paquete.ok(peticion, "Te uniste al grupo «" + grupo.getNombre() + "»."));
            notificar(grupo.getNombreDueno(), yo.getNombreUsuario() + " se unió al grupo «" + grupo.getNombre() + "».");
            actualizarListas(GRUPOS.participantes(grupo.getId()));
            return;
        }
        remitente.enviar(Paquete.ok(peticion, "Rechazaste la invitación al grupo «" + grupo.getNombre() + "»."));
        notificar(grupo.getNombreDueno(), yo.getNombreUsuario() + " rechazó la invitación al grupo «"
                + grupo.getNombre() + "».");
        if (!revisarMinimo(grupo.getId())) actualizarListas(GRUPOS.participantes(grupo.getId()));
    }

    // ------------------------------------------------------------------ chat

    private void mensaje(Paquete peticion, ManejadorCliente remitente, Usuario yo, Grupo grupo) {
        if (!(peticion.getDatos() instanceof String texto) || texto.isBlank()) {
            remitente.enviar(Paquete.error(peticion, "El mensaje está vacío."));
            return;
        }
        if (texto.length() > MAX_LONGITUD) {
            remitente.enviar(Paquete.error(peticion, "El mensaje es demasiado largo (máximo " + MAX_LONGITUD + ")."));
            return;
        }
        // Solo guarda si es integrante aceptado; el dueño puede escribir aunque nadie haya aceptado todavía.
        if (!GRUPOS.guardarMensaje(grupo.getId(), yo.getId(), texto)) {
            remitente.enviar(Paquete.error(peticion, "No eres integrante del grupo «" + grupo.getNombre() + "»."));
            return;
        }
        Paquete aviso = new Paquete(Tipo.GRUPO_MSG, yo.getNombreUsuario(), String.valueOf(grupo.getId()), texto);
        for (Usuario miembro : GRUPOS.miembros(grupo.getId())) {
            if (miembro.getId() != yo.getId()) Sesiones.enviarA(miembro.getNombreUsuario(), aviso);
        }
        remitente.enviar(Paquete.ok(peticion, "enviado"));
    }

    // ------------------------------------------------------------------ salir y administrar

    private void salir(Paquete peticion, ManejadorCliente remitente, Usuario yo, Grupo grupo) {
        if (!nombres(GRUPOS.miembros(grupo.getId())).contains(yo.getNombreUsuario())) {
            remitente.enviar(Paquete.error(peticion, "No eres integrante del grupo «" + grupo.getNombre() + "»."));
            return;
        }
        GRUPOS.quitarMiembro(grupo.getId(), yo.getId());
        remitente.enviar(Paquete.ok(peticion, "Saliste del grupo «" + grupo.getNombre() + "»."));
        actualizarListas(List.of(yo.getNombreUsuario()));
        if (revisarMinimo(grupo.getId())) return;

        for (String otro : GRUPOS.participantes(grupo.getId())) {
            notificar(otro, yo.getNombreUsuario() + " salió del grupo «" + grupo.getNombre() + "».");
        }
        if (grupo.getIdDueno() == yo.getId()) {
            int sucesor = GRUPOS.sucesor(grupo.getId(), yo.getId());
            GRUPOS.cambiarDueno(grupo.getId(), sucesor);
            Grupo actualizado = GRUPOS.buscar(grupo.getId());
            notificar(actualizado.getNombreDueno(), "Ahora eres el dueño del grupo «" + grupo.getNombre() + "».");
        }
        actualizarListas(GRUPOS.participantes(grupo.getId()));
    }

    private void quitar(Paquete peticion, ManejadorCliente remitente, Usuario yo, Grupo grupo) {
        if (!soyDueno(peticion, remitente, yo, grupo, "quitar integrantes")) return;
        Usuario quitado = usuarioEnDatos(peticion);
        if (quitado != null && quitado.getId() == yo.getId()) {
            remitente.enviar(Paquete.error(peticion, "Para irte del grupo usa «Salir del grupo»."));
            return;
        }
        if (quitado == null || !GRUPOS.quitarMiembro(grupo.getId(), quitado.getId())) {
            remitente.enviar(Paquete.error(peticion, "Esa persona no está en el grupo."));
            return;
        }
        remitente.enviar(Paquete.ok(peticion, "Quitaste a " + quitado.getNombreUsuario() + " del grupo."));
        notificar(quitado.getNombreUsuario(), yo.getNombreUsuario() + " te quitó del grupo «" + grupo.getNombre() + "».");
        actualizarListas(List.of(quitado.getNombreUsuario()));
        if (!revisarMinimo(grupo.getId())) actualizarListas(GRUPOS.participantes(grupo.getId()));
    }

    private void renombrar(Paquete peticion, ManejadorCliente remitente, Usuario yo, Grupo grupo) {
        if (!soyDueno(peticion, remitente, yo, grupo, "cambiar el nombre")) return;
        String nombre = validarNombre(peticion.getDatos() instanceof String s ? s : null, peticion, remitente);
        if (nombre == null) return;
        GRUPOS.renombrar(grupo.getId(), nombre);
        remitente.enviar(Paquete.ok(peticion, "El grupo ahora se llama «" + nombre + "»."));
        actualizarListas(GRUPOS.participantes(grupo.getId()));
    }

    private void eliminar(Paquete peticion, ManejadorCliente remitente, Usuario yo, Grupo grupo) {
        if (!soyDueno(peticion, remitente, yo, grupo, "eliminar el grupo")) return;
        List<String> participantes = GRUPOS.participantes(grupo.getId());
        GRUPOS.eliminar(grupo.getId());
        remitente.enviar(Paquete.ok(peticion, "Eliminaste el grupo «" + grupo.getNombre() + "» y su historial."));
        for (String otro : participantes) {
            if (!otro.equals(yo.getNombreUsuario())) {
                notificar(otro, yo.getNombreUsuario() + " eliminó el grupo «" + grupo.getNombre() + "».");
            }
        }
        actualizarListas(participantes);
    }

    // ------------------------------------------------------------------ reglas compartidas

    /**
     * Si el grupo quedó con menos de 3 integrantes (los invitados cuentan), lo elimina con todo su
     * historial y avisa a quienes quedaban. También lo usa 07 · Cuenta al eliminar una cuenta.
     * @return true si el grupo se eliminó
     */
    public static boolean revisarMinimo(int idGrupo) {
        Grupo grupo = GRUPOS.buscar(idGrupo);
        if (grupo == null) return true;
        if (GRUPOS.contarMiembros(idGrupo) >= GrupoDAO.MINIMO_MIEMBROS) return false;
        List<String> quedaban = GRUPOS.participantes(idGrupo);
        GRUPOS.eliminar(idGrupo);
        for (String nombre : quedaban) {
            notificar(nombre, "El grupo «" + grupo.getNombre() + "» se eliminó porque quedaron menos de "
                    + GrupoDAO.MINIMO_MIEMBROS + " integrantes.");
        }
        actualizarListas(quedaban);
        return true;
    }

    /** Manda a cada uno de los conectados su lista de grupos actualizada. También lo usa 07 · Cuenta. */
    public static void actualizarListas(Collection<String> nombres) {
        for (String nombre : nombres) {
            if (!Sesiones.estaConectado(nombre)) continue;
            Usuario usuario = USUARIOS.buscarPorNombre(nombre);
            if (usuario == null) continue;
            Sesiones.enviarA(nombre, new Paquete(Tipo.GRUPO_HISTORIAL, null, nombre,
                    new ArrayList<>(GRUPOS.gruposDe(usuario.getId()))));
        }
    }

    private static void mandarInvitacion(Grupo grupo, String invitado) {
        Sesiones.enviarA(invitado, invitacion(grupo, invitado));
        notificar(invitado, grupo.getNombreDueno() + " te invitó al grupo «" + grupo.getNombre()
                + "». Contesta en tu chat de amigos con " + grupo.getNombreDueno() + ".");
    }

    private static Paquete invitacion(Grupo grupo, String invitado) {
        return new Paquete(Tipo.GRUPO_INVITAR, grupo.getNombreDueno(), invitado, grupo);
    }

    private static void notificar(String usuario, String texto) {
        Sesiones.enviarA(usuario, new Paquete(Tipo.NOTIFICACION, null, usuario, texto));
    }

    private boolean soyDueno(Paquete peticion, ManejadorCliente remitente, Usuario yo, Grupo grupo, String accion) {
        if (grupo.getIdDueno() == yo.getId()) return true;
        remitente.enviar(Paquete.error(peticion, "Solo el dueño del grupo puede " + accion + "."));
        return false;
    }

    private String validarNombre(String nombre, Paquete peticion, ManejadorCliente remitente) {
        if (nombre == null || nombre.isBlank()) {
            remitente.enviar(Paquete.error(peticion, "Escribe el nombre del grupo."));
            return null;
        }
        if (nombre.trim().length() > MAX_NOMBRE) {
            remitente.enviar(Paquete.error(peticion, "El nombre del grupo es muy largo (máximo " + MAX_NOMBRE + ")."));
            return null;
        }
        return nombre.trim();
    }

    private static Grupo grupoDe(Paquete peticion) {
        try {
            return peticion.getPara() == null ? null : GRUPOS.buscar(Integer.parseInt(peticion.getPara().trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Usuario usuarioEnDatos(Paquete peticion) {
        return peticion.getDatos() instanceof String nombre && !nombre.isBlank()
                ? USUARIOS.buscarPorNombre(nombre.trim()) : null;
    }

    private static ArrayList<String> nombres(List<Usuario> usuarios) {
        ArrayList<String> lista = new ArrayList<>();
        for (Usuario u : usuarios) lista.add(u.getNombreUsuario());
        return lista;
    }
}
