package chat.cliente.chatamigos;

import chat.cliente.app.Conexion;
import chat.comun.modelo.Mensaje;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Conversación permanente con UN amigo (ventana 2).
 *
 * <ul>
 *   <li>Al abrirse pide {@code HISTORIAL_AMIGO} y carga TODA la conversación guardada en el servidor.</li>
 *   <li>Se puede escribir aunque el amigo esté desconectado: el mensaje queda guardado y le llega
 *       cuando inicie sesión.</li>
 *   <li>Este historial <b>nunca</b> se borra solo. Solo desaparece si se elimina la amistad
 *       (lo avisa {@link VentanaAmigos} llamando a {@link #cerrarYBorrar()}).</li>
 *   <li>Es un historial <b>distinto</b> del de la ventana 1: allá los mensajes son {@code MSG_TEMPORAL}
 *       y no se guardan.</li>
 * </ul>
 */
class ChatAmigo extends JFrame {
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    private static final Color VERDE = new Color(0x1B7F3B);
    private static final Color GRIS = new Color(0x777777);

    private final transient Conexion conexion;
    private final String otro;
    /** Avisa a {@link VentanaAmigos} de cada envío, para relacionar el OK/ERROR con este chat. */
    private final transient Runnable alEnviar;
    /** Pregunta a {@link VentanaAmigos} si el amigo está conectado en este momento. */
    private final transient BooleanSupplier estaConectado;

    private final JTextArea historial = new JTextArea();
    private final JTextField entrada = new JTextField();
    private final JLabel estado = new JLabel();
    /** Panel donde aparecen las invitaciones a grupo (11 · Grupos); normalmente está oculto. */
    private final JPanel invitaciones = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));

    ChatAmigo(Conexion conexion, String otro, Runnable alEnviar, BooleanSupplier estaConectado) {
        super("Amigo · " + otro);
        this.conexion = conexion;
        this.otro = otro;
        this.alEnviar = alEnviar;
        this.estaConectado = estaConectado;

        historial.setEditable(false);
        historial.setLineWrap(true);
        historial.setWrapStyleWord(true);
        historial.setMargin(new Insets(6, 8, 6, 8));

        estado.setBorder(BorderFactory.createEmptyBorder(6, 8, 2, 8));
        JLabel aviso = new JLabel("Esta conversación se guarda: no se borra al cerrar sesión.");
        aviso.setForeground(Color.DARK_GRAY);
        aviso.setBorder(BorderFactory.createEmptyBorder(0, 8, 6, 8));

        JPanel norte = new JPanel(new BorderLayout());
        norte.add(estado, BorderLayout.NORTH);
        norte.add(aviso, BorderLayout.CENTER);
        invitaciones.setVisible(false);
        norte.add(invitaciones, BorderLayout.SOUTH);

        JButton enviar = new JButton("Enviar");
        enviar.addActionListener(e -> enviar());
        entrada.addActionListener(e -> enviar()); // Enter también envía

        JPanel abajo = new JPanel(new BorderLayout(6, 0));
        abajo.setBorder(BorderFactory.createEmptyBorder(6, 8, 8, 8));
        abajo.add(entrada, BorderLayout.CENTER);
        abajo.add(enviar, BorderLayout.EAST);

        add(norte, BorderLayout.NORTH);
        add(new JScrollPane(historial), BorderLayout.CENTER);
        add(abajo, BorderLayout.SOUTH);

        // La X solo oculta: cerrar el chat NO cierra la sesión.
        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
        setSize(440, 420);
        setLocationRelativeTo(null);
        actualizarEstado();
    }

    String getOtro() {
        return otro;
    }

    /** Muestra la ventana (o la trae al frente si estaba oculta) y deja escribir. */
    void mostrar() {
        actualizarEstado();
        setVisible(true);
        toFront();
        entrada.requestFocusInWindow();
    }

    /** Si la ventana estaba oculta la muestra, pero sin quitarle el foco a lo que estés escribiendo. */
    void avisarSinFoco() {
        if (isVisible()) return;
        setAutoRequestFocus(false);
        setVisible(true);
        setAutoRequestFocus(true);
    }

    /** Vuelve a pintar «conectado / desconectado» arriba del chat. */
    final void actualizarEstado() {
        boolean enLinea = estaConectado.getAsBoolean();
        estado.setText((enLinea ? "●  " : "○  ") + otro + (enLinea
                ? " está conectado."
                : " está desconectado: le llegará cuando inicie sesión."));
        estado.setForeground(enLinea ? VERDE : GRIS);
    }

    /** Respuesta a HISTORIAL_AMIGO: borra lo que hubiera y escribe toda la conversación guardada. */
    void cargarHistorial(List<Mensaje> mensajes) {
        historial.setText("");
        if (mensajes.isEmpty()) {
            historial.append("(Todavía no hay mensajes con " + otro + ".)\n");
        }
        for (Mensaje m : mensajes) {
            boolean mio = m.getNombreEmisor().equals(conexion.getUsuario());
            agregar(m.getFecha(), mio ? "Yo" : m.getNombreEmisor(), m.getContenido());
        }
    }

    /** Un mensaje que llegó del amigo. */
    void mostrarRecibido(String texto) {
        agregar(LocalDateTime.now(), otro, texto);
    }

    /** El servidor guardó el mensaje pero el amigo no estaba conectado. */
    void marcarPendiente() {
        anotar("✓ Guardado. " + otro + " lo verá al conectarse.");
    }

    /** El servidor no pudo guardar o entregar uno de nuestros mensajes. */
    void marcarNoEntregado(String motivo) {
        anotar("⚠ No se envió el mensaje: " + motivo);
    }

    /**
     * Muestra una invitación a grupo que llegó por este chat, con sus botones.
     * El texto y la respuesta son de 11 · Grupos; aquí solo se dibuja.
     *
     * @param texto     lo que se le enseña al usuario, por ejemplo "beto te invita al grupo «Equipo»"
     * @param respuesta qué hacer con el Aceptar (true) o el Rechazar (false)
     */
    void mostrarInvitacionGrupo(String texto, java.util.function.Consumer<Boolean> respuesta) {
        anotar("👥 " + texto);
        invitaciones.removeAll();
        invitaciones.add(new JLabel(texto));
        JButton aceptar = new JButton("Aceptar");
        JButton rechazar = new JButton("Rechazar");
        aceptar.addActionListener(e -> responderInvitacion(respuesta, true));
        rechazar.addActionListener(e -> responderInvitacion(respuesta, false));
        invitaciones.add(aceptar);
        invitaciones.add(rechazar);
        invitaciones.setVisible(true);
        invitaciones.revalidate();
        invitaciones.repaint();
        avisarSinFoco();
    }

    private void responderInvitacion(java.util.function.Consumer<Boolean> respuesta, boolean acepto) {
        invitaciones.setVisible(false);
        invitaciones.removeAll();
        anotar(acepto ? "Aceptaste la invitación al grupo." : "Rechazaste la invitación al grupo.");
        respuesta.accept(acepto);
    }

    /** Envía el texto escrito al servidor y lo muestra como propio. */
    private void enviar() {
        String texto = entrada.getText().trim();
        if (texto.isEmpty()) return;
        if (texto.length() > 1000) { // mismo tope que el servidor (ChatAmigosServicio.MAX_LONGITUD)
            JOptionPane.showMessageDialog(this, "El mensaje es demasiado largo (máximo 1000 caracteres).",
                    "Amigos", JOptionPane.WARNING_MESSAGE);
            return;
        }
        alEnviar.run();
        conexion.enviar(new Paquete(Tipo.MSG_AMIGO, conexion.getUsuario(), otro, texto));
        agregar(LocalDateTime.now(), "Yo", texto);
        entrada.setText("");
    }

    private void agregar(LocalDateTime cuando, String quien, String texto) {
        historial.append("[" + cuando.format(FECHA_HORA) + "] " + quien + ": " + texto + "\n");
        historial.setCaretPosition(historial.getDocument().getLength());
    }

    /** Una nota del sistema (no es un mensaje de nadie), sangrada para que se distinga. */
    private void anotar(String texto) {
        historial.append("    " + texto + "\n");
        historial.setCaretPosition(historial.getDocument().getLength());
    }

    /** Se eliminó la amistad: la conversación permanente desaparece. */
    void cerrarYBorrar() {
        historial.setText("");
        entrada.setText("");
        dispose();
    }
}
