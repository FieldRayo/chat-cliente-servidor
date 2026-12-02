package chat.cliente.app;

import chat.cliente.amistades.VentanaNotificaciones;
import chat.cliente.chatamigos.VentanaAmigos;
import chat.cliente.cuenta.VentanaCuenta;
import chat.cliente.grupos.VentanaGrupos;
import chat.cliente.login.VentanaLogin;
import chat.cliente.usuarios.VentanaUsuarios;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;
import chat.comun.ui.Tema;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.List;

/** Inicio de la sesión de wasap 2: activa el menú lateral y muestra accesos a cada sección. */
public class VentanaPrincipal extends JFrame implements Navegacion.ConMenu {
    private final transient Conexion conexion;
    private final transient List<Navegacion.Opcion> opciones;

    public VentanaPrincipal(Conexion conexion) {
        super("Inicio");
        this.conexion = conexion;

        JFrame usuarios = new VentanaUsuarios(conexion);
        JFrame amigos = new VentanaAmigos(conexion);
        JFrame grupos = new VentanaGrupos(conexion);
        JFrame notificaciones = new VentanaNotificaciones(conexion);
        JFrame cuenta = new VentanaCuenta(conexion);
        opciones = List.of(
                new Navegacion.Opcion("Usuarios", usuarios),
                new Navegacion.Opcion("Amigos", amigos),
                new Navegacion.Opcion("Grupos", grupos),
                new Navegacion.Opcion("Notificaciones", notificaciones),
                new Navegacion.Opcion("Cuenta", cuenta));

        JPanel raiz = new JPanel(new BorderLayout(0, 28));
        raiz.setBackground(Tema.FONDO);
        raiz.setBorder(Tema.margen(36, 40, 36, 40));

        JPanel encabezado = new JPanel(new GridLayout(0, 1, 0, 6));
        encabezado.setOpaque(false);
        JLabel saludo = Tema.titulo("Hola, " + conexion.getUsuario());
        saludo.setFont(saludo.getFont().deriveFont(30f));
        encabezado.add(saludo);
        encabezado.add(Tema.subtitulo("Tus conversaciones, amistades y grupos en un solo lugar."));

        JPanel acciones = new JPanel(new GridLayout(0, 2, 16, 16));
        acciones.setOpaque(false);
        acciones.add(tarjeta("U", "Usuarios", "Ve quién está conectado y abre un chat temporal.", usuarios));
        acciones.add(tarjeta("A", "Amigos", "Conversaciones guardadas, aunque tu amigo no esté en línea.", amigos));
        acciones.add(tarjeta("G", "Grupos", "Crea grupos de 3 o más personas y administra integrantes.", grupos));
        acciones.add(tarjeta("N", "Notificaciones", "Solicitudes de amistad, invitaciones y avisos.", notificaciones));
        acciones.add(tarjeta("C", "Cuenta", "Administra tu cuenta o elimínala de forma permanente.", cuenta));

        JPanel cuerpo = new JPanel(new BorderLayout());
        cuerpo.setOpaque(false);
        cuerpo.add(acciones, BorderLayout.NORTH);

        raiz.add(encabezado, BorderLayout.NORTH);
        raiz.add(cuerpo, BorderLayout.CENTER);
        setContentPane(raiz);
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        Tema.prepararVentana(this, 900, 640);
    }

    /** La vista ya está creada y escuchando; la tarjeta la muestra dentro de wasap 2. */
    private JButton tarjeta(String inicial, String titulo, String descripcion, JFrame ventana) {
        ventana.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
        JButton boton = Tema.tarjetaAcceso(inicial, titulo, descripcion);
        boton.addActionListener(e -> conexion.mostrar(ventana));
        return boton;
    }

    @Override
    public List<Navegacion.Opcion> opciones() {
        return opciones;
    }

    @Override
    public String usuario() {
        return conexion.getUsuario();
    }

    /** Único lugar donde se hace LOGOUT. */
    @Override
    public void cerrarSesion() {
        conexion.enviar(new Paquete(Tipo.LOGOUT, conexion.getUsuario(), null, null));
        volverAlLogin(conexion);
    }

    /**
     * Cierra todas las vistas de la sesión y abre el login, sin mandar nada al servidor.
     * Lo usa 07 · Cuenta después de eliminar la cuenta.
     */
    public static void volverAlLogin(Conexion conexion) {
        conexion.volverAlLogin();
    }

    static void abrirLogin(Conexion conexion) {
        conexion.mostrarRaiz(new VentanaLogin(conexion));
    }
}
