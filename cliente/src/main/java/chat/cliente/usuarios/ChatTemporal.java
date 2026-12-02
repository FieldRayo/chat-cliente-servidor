package chat.cliente.usuarios;

import chat.cliente.app.Conexion;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;
import chat.comun.ui.Tema;


import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Conversación temporal con UN usuario conectado.
 *
 * <ul>
 *   <li>El historial vive solo en esta ventana (en memoria). No se guarda en ningún lado.</li>
 *   <li>Cerrar la ventana (X) solo la oculta: la sesión sigue y la conversación también.</li>
 *   <li>Cuando el otro usuario cierra sesión, {@link VentanaUsuarios} llama a {@link #cerrarYBorrar()}.</li>
 * </ul>
 * Los mensajes salen como {@code MSG_TEMPORAL} al servidor; este lo reenvía al destinatario y contesta
 * OK o ERROR. Si contesta ERROR, {@link VentanaUsuarios} llama a {@link #marcarNoEntregado(String)}.
 */
class ChatTemporal extends JFrame {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final transient Conexion conexion;
    private final String otro;
    /** Avisa a {@link VentanaUsuarios} de cada envío, para relacionar el OK/ERROR con este chat. */
    private final transient Runnable alEnviar;
    private final JTextArea historial = new JTextArea();
    private final JTextField entrada = new JTextField();

    ChatTemporal(Conexion conexion, String otro, Runnable alEnviar) {
        super("Chat con " + otro);
        this.conexion = conexion;
        this.otro = otro;
        this.alEnviar = alEnviar;

        historial.setEditable(false);
        historial.setLineWrap(true);
        historial.setWrapStyleWord(true);
        historial.setMargin(new java.awt.Insets(10, 12, 10, 12));
        historial.setBackground(Tema.SUPERFICIE);
        Tema.campo(entrada, "Escribe un mensaje");

        JLabel aviso = new JLabel("Chat temporal · El historial se borra al cerrar sesión");
        aviso.setForeground(Tema.TEXTO_SECUNDARIO);
        aviso.setBorder(Tema.margen(10, 12, 8, 12));

        JButton enviar = new JButton("Enviar");
        Tema.primario(enviar);
        enviar.addActionListener(e -> enviar());
        entrada.addActionListener(e -> enviar()); // Enter también envía

        JPanel abajo = new JPanel(new BorderLayout(8, 0));
        abajo.setBorder(Tema.margen(10, 12, 12, 12));
        abajo.add(entrada, BorderLayout.CENTER);
        abajo.add(enviar, BorderLayout.EAST);

        add(aviso, BorderLayout.NORTH);
        add(new JScrollPane(historial), BorderLayout.CENTER);
        add(abajo, BorderLayout.SOUTH);

        // La X solo oculta: cerrar el chat NO cierra la sesión.
        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
        Tema.prepararVentana(this, 560, 500);
    }

    String getOtro() {
        return otro;
    }

    /** Muestra la conversación dentro de la ventana única y deja escribir. */
    void mostrar() {
        conexion.mostrar(this);
        entrada.requestFocusInWindow();
    }

    /** Mensaje recibido con la conversación cerrada: se avisa sin cambiar la pantalla actual. */
    void avisarSinFoco() {
        if (!conexion.estaMostrando(this)) {
            chat.cliente.amistades.Notificaciones.mostrar("Mensaje temporal de " + otro + ".");
        }
    }

    /** Un mensaje que llegó del otro usuario. */
    void mostrarRecibido(String texto) {
        agregar(otro, texto);
    }

    /** El servidor no pudo entregar uno de nuestros mensajes. */
    void marcarNoEntregado(String motivo) {
        historial.append("    No se entregó el mensaje: " + motivo + "\n");
        historial.setCaretPosition(historial.getDocument().getLength());
    }

    /** Envía el texto escrito al servidor y lo muestra como propio. */
    private void enviar() {
        String texto = entrada.getText().trim();
        if (texto.isEmpty()) return;
        if (texto.length() > 1000) {
            texto = texto.substring(0, 1000); // mismo tope que el servidor (UsuariosServicio.MAX_LONGITUD)
        }
        alEnviar.run();
        conexion.enviar(new Paquete(Tipo.MSG_TEMPORAL, conexion.getUsuario(), otro, texto));
        agregar("Yo", texto);
        entrada.setText("");
    }

    private void agregar(String quien, String texto) {
        historial.append("[" + LocalTime.now().format(HORA) + "] " + quien + ": " + texto + "\n");
        historial.setCaretPosition(historial.getDocument().getLength());
    }

    /** El otro cerró sesión: se borra el historial y se retira la vista. */
    void cerrarYBorrar() {
        historial.setText("");
        entrada.setText("");
        conexion.cerrar(this);
    }
}
