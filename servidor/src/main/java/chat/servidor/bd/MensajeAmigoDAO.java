package chat.servidor.bd;

import chat.comun.modelo.Mensaje;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** Historial de la vista de amigos. Lo de "Todos los usuarios" no pasa por aquí: no se guarda. */
public class MensajeAmigoDAO {
    /** Columnas que espera {@link #aMensaje}; las consultas solo agregan su WHERE y su orden. */
    private static final String SELECT_MENSAJE = "SELECT m.id_mensaje, m.id_emisor, u.nombre_usuario, m.contenido, m.fecha "
            + "FROM mensajes_amigos m "
            + "JOIN amistades am ON am.id_amistad = m.id_amistad "
            + "JOIN usuarios u ON u.id_usuario = m.id_emisor ";

    private final AmistadDAO amistades = new AmistadDAO();

    /**
     * Guarda el mensaje como pendiente de entregar ({@code entregado = 0}).
     * @return id del mensaje, o -1 si los dos no son amigos
     */
    public long guardar(int idEmisor, int idReceptor, String contenido) {
        int idAmistad = amistades.idAmistad(idEmisor, idReceptor);
        if (idAmistad < 0) {
            return -1;
        }
        try (Connection c = BaseDatos.obtenerConexion();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO mensajes_amigos (id_amistad, id_emisor, contenido) VALUES (?, ?, ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, idAmistad);
            ps.setInt(2, idEmisor);
            ps.setString(3, contenido);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getLong(1) : -1;
            }
        } catch (SQLException e) {
            throw new BdException(e);
        }
    }

    public List<Mensaje> historial(int a, int b) {
        return consultar(SELECT_MENSAJE + "WHERE am.estado = 'aceptada' AND "
                + "((am.id_solicitante = ? AND am.id_receptor = ?) OR (am.id_solicitante = ? AND am.id_receptor = ?)) "
                + "ORDER BY m.fecha, m.id_mensaje", a, b, b, a);
    }

    /** Mensajes que le escribieron sus amigos al usuario y todavía no se le entregan, del más viejo al más nuevo. */
    public List<Mensaje> pendientesPara(int idReceptor) {
        return consultar(SELECT_MENSAJE + "WHERE m.entregado = 0 AND m.id_emisor <> ? AND am.estado = 'aceptada' "
                + "AND (am.id_solicitante = ? OR am.id_receptor = ?) "
                + "ORDER BY m.fecha, m.id_mensaje", idReceptor, idReceptor, idReceptor);
    }

    /**
     * Marca el mensaje como entregado.
     * @return true si estaba pendiente; false si ya estaba entregado (por ejemplo, otro hilo lo entregó primero)
     */
    public boolean marcarEntregado(long idMensaje) {
        return actualizar("UPDATE mensajes_amigos SET entregado = 1 WHERE id_mensaje = ? AND entregado = 0", idMensaje);
    }

    /** Lo vuelve a dejar pendiente: se marcó como entregado pero no se pudo enviar. */
    public void marcarPendiente(long idMensaje) {
        actualizar("UPDATE mensajes_amigos SET entregado = 0 WHERE id_mensaje = ?", idMensaje);
    }

    private List<Mensaje> consultar(String sql, int... parametros) {
        List<Mensaje> lista = new ArrayList<>();
        try (Connection c = BaseDatos.obtenerConexion(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                ps.setInt(i + 1, parametros[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(aMensaje(rs));
                }
            }
            return lista;
        } catch (SQLException e) {
            throw new BdException(e);
        }
    }

    private static Mensaje aMensaje(ResultSet rs) throws SQLException {
        return new Mensaje(rs.getLong(1), rs.getInt(2), rs.getString(3), rs.getString(4),
                rs.getTimestamp(5).toLocalDateTime());
    }

    private boolean actualizar(String sql, long idMensaje) {
        try (Connection c = BaseDatos.obtenerConexion(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, idMensaje);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new BdException(e);
        }
    }
}
