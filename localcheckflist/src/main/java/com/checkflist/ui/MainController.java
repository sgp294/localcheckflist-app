package com.checkflist.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.ReviewService;

import javafx.scene.Scene;
import javafx.scene.control.Tab;
import javafx.scene.control.Toggle;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Window;

/**
 * Controlador de {@link MainView}.
 *
 * <p>Gestiona pestañas, selector segmentado, filtros en tiempo real, recálculo
 * de desplegables y renderizado de tarjetas a partir de los servicios.</p>
 */
public class MainController {

    /** Opción por defecto del filtro de categorías. */
    public static final String TODAS_CATEGORIAS = "Todas las categorías";

    /** Opción por defecto del filtro de franquicias. */
    public static final String TODAS_FRANQUICIAS = "Todas las franquicias";

    private final MainView vista;
    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private boolean actualizandoFiltros;

    /**
     * Crea el controlador y enlaza los eventos de la vista principal.
     *
     * @param vista vista principal que se va a controlar
     * @param artworkService servicio de obras
     * @param reviewService servicio de registros
     */
    public MainController(MainView vista, ArtworkService artworkService, ReviewService reviewService) {
        this.vista = vista;
        this.artworkService = artworkService;
        this.reviewService = reviewService;
        recargarOpcionesFiltros();
        enlazarEventos();
        recargar();
    }

    /**
     * Registra los atajos de teclado globales de la ventana principal:
     * {@code Ctrl+N} (nueva obra) y {@code Ctrl+F} (enfocar búsqueda).
     */
    public void instalarAtajos(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            boolean modificador = (evento.isControlDown() || evento.isShortcutDown())
                    && !evento.isAltDown()
                    && !evento.isShiftDown();
            if (!modificador) {
                return;
            }
            if (evento.getCode() == KeyCode.N) {
                evento.consume();
                alPulsarNuevaObra();
            } else if (evento.getCode() == KeyCode.F) {
                evento.consume();
                vista.getCampoBusqueda().requestFocus();
                vista.getCampoBusqueda().selectAll();
            }
        });
    }

    private void enlazarEventos() {
        // Garantizar que siempre haya un botón activo entre Historial y Pendientes.
        vista.getGrupoModo().selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                Toggle restaurar = anterior != null ? anterior : vista.getBotonHistorial();
                vista.getGrupoModo().selectToggle(restaurar);
                return;
            }
            recargar();
        });

        vista.getPestanas().getSelectionModel().selectedItemProperty()
            .addListener((obs, anterior, nueva) -> {
                recargarOpcionesFiltros();
                recargar();
            });

        vista.getCampoBusqueda().textProperty()
            .addListener((obs, anterior, nuevo) -> recargar());

        vista.getFiltroCategoria().valueProperty()
            .addListener((obs, anterior, nuevo) -> {
                if (!actualizandoFiltros) {
                    recargar();
                }
            });

        vista.getFiltroFranquicia().valueProperty()
            .addListener((obs, anterior, nuevo) -> {
                if (!actualizandoFiltros) {
                    recargar();
                }
            });

        vista.getBotonNuevaObra().setOnAction(evento -> alPulsarNuevaObra());
    }

    private void recargarOpcionesFiltros() {
        actualizandoFiltros = true;
        try {
            ArtworkType tipo = obtenerTipoActivo();

            String categoriaPrevia = vista.getFiltroCategoria().getValue();
            List<String> opcionesCategoria = new ArrayList<>();
            opcionesCategoria.add(TODAS_CATEGORIAS);
            opcionesCategoria.addAll(artworkService.listCategories(tipo));
            vista.getFiltroCategoria().getItems().setAll(opcionesCategoria);
            if (categoriaPrevia != null && opcionesCategoria.contains(categoriaPrevia)) {
                vista.getFiltroCategoria().setValue(categoriaPrevia);
            } else {
                vista.getFiltroCategoria().setValue(TODAS_CATEGORIAS);
            }

            String franquiciaPrevia = vista.getFiltroFranquicia().getValue();
            List<String> opcionesFranquicia = new ArrayList<>();
            opcionesFranquicia.add(TODAS_FRANQUICIAS);
            opcionesFranquicia.addAll(artworkService.listFranchises(tipo));
            vista.getFiltroFranquicia().getItems().setAll(opcionesFranquicia);
            if (franquiciaPrevia != null && opcionesFranquicia.contains(franquiciaPrevia)) {
                vista.getFiltroFranquicia().setValue(franquiciaPrevia);
            } else {
                vista.getFiltroFranquicia().setValue(TODAS_FRANQUICIAS);
            }
        } finally {
            actualizandoFiltros = false;
        }
    }

    /** Reconsulta el servicio con los filtros actuales y actualiza la cuadrícula. */
    public void recargar() {
        ArtworkType tipo = obtenerTipoActivo();
        boolean enPendientes = vista.getBotonPendientes().isSelected();
        String textoBusqueda = vista.getCampoBusqueda().getText();
        String categoria = vista.getFiltroCategoria().getValue();
        String franquicia = vista.getFiltroFranquicia().getValue();

        List<Artwork> obras = artworkService.listFiltered(
                tipo,
                textoBusqueda,
                categoria,
                franquicia,
                enPendientes);

        if (obras.isEmpty()) {
            mostrarMensajeVacio(tipo, enPendientes, textoBusqueda, categoria, franquicia);
            return;
        }

        boolean mostrarTipo = tipo == null;
        List<ArtworkCard> tarjetas = new ArrayList<>(obras.size());
        for (Artwork obra : obras) {
            int id = obra.getArtworkId();
            tarjetas.add(new ArtworkCard(
                    obra,
                    reviewService.getDisplayedRating(id),
                    reviewService.getLatestRecordForCard(id, enPendientes),
                    enPendientes,
                    mostrarTipo,
                    this::alAbrirObra));
        }

        vista.getCuadriculaObras().getChildren().setAll(tarjetas);
        vista.mostrarCuadricula();
    }

    private void mostrarMensajeVacio(
            ArtworkType tipo,
            boolean enPendientes,
            String textoBusqueda,
            String categoria,
            String franquicia) {
        boolean hayFiltros = (textoBusqueda != null && !textoBusqueda.isBlank())
            || (categoria != null && !TODAS_CATEGORIAS.equals(categoria))
            || (franquicia != null && !TODAS_FRANQUICIAS.equals(franquicia));

        if (hayFiltros) {
            vista.mostrarEstadoVacio(
                "No hay obras que coincidan con los filtros actuales",
                "Prueba a cambiar la búsqueda o a mostrar todas las categorías y franquicias."
            );
            return;
        }

        String seccion = Formats.formatArtworkTypePluralLower(tipo);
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

    private void alAbrirObra(Artwork obra) {
        Window owner = vista.getScene() != null ? vista.getScene().getWindow() : null;
        new DetailDialog(owner, artworkService, reviewService, obra.getArtworkId()).showAndWait();
        recargarOpcionesFiltros();
        recargar();
    }

    private void alPulsarNuevaObra() {
        Window owner = vista.getScene() != null ? vista.getScene().getWindow() : null;
        Optional<Artwork> creada = ArtworkFormDialog
                .forCreate(owner, artworkService, obtenerTipoActivo())
                .showAndReturn();
        if (creada.isPresent()) {
            recargarOpcionesFiltros();
            recargar();
            new DetailDialog(owner, artworkService, reviewService, creada.get().getArtworkId()).showAndWait();
            recargarOpcionesFiltros();
            recargar();
        }
    }
}
