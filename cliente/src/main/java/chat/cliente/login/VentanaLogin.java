package chat.cliente.login;

import chat.cliente.app.Conexion;
import chat.cliente.app.VentanaPrincipal;
import chat.cliente.registro.VentanaRegistro;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;
import chat.comun.ui.Tema;


import javax.swing.*;
import java.awt.*;
import java.util.function.Consumer;

/**
 * Ventana Swing de inicio de sesión.
 * Dueño: Integrante 06 · Inicio de sesión (cliente).
 */
public class VentanaLogin extends JFrame {

    /** Debe ser igual a LoginServicio.IR_REGISTRO (el cliente no puede usar código del servidor). */
    private static final String IR_REGISTRO = "IR_REGISTRO";

    private final transient Conexion conexion;
    private final transient Consumer<Paquete> alResponder = this::recibirRespuesta;

    private final JTextField txtUsuario = new JTextField(15);
    private final JPasswordField txtPassword = new JPasswordField(15);
    private final JButton btnEntrar = new JButton("Iniciar sesión");
    private final JButton btnRegistro = new JButton("Crear cuenta");
    private final JButton btnOlvide = new JButton("¿Olvidaste tu acceso?");
    private final JLabel lblMensaje = new JLabel(" ", SwingConstants.CENTER);

    private String usuarioIntento;

