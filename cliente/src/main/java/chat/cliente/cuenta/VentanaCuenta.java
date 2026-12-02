package chat.cliente.cuenta;

import chat.cliente.app.Conexion;
import chat.cliente.app.VentanaPrincipal;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;
import chat.comun.ui.Tema;


import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.Arrays;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.function.Consumer;

/** Confirma la eliminación de la cuenta de la sesión actual. */
public final class VentanaCuenta extends JFrame {
    private final Conexion conexion;
    private final Consumer<Paquete> alEliminar = this::recibirResultado;
    private final JPasswordField contrasena = new JPasswordField(24);
    private final JButton eliminar = new JButton("Eliminar mi cuenta");

    public VentanaCuenta(Conexion conexion) {
        super("Cuenta");
        this.conexion = conexion;

        JPanel raiz = new JPanel(new BorderLayout(0, 18));
        raiz.setBackground(Tema.FONDO);
        raiz.setBorder(Tema.margen(26, 28, 26, 28));
        JPanel encabezado = new JPanel(new GridLayout(0, 1, 0, 5));
        encabezado.setOpaque(false);
        encabezado.add(Tema.titulo("Eliminar la cuenta"));
        encabezado.add(Tema.subtitulo("Esta acción borra el usuario y sus datos asociados."));

        JPanel contenido = Tema.tarjeta(new GridLayout(0, 1, 0, 9));
        JLabel etiqueta = new JLabel("Contraseña actual");
        etiqueta.setLabelFor(contrasena);
        Tema.campo(contrasena, "Confirma tu contraseña");
        Tema.peligro(eliminar);
        contenido.add(etiqueta);
        contenido.add(contrasena);
        contenido.add(eliminar);

        raiz.add(encabezado, BorderLayout.NORTH);
        raiz.add(contenido, BorderLayout.CENTER);
        setContentPane(raiz);
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        eliminar.addActionListener(e -> eliminarCuenta());
        addComponentListener(new ComponentAdapter() {
            @Override public void componentShown(ComponentEvent event) { contrasena.setText(""); }
        });
        conexion.alRecibir(Tipo.ELIMINAR_CUENTA, alEliminar);
        Tema.prepararVentana(this, 480, 350);
    }

    private void eliminarCuenta() {
        String usuario = conexion.getUsuario();
        char[] clave = contrasena.getPassword();
        contrasena.setText("");
        try {
            if (usuario == null || clave.length == 0) {
                JOptionPane.showMessageDialog(this, "Inicia sesión y escribe tu contraseña actual.",
                        "Eliminar cuenta", JOptionPane.ERROR_MESSAGE);
                return;
            }
            String[] opciones = {"Cancelar", "Eliminar cuenta"};
            int confirmacion = JOptionPane.showOptionDialog(this,
                    "¿Quieres eliminar tu cuenta y sus datos asociados? Esta acción es permanente.",
                    "Confirmar eliminación", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE,
                    null, opciones, opciones[0]);
            if (confirmacion == 1) {
                eliminar.setEnabled(false);
                conexion.enviar(new Paquete(Tipo.ELIMINAR_CUENTA, usuario, null, new String(clave)));
            }
        } finally {
            Arrays.fill(clave, '\0');
        }
    }

    private void recibirResultado(Paquete paquete) {
        if (eliminar.isEnabled()) return;
        eliminar.setEnabled(true);
        String mensaje = paquete.getDatos() instanceof String texto ? texto : "Respuesta inesperada del servidor.";
        if (paquete.esOk()) {
            JOptionPane.showMessageDialog(this, mensaje);
            VentanaPrincipal.volverAlLogin(conexion);
        } else {
            JOptionPane.showMessageDialog(this, mensaje, "Eliminar cuenta", JOptionPane.ERROR_MESSAGE);
        }
    }


    @Override
    public void dispose() {
        conexion.quitar(Tipo.ELIMINAR_CUENTA, alEliminar);
        contrasena.setText("");
        super.dispose();
    }
}
