package com.checkflist.ui;

import com.checkflist.model.ArtworkType;

import javafx.scene.control.Tab;
import javafx.scene.control.Toggle;

/**
 * Controlador de {@link MainView}.
 *
 * <p>En esta primera fase gestiona el estado de los filtros, garantiza que el
 * selector segmentado siempre tenga una opción activa y actualiza el mensaje
 * de estado vacío mostrado en pantalla.</p>
 */
public class MainController {

    /** Opción por defecto del filtro de categorías. */
    public static final String TODAS_CATEGORIAS = "Todas las categorías";

    /** Opción por defecto del filtro de franquicias. */
    public static final String TODAS_FRANQUICIAS = "Todas las franquicias";

    private final MainView vista;

    /**
     * Crea el controlador y enlaza los eventos de la vista principal.
     *
     * @param vista vista principal que se va a controlar
     */
    public MainController(MainView vista) {
        this.vista = vista;
        inicializarFiltros();
        enlazarEventos();
        actualizarEstadoVacio();
    }

    private void inicializarFiltros() {
        vista.getFiltroCategoria().getItems().setAll(TODAS_CATEGORIAS);
        vista.getFiltroCategoria().getSelectionModel().selectFirst();

        vista.getFiltroFranquicia().getItems().setAll(TODAS_FRANQUICIAS);
        vista.getFiltroFranquicia().getSelectionModel().selectFirst();
    }

    private void enlazarEventos() {
        // Garantizar que siempre haya un botón activo entre Historial y Pendientes.
        vista.getGrupoModo().selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                Toggle restaurar = anterior != null ? anterior : vista.getBotonHistorial();
                vista.getGrupoModo().selectToggle(restaurar);
                return;
            }
            actualizarEstadoVacio();
        });

        vista.getPestanas().getSelectionModel().selectedItemProperty()
            .addListener((obs, anterior, nueva) -> actualizarEstadoVacio());

        vista.getCampoBusqueda().textProperty()
            .addListener((obs, anterior, nuevo) -> actualizarEstadoVacio());

        vista.getFiltroCategoria().valueProperty()
            .addListener((obs, anterior, nuevo) -> actualizarEstadoVacio());

        vista.getFiltroFranquicia().valueProperty()
            .addListener((obs, anterior, nuevo) -> actualizarEstadoVacio());

        vista.getBotonNuevaObra().setOnAction(evento -> alPulsarNuevaObra());
    }

    private void actualizarEstadoVacio() {
        boolean enPendientes = vista.getBotonPendientes().isSelected();
        String textoBusqueda = vista.getCampoBusqueda().getText();
        boolean hayFiltros = (textoBusqueda != null && !textoBusqueda.isBlank())
            || !TODAS_CATEGORIAS.equals(vista.getFiltroCategoria().getValue())
            || !TODAS_FRANQUICIAS.equals(vista.getFiltroFranquicia().getValue());

        if (hayFiltros) {
            vista.mostrarEstadoVacio(
                "No hay obras que coincidan con los filtros actuales",
                "Prueba a cambiar la búsqueda o a mostrar todas las categorías y franquicias."
            );
            return;
        }

        ArtworkType tipo = obtenerTipoActivo();
        String seccion = nombreSeccionPlural(tipo);
        String modo = enPendientes ? "pendientes" : "en el historial";

        String titulo = tipo == null
            ? "Todavía no hay obras " + modo
            : "Todavía no hay " + seccion + " " + modo;

        String subtitulo = enPendientes
            ? "Las obras que marques como pendientes aparecerán aquí."
            : "Usa el botón «Nueva obra» para añadir tu primer título.";

        vista.mostrarEstadoVacio(titulo, subtitulo);
    }

    private ArtworkType obtenerTipoActivo() {
        Tab pestana = vista.getPestanas().getSelectionModel().getSelectedItem();
        if (pestana == null || pestana.getUserData() == null) {
            return null;
        }
        return (ArtworkType) pestana.getUserData();
    }

    private String nombreSeccionPlural(ArtworkType tipo) {
        if (tipo == null) {
            return "obras";
        }
        return switch (tipo) {
            case FILM -> "películas";
            case SERIE -> "series";
            case VIDEOGAME -> "videojuegos";
            case BOOK -> "libros";
        };
    }

    private void alPulsarNuevaObra() {
        // Se conectará con el formulario modal de obra en la fase 3.
    }
}