    public VentanaLogin(Conexion conexion) {
        super("Inicio de sesión");
        this.conexion = conexion;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setResizable(false);

        Tema.campo(txtUsuario, "Tu nombre de usuario");
        Tema.campo(txtPassword, "Tu contraseña");
        Tema.primario(btnEntrar);
        Tema.secundario(btnRegistro);
        btnOlvide.putClientProperty("JButton.buttonType", "borderless");
        btnOlvide.setForeground(Tema.PRIMARIO);

        JPanel raiz = new JPanel(new BorderLayout(0, 20));
        raiz.setBackground(Tema.FONDO);
        raiz.setBorder(Tema.margen(32, 36, 28, 36));

        JPanel encabezado = new JPanel();
        encabezado.setOpaque(false);
        encabezado.setLayout(new BoxLayout(encabezado, BoxLayout.Y_AXIS));
        JLabel titulo = Tema.titulo("Vuelve a tus conversaciones");
        JLabel subtitulo = Tema.subtitulo("Mensajes directos, amistades y grupos en un solo lugar.");
        titulo.setAlignmentX(Component.LEFT_ALIGNMENT);
        subtitulo.setAlignmentX(Component.LEFT_ALIGNMENT);
        encabezado.add(titulo);
        encabezado.add(Box.createVerticalStrut(6));
        encabezado.add(subtitulo);

        JPanel form = Tema.tarjeta(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 6, 0);
        JLabel usuario = new JLabel("Nombre de usuario");
        usuario.setLabelFor(txtUsuario);
        form.add(usuario, c);
        c.gridy = 1;
        c.insets = new Insets(0, 0, 16, 0);
        form.add(txtUsuario, c);
        c.gridy = 2;
        c.insets = new Insets(0, 0, 6, 0);
        JLabel contrasena = new JLabel("Contraseña");
        contrasena.setLabelFor(txtPassword);
        form.add(contrasena, c);
        c.gridy = 3;
        c.insets = new Insets(0, 0, 18, 0);
        form.add(txtPassword, c);
        c.gridy = 4;
        c.insets = new Insets(0, 0, 10, 0);
        form.add(btnEntrar, c);
        c.gridy = 5;
        c.insets = new Insets(0, 0, 0, 0);
        form.add(btnRegistro, c);

        JPanel pie = new JPanel(new BorderLayout(0, 8));
        pie.setOpaque(false);
        pie.add(btnOlvide, BorderLayout.NORTH);
        pie.add(lblMensaje, BorderLayout.SOUTH);
        lblMensaje.setForeground(Tema.PELIGRO);

        raiz.add(encabezado, BorderLayout.NORTH);
        raiz.add(form, BorderLayout.CENTER);
        raiz.add(pie, BorderLayout.SOUTH);
        setContentPane(raiz);

        btnEntrar.addActionListener(e -> iniciarSesion());
        txtPassword.addActionListener(e -> iniciarSesion());
        btnRegistro.addActionListener(e -> abrirRegistro());
        btnOlvide.addActionListener(e -> abrirRecuperar());
        getRootPane().setDefaultButton(btnEntrar);
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentShown(java.awt.event.ComponentEvent e) {
                SwingUtilities.invokeLater(txtUsuario::requestFocusInWindow);
            }
        });
        Tema.prepararVentana(this, 500, 500);

        if (conexion != null) {
            conexion.alRecibir(Tipo.LOGIN, alResponder);
        }
    }

    private void iniciarSesion() {
        String usuario = txtUsuario.getText().trim();
        String password = new String(txtPassword.getPassword());

        if (usuario.isEmpty() || password.isEmpty()) {
            mostrarError("Llena usuario y contraseña");
            return;
        }
        if (conexion == null) {
            mostrarAviso("Prueba sin servidor: no se envió nada");
            return;
        }

        usuarioIntento = usuario;
        btnEntrar.setEnabled(false);
        mostrarAviso("Verificando…");
        conexion.enviar(new Paquete(Tipo.LOGIN, usuario, null, password));
    }

    /** Respuesta del servidor (ya en el hilo de Swing). */
    private void recibirRespuesta(Paquete p) {
        if (!p.esOk() && !p.esError()) return;
        btnEntrar.setEnabled(true);
        txtPassword.setText("");

        if (p.esError()) {
            mostrarError((String) p.getDatos());
        } else if (IR_REGISTRO.equals(p.getDatos())) {
            mostrarError("Ese usuario no existe. Regístrate para entrar.");
            abrirRegistro();
        } else {
            conexion.quitar(Tipo.LOGIN, alResponder);
            conexion.setUsuario(usuarioIntento);
            conexion.mostrarRaiz(new VentanaPrincipal(conexion));
        }
    }

    private void abrirRegistro() {
        VentanaRegistro registro = new VentanaRegistro(conexion);
        if (conexion == null) registro.setVisible(true);
        else conexion.mostrar(registro);
    }

    /** La ventana de recuperar acceso la hace 07 · Cuenta; se abre por reflexión para no depender de ella. */
    private void abrirRecuperar() {
        try {
            JFrame ventana = (JFrame) Class.forName("chat.cliente.cuenta.VentanaRecuperar")
                    .getConstructor(Conexion.class).newInstance(conexion);
            if (conexion == null) ventana.setVisible(true);
            else conexion.mostrar(ventana);
        } catch (ReflectiveOperationException | ClassCastException e) {
            mostrarError("La recuperación de acceso todavía no está lista.");
        }
    }

    public String getUsuario() {
        return txtUsuario.getText().trim();
    }

    public void mostrarError(String mensaje) {
        lblMensaje.setForeground(Tema.PELIGRO);
        lblMensaje.setText(envolver(mensaje));
    }

    private void mostrarAviso(String mensaje) {
        lblMensaje.setForeground(Tema.EXITO);
        lblMensaje.setText(envolver(mensaje));
    }

    /** Los mensajes del servidor pueden ser largos: se parten en varias líneas en vez de cortarse. */
    private static String envolver(String mensaje) {
        String seguro = mensaje.replace("&", "&amp;").replace("<", "&lt;");
        return "<html><div style='text-align:center;width:330px'>" + seguro + "</div></html>";
    }

    // Para probar la ventana sola (sin servidor)
    public static void main(String[] args) {
        Tema.instalar();
        SwingUtilities.invokeLater(() -> new VentanaLogin(null).setVisible(true));
    }
}
