package com.checkflist.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.CatalogEntry;
import com.checkflist.service.ReviewService;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Tab;
import javafx.scene.control.Toggle;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.stage.Window;

/**
 * Controlador de {@link MainView}.
 *
 * <p>Gestiona pestañas, menú de ajustes, selector segmentado, búsqueda en
 * tiempo real, panel lateral de filtros (categoría, franquicia y tiempo) y
 * renderizado de tarjetas a partir de los servicios.</p>
 */
public class MainController {

    /** Opción por defecto del filtro de categorías. */
    public static final String TODAS_CATEGORIAS = "Todas las categorías";

    /** Opción por defecto del filtro de franquicias. */
    public static final String TODAS_FRANQUICIAS = "Todas las franquicias";

    /** Opción por defecto del filtro de años. */
    public static final String TODOS_ANIOS = "Todos los años";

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
     * {@code Ctrl+N} (nueva obra), {@code Ctrl+F} (enfocar búsqueda) y
     * {@code Esc} (cerrar panel de filtros o vista de ajustes).
     */
    public void instalarAtajos(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ESCAPE) {
                if (vista.estaPanelFiltrosAbierto()) {
                    evento.consume();
                    vista.cerrarPanelFiltros();
                } else if (vista.estaDetalleAbierto()) {
                    evento.consume();
                    volverDesdeDetalle();
                } else if (vista.getBotonAjustes().isSelected()) {
                    evento.consume();
                    vista.getBotonAjustes().setSelected(false);
                }
                return;
            }

