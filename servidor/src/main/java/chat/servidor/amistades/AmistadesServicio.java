package chat.servidor.amistades;

import chat.comun.modelo.Solicitud;
import chat.comun.modelo.Usuario;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;
import chat.servidor.bd.AmistadDAO;
import chat.servidor.bd.UsuarioDAO;
import chat.servidor.nucleo.ManejadorCliente;
import chat.servidor.nucleo.Servicio;
import chat.servidor.nucleo.Sesiones;

import java.io.Serializable;

/**
 * Lógica de 09 · Amistades y notificaciones (servidor).
 *
 * <ul>
 *   <li>{@code SOLICITUD_AMISTAD} con {@code para}: envía la solicitud. Sin {@code para}: reenvía al
 *       usuario sus solicitudes pendientes (lo pide el cliente al iniciar sesión).</li>
 *   <li>{@code RESPUESTA_AMISTAD}: {@code para} es quien envió la solicitud y {@code datos} un Boolean
 *       (true = aceptar).</li>
 *   <li>{@code ELIMINAR_AMIGO}: {@code para} es el amigo; la cascada de la BD borra la conversación.</li>
 * </ul>
 * Contesta OK o ERROR a quien pidió y avisa a la otra persona con {@code NOTIFICACION}
 * (datos {@link Solicitud} para una solicitud nueva, String para un aviso de texto).
 */
public class AmistadesServicio implements Servicio {
    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final AmistadDAO amistades = new AmistadDAO();

    @Override
    public void atender(Paquete peticion, ManejadorCliente remitente) {
        Usuario yo = usuarios.buscarPorNombre(remitente.getUsuario());
        if (yo == null) {
            remitente.enviar(Paquete.error(peticion, "Tu cuenta ya no existe."));
            return;
        }
        switch (peticion.getTipo()) {
            case SOLICITUD_AMISTAD -> solicitar(peticion, remitente, yo);
            case RESPUESTA_AMISTAD -> responder(peticion, remitente, yo);
            case ELIMINAR_AMIGO -> eliminar(peticion, remitente, yo);
            default -> remitente.enviar(Paquete.error(peticion, "Petición no válida para amistades."));
        }
    }

    private void solicitar(Paquete peticion, ManejadorCliente remitente, Usuario yo) {
        String para = peticion.getPara();
        if (para == null || para.isBlank()) {
            for (Solicitud s : amistades.pendientesDe(yo.getId())) {
                remitente.enviar(aviso(yo.getNombreUsuario(), s));
            }
            return;
        }
        Usuario otro = usuarios.buscarPorNombre(para.trim());
        if (otro == null) {
            remitente.enviar(Paquete.error(peticion, "El usuario " + para.trim() + " no existe."));
        } else if (otro.getId() == yo.getId()) {
            remitente.enviar(Paquete.error(peticion, "No puedes enviarte una solicitud a ti mismo."));
        } else if (amistades.sonAmigos(yo.getId(), otro.getId())) {
            remitente.enviar(Paquete.error(peticion, otro.getNombreUsuario() + " ya es tu amigo."));
        } else if (amistades.existeRelacion(yo.getId(), otro.getId())) {
            boolean meLaEnvio = buscarPendiente(yo.getId(), otro.getId()) != null;
            remitente.enviar(Paquete.error(peticion, meLaEnvio
                    ? otro.getNombreUsuario() + " ya te envió una solicitud. Revisa tus notificaciones."
                    : "Ya le enviaste una solicitud a " + otro.getNombreUsuario() + "."));
        } else {
            int id = amistades.enviarSolicitud(yo.getId(), otro.getId());
            if (id < 0) {
                remitente.enviar(Paquete.error(peticion, "No se pudo enviar la solicitud."));
                return;
            }
            remitente.enviar(Paquete.ok(peticion, "Solicitud enviada a " + otro.getNombreUsuario() + "."));
            avisarA(otro.getNombreUsuario(),
                    new Solicitud(id, yo.getId(), yo.getNombreUsuario(), otro.getId()));
        }
    }

    private void responder(Paquete peticion, ManejadorCliente remitente, Usuario yo) {
        if (!(peticion.getDatos() instanceof Boolean aceptar)) {
            remitente.enviar(Paquete.error(peticion, "Respuesta no válida."));
            return;
        }
        String nombre = peticion.getPara();
        Usuario solicitante = nombre == null ? null : usuarios.buscarPorNombre(nombre);
        Solicitud pendiente = solicitante == null ? null : buscarPendiente(yo.getId(), solicitante.getId());
        if (pendiente == null) {
            remitente.enviar(Paquete.error(peticion, "No tienes una solicitud pendiente de " + nombre + "."));
            return;
        }
        boolean hecho = aceptar
                ? amistades.aceptar(pendiente.getIdAmistad(), yo.getId())
                : amistades.rechazar(pendiente.getIdAmistad(), yo.getId());
        if (!hecho) {
            remitente.enviar(Paquete.error(peticion, "La solicitud ya no está disponible."));
            return;
        }
        String otro = solicitante.getNombreUsuario();
        if (aceptar) {
            remitente.enviar(Paquete.ok(peticion, "Ahora eres amigo de " + otro + "."));
            avisarA(otro, yo.getNombreUsuario() + " aceptó tu solicitud de amistad.");
        } else {
            remitente.enviar(Paquete.ok(peticion, "Rechazaste la solicitud de " + otro + "."));
            avisarA(otro, yo.getNombreUsuario() + " rechazó tu solicitud de amistad.");
        }
    }

    private void eliminar(Paquete peticion, ManejadorCliente remitente, Usuario yo) {
        String nombre = peticion.getPara();
        Usuario amigo = nombre == null ? null : usuarios.buscarPorNombre(nombre);
        if (amigo == null || !amistades.eliminarAmistad(yo.getId(), amigo.getId())) {
            remitente.enviar(Paquete.error(peticion, nombre + " no está en tu lista de amigos."));
            return;
        }
        remitente.enviar(Paquete.ok(peticion, amigo.getNombreUsuario() + " ya no es tu amigo."));
        avisarA(amigo.getNombreUsuario(), yo.getNombreUsuario() + " te eliminó de sus amigos.");
    }

    private Solicitud buscarPendiente(int idReceptor, int idSolicitante) {
        for (Solicitud s : amistades.pendientesDe(idReceptor)) {
            if (s.getIdSolicitante() == idSolicitante) return s;
        }
        return null;
    }

    private static Paquete aviso(String para, Serializable datos) {
        return new Paquete(Tipo.NOTIFICACION, null, para, datos);
    }

    /** Si no está conectado no pasa nada: las solicitudes se reenvían al iniciar sesión. */
    private static void avisarA(String usuario, Serializable datos) {
        Sesiones.enviarA(usuario, aviso(usuario, datos));
    }
}
