package chat.cliente.app;

import javax.swing.JFrame;

/** Navega entre vistas dentro de la única ventana visible del cliente. */
public interface Navegacion {
    void mostrar(JFrame vista);

    void mostrarRaiz(JFrame vista);

    boolean estaMostrando(JFrame vista);

    void cerrar(JFrame vista);

    void volverAlLogin();

    /** Marca una vista con actividad nueva sin cambiar la pantalla actual. */
    void avisar(JFrame vista);

    /** Una sección fija del menú lateral. */
    record Opcion(String titulo, JFrame vista) { }

    /** Vista raíz que, al mostrarse, activa el menú lateral de la sesión. */
    interface ConMenu {
        java.util.List<Opcion> opciones();

        String usuario();

        void cerrarSesion();
    }
}