            boolean modificador = (evento.isControlDown() || evento.isShortcutDown())
                    && !evento.isAltDown()
                    && !evento.isShiftDown();
            if (!modificador) {
                return;
            }
            if (evento.getCode() == KeyCode.N) {
                evento.consume();
                alPulsarNuevoRegistro();
            } else if (evento.getCode() == KeyCode.F) {
                evento.consume();
                if (vista.estaDetalleAbierto()) {
                    volverDesdeDetalle();
                } else if (vista.getBotonAjustes().isSelected()) {
                    vista.getBotonAjustes().setSelected(false);
                }
                vista.getCampoBusqueda().requestFocus();
                vista.getCampoBusqueda().selectAll();
            }
        });
    }

    private void enlazarEventos() {
        vista.getBotonAjustes().selectedProperty().addListener((obs, anterior, activo) ->
                vista.mostrarAjustes(activo));

        // Volver a la lista si el usuario pulsa cualquier pestaña (incluida la ya seleccionada).
        vista.getPestanas().addEventFilter(MouseEvent.MOUSE_PRESSED, evento -> {
            if (clicDentroDePestana(evento.getTarget())) {
                if (vista.estaDetalleAbierto()) {
                    volverDesdeDetalle();
                } else if (vista.getBotonAjustes().isSelected()) {
                    vista.getBotonAjustes().setSelected(false);
                }
            }
        });

        // Garantizar que siempre haya un botón activo entre Historial y Pendientes.
        vista.getGrupoModo().selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                Toggle restaurar = anterior != null ? anterior : vista.getBotonPendientes();
                vista.getGrupoModo().selectToggle(restaurar);
                return;
            }
            recargar();
        });

        vista.getPestanas().getSelectionModel().selectedItemProperty()
            .addListener((obs, anterior, nueva) -> {
                if (vista.estaDetalleAbierto()) {
                    vista.cerrarDetalle();
                }
                if (vista.getBotonAjustes().isSelected()) {
                    vista.getBotonAjustes().setSelected(false);
                }
                recargarOpcionesFiltros();
                recargar();
            });

        vista.getCampoBusqueda().textProperty()
            .addListener((obs, anterior, nuevo) -> recargar());

        vista.getBotonFiltros().setOnAction(evento -> {
            if (vista.estaPanelFiltrosAbierto()) {
                vista.cerrarPanelFiltros();
            } else {
                vista.abrirPanelFiltros();
            }
        });

        vista.getBotonLimpiarFiltros().setOnAction(evento -> limpiarFiltrosPanel());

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

        vista.getFiltroAnio().valueProperty()
            .addListener((obs, anterior, nuevo) -> {
                if (!actualizandoFiltros) {
                    recargar();
                }
            });

        vista.getFiltroMes().valueProperty()
            .addListener((obs, anterior, nuevo) -> {
                if (!actualizandoFiltros) {
                    recargar();
                }
            });

        vista.getVistaAjustes().setOnHistoryOrderChanged(this::recargar);

        vista.getBotonNuevoRegistro().setOnAction(evento -> alPulsarNuevoRegistro());
    }

    private boolean clicDentroDePestana(Object target) {
        if (!(target instanceof Node node)) {
            return false;
        }
        Node actual = node;
        while (actual != null && actual != vista.getPestanas()) {
            if (actual.getStyleClass().contains("tab")) {
                return true;
            }
            actual = actual.getParent();
        }
        return false;
    }

    private void limpiarFiltrosPanel() {
        actualizandoFiltros = true;
        try {
            vista.getFiltroCategoria().setValue(TODAS_CATEGORIAS);
            vista.getFiltroFranquicia().setValue(TODAS_FRANQUICIAS);
            vista.getFiltroAnio().setValue(TODOS_ANIOS);
            vista.getFiltroMes().setValue(null);
        } finally {
            actualizandoFiltros = false;
        }
        recargar();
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

            String anioPrevio = vista.getFiltroAnio().getValue();
            List<String> opcionesAnio = new ArrayList<>();
            opcionesAnio.add(TODOS_ANIOS);
            for (Integer anio : artworkService.listYears(tipo)) {
                opcionesAnio.add(String.valueOf(anio));
            }
            vista.getFiltroAnio().getItems().setAll(opcionesAnio);
            if (anioPrevio != null && opcionesAnio.contains(anioPrevio)) {
                vista.getFiltroAnio().setValue(anioPrevio);
            } else {
                vista.getFiltroAnio().setValue(TODOS_ANIOS);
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
        Integer anio = parsearAnioSeleccionado();
        Integer mes = vista.getFiltroMes().getValue();

        vista.actualizarIndicadorFiltros(contarFiltrosPanelActivos(categoria, franquicia, anio, mes));

        List<CatalogEntry> entradas = artworkService.listEntries(
                tipo,
                textoBusqueda,
                categoria,
                franquicia,
                anio,
                mes,
                enPendientes,
                AppPreferences.isHistoryNewestFirst());

        if (entradas.isEmpty()) {
            mostrarMensajeVacio(tipo, enPendientes, textoBusqueda, categoria, franquicia, anio, mes);
            return;
        }

        boolean mostrarTipo = tipo == null;
        List<ArtworkCard> tarjetas = new ArrayList<>(entradas.size());
        for (CatalogEntry entrada : entradas) {
            tarjetas.add(new ArtworkCard(
                    entrada.artwork(),
                    Optional.ofNullable(entrada.record().rating()),
                    Optional.of(entrada.record()),
                    enPendientes,
                    mostrarTipo,
                    this::alAbrirObra));
        }

        vista.getCuadriculaObras().getChildren().setAll(tarjetas);
        vista.mostrarCuadricula();
    }

    private Integer parsearAnioSeleccionado() {
        String valor = vista.getFiltroAnio().getValue();
        if (valor == null || TODOS_ANIOS.equals(valor)) {
            return null;
        }
        try {
            return Integer.parseInt(valor);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private int contarFiltrosPanelActivos(String categoria, String franquicia, Integer anio, Integer mes) {
        int activos = 0;
        if (categoria != null && !TODAS_CATEGORIAS.equals(categoria)) {
            activos++;
        }
        if (franquicia != null && !TODAS_FRANQUICIAS.equals(franquicia)) {
            activos++;
        }
        if (anio != null) {
            activos++;
        }
        if (mes != null) {
            activos++;
        }
        return activos;
    }

    private void mostrarMensajeVacio(
            ArtworkType tipo,
            boolean enPendientes,
            String textoBusqueda,
            String categoria,
            String franquicia,
            Integer anio,
            Integer mes) {
        boolean hayFiltros = (textoBusqueda != null && !textoBusqueda.isBlank())
            || contarFiltrosPanelActivos(categoria, franquicia, anio, mes) > 0;

        if (hayFiltros) {
            vista.mostrarEstadoVacio(
                "No hay obras que coincidan con los filtros actuales",
                "Prueba a cambiar la búsqueda o a limpiar los filtros del panel lateral."
            );
            return;
        }

        String seccion = Formats.formatArtworkTypePluralLower(tipo);
        String modo = enPendientes ? "pendientes" : "en el historial";

        String titulo = tipo == null
            ? "Todavía no hay obras " + modo
            : "Todavía no hay " + seccion + " " + modo;

        String subtitulo = enPendientes
            ? "Las obras que marques como pendientes o en curso aparecerán aquí."
            : "Usa el botón «Nuevo registro» para añadir tu primer registro.";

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
        DetailView detalle = new DetailView(
                artworkService,
                reviewService,
                obra.getArtworkId(),
                this::volverDesdeDetalle);
        vista.mostrarDetalle(detalle);
    }

    private void volverDesdeDetalle() {
        vista.cerrarDetalle();
        recargarOpcionesFiltros();
        recargar();
    }

    private void alPulsarNuevoRegistro() {
        Window owner = vista.getScene() != null ? vista.getScene().getWindow() : null;
        ReviewState estadoInicial = vista.getBotonPendientes().isSelected()
                ? ReviewState.PENDING
                : ReviewState.DONE;
        RecordFormDialog
                .forCreateFromCatalog(owner, artworkService, reviewService, obtenerTipoActivo(), estadoInicial)
                .showAndReturn();
        recargarOpcionesFiltros();
        recargar();
    }
}
