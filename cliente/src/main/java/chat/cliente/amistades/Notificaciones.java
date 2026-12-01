package chat.cliente.amistades;

import javax.swing.SwingUtilities;

/** Punto de entrada para que otras ventanas agreguen avisos: {@code Notificaciones.mostrar("texto")}. */
public final class Notificaciones {
    private static volatile VentanaNotificaciones actual;

    private Notificaciones() { }

    static void registrar(VentanaNotificaciones ventana) {
        actual = ventana;
    }

    public static void mostrar(String texto) {
        VentanaNotificaciones ventana = actual;
        if (ventana != null) SwingUtilities.invokeLater(() -> ventana.agregarTexto(texto));
    }
}
