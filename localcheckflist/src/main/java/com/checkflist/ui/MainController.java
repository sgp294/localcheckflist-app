package com.checkflist.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.CatalogEntry;
import com.checkflist.service.ReviewRecord;
import com.checkflist.service.ReviewService;
import com.checkflist.ui.AppPreferences.HistoryGrouping;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Tab;
import javafx.scene.control.Toggle;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;

/**
 * Controlador de {@link MainView}.
 *
 * <p>Gestiona pestañas, menú de ajustes, búsqueda en tiempo real, panel lateral
 * de filtros y la pila de vistas integradas (ficha de obra, registro y
 * formulario de obra).</p>
 */
public class MainController {

    /** Opción por defecto del filtro de categorías. */
    public static final String TODAS_CATEGORIAS = "Todas las categorías";

    /** Opción por defecto del filtro de franquicias. */
    public static final String TODAS_FRANQUICIAS = "Todas las franquicias";

    /** Opción por defecto del filtro de plataformas o dónde ver. */
    public static final String TODAS_PLATAFORMAS = "Todas las plataformas";

    /** Opción por defecto del filtro de años. */
    public static final String TODOS_ANIOS = "Todos los años";

    private final MainView vista;
    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private boolean actualizandoFiltros;

    /**
     * Crea el controlador y enlaza los eventos de la vista principal.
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
     * {@code Ctrl+N} (nuevo registro), {@code Ctrl+F} (enfocar búsqueda) y
     * {@code Esc} (cerrar panel de filtros, subvista integrada o ajustes).
     */
    public void instalarAtajos(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ESCAPE) {
                if (vista.estaPanelFiltrosAbierto()) {
                    evento.consume();
                    vista.cerrarPanelFiltros();
                } else if (vista.getSubVistaActual() instanceof DetailView detalle
                        && detalle.estaVisorPortadaAbierto()) {
                    evento.consume();
                    detalle.cerrarVisorPortada();
                } else if (vista.getSubVistaActual() instanceof ArtworkFormView formulario
                        && formulario.estaVisorPortadaAbierto()) {
                    evento.consume();
                    formulario.cerrarVisorPortada();
                } else if (vista.getSubVistaActual() instanceof ArtworkFormView formulario
                        && formulario.estaBusquedaWebAbierta()) {
                    evento.consume();
                    formulario.cerrarBusquedaWeb();
                } else if (vista.tieneSubVistasAbiertas()) {
                    evento.consume();
                    vista.popSubView();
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
                if (!vista.clearSubViews() && vista.tieneSubVistasAbiertas()) {
                    return;
                }
                if (vista.getBotonAjustes().isSelected()) {
                    vista.getBotonAjustes().setSelected(false);
                }
                recargarOpcionesFiltros();
                recargar();
                vista.getCampoBusqueda().requestFocus();
                vista.getCampoBusqueda().selectAll();
            }
        });
    }

    private void enlazarEventos() {
        vista.getBotonAjustes().selectedProperty().addListener((obs, anterior, activo) -> {
            if (activo && !vista.puedeCerrarSubVistas()) {
                vista.getBotonAjustes().setSelected(false);
                return;
            }
            vista.mostrarAjustes(activo);
            if (!activo) {
                recargarOpcionesFiltros();
                recargar();
            }
        });

        // Volver a la lista si el usuario pulsa cualquier pestaña (incluida la ya seleccionada).
        vista.getPestanas().addEventFilter(MouseEvent.MOUSE_PRESSED, evento -> {
            if (clicDentroDePestana(evento.getTarget())) {
                if (vista.tieneSubVistasAbiertas()) {
                    if (vista.clearSubViews()) {
                        recargarOpcionesFiltros();
                        recargar();
                    }
                } else if (vista.getBotonAjustes().isSelected()) {
                    vista.getBotonAjustes().setSelected(false);
                }
            }
        });

        // Garantizar que siempre haya un botón activo entre Pendientes e Historial.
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
                if (vista.tieneSubVistasAbiertas()) {
                    vista.clearSubViews();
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

        vista.getFiltroPlataforma().valueProperty()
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
        vista.getVistaAjustes().setOnHistoryGroupingChanged(this::recargar);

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
            vista.getFiltroPlataforma().setValue(TODAS_PLATAFORMAS);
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

            vista.configurarFiltroPlataformaPorTipo(tipo);
            String plataformaPrevia = vista.getFiltroPlataforma().getValue();
            List<String> opcionesPlataforma = new ArrayList<>();
            opcionesPlataforma.add(TODAS_PLATAFORMAS);
            if (tipo != ArtworkType.BOOK) {
                opcionesPlataforma.addAll(artworkService.listPlatforms(tipo));
            }
            vista.getFiltroPlataforma().getItems().setAll(opcionesPlataforma);
            if (tipo != ArtworkType.BOOK
                    && plataformaPrevia != null
                    && opcionesPlataforma.contains(plataformaPrevia)) {
                vista.getFiltroPlataforma().setValue(plataformaPrevia);
            } else {
                vista.getFiltroPlataforma().setValue(TODAS_PLATAFORMAS);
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
        String plataforma = tipo == ArtworkType.BOOK ? TODAS_PLATAFORMAS : vista.getFiltroPlataforma().getValue();
        Integer anio = parsearAnioSeleccionado();
        Integer mes = vista.getFiltroMes().getValue();

        vista.actualizarIndicadorFiltros(contarFiltrosPanelActivos(categoria, franquicia, plataforma, anio, mes));

        List<CatalogEntry> entradas = artworkService.listEntries(
                tipo,
                textoBusqueda,
                categoria,
                franquicia,
                plataforma,
                anio,
                mes,
                enPendientes,
                AppPreferences.isHistoryNewestFirst());

        if (entradas.isEmpty()) {
            mostrarMensajeVacio(tipo, enPendientes, textoBusqueda, categoria, franquicia, plataforma, anio, mes);
            return;
        }

        boolean mostrarTipo = tipo == null;
        if (enPendientes) {
            List<ArtworkCard> enCurso = new ArrayList<>();
            List<ArtworkCard> pendientes = new ArrayList<>();
            for (CatalogEntry entrada : entradas) {
                ArtworkCard tarjeta = new ArtworkCard(
                        entrada.artwork(),
                        Optional.ofNullable(entrada.record().rating()),
                        Optional.of(entrada.record()),
                        true,
                        mostrarTipo,
                        this::alAbrirObra);
                if (entrada.record().state() == ReviewState.WATCHING) {
                    enCurso.add(tarjeta);
                } else {
                    pendientes.add(tarjeta);
                }
            }
            vista.mostrarSeccionesPendientes(enCurso, pendientes);
        } else {
            HistoryGrouping agrupacion = AppPreferences.getHistoryGrouping();
            if (agrupacion == HistoryGrouping.NONE) {
                List<ArtworkCard> tarjetas = new ArrayList<>(entradas.size());
                for (CatalogEntry entrada : entradas) {
                    tarjetas.add(new ArtworkCard(
                            entrada.artwork(),
                            Optional.ofNullable(entrada.record().rating()),
                            Optional.of(entrada.record()),
                            false,
                            mostrarTipo,
                            this::alAbrirObra));
                }
                vista.mostrarTarjetas(tarjetas);
            } else {
                Map<String, List<ArtworkCard>> secciones = new LinkedHashMap<>();
                for (CatalogEntry entrada : entradas) {
                    String etiqueta = Formats.formatHistorySectionLabel(entrada.record(), agrupacion);
                    ArtworkCard tarjeta = new ArtworkCard(
                            entrada.artwork(),
                            Optional.ofNullable(entrada.record().rating()),
                            Optional.of(entrada.record()),
                            false,
                            mostrarTipo,
                            this::alAbrirObra);
                    secciones.computeIfAbsent(etiqueta, k -> new ArrayList<>()).add(tarjeta);
                }
                vista.mostrarSecciones(secciones);
            }
        }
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

    private int contarFiltrosPanelActivos(
            String categoria,
            String franquicia,
            String plataforma,
            Integer anio,
            Integer mes) {
        int activos = 0;
        if (categoria != null && !TODAS_CATEGORIAS.equals(categoria)) {
            activos++;
        }
        if (franquicia != null && !TODAS_FRANQUICIAS.equals(franquicia)) {
            activos++;
        }
        if (plataforma != null && !TODAS_PLATAFORMAS.equals(plataforma)) {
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
            String plataforma,
            Integer anio,
            Integer mes) {
        boolean hayFiltros = (textoBusqueda != null && !textoBusqueda.isBlank())
            || contarFiltrosPanelActivos(categoria, franquicia, plataforma, anio, mes) > 0;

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
        DetailView[] ref = new DetailView[1];
        DetailView detalle = new DetailView(
                artworkService,
                reviewService,
                obra.getArtworkId(),
                vista::popSubView,
                obraAEditar -> abrirEditorObra(obraAEditar, ref[0]),
                obraParaRegistro -> abrirNuevoRegistroDeObra(obraParaRegistro, ref[0]));
        ref[0] = detalle;

        vista.pushSubView(detalle, () -> {
            recargarOpcionesFiltros();
            recargar();
        }, () -> true);
    }

    private void abrirEditorObra(Artwork obra, DetailView detalle) {
        ArtworkFormView[] ref = new ArtworkFormView[1];
        ArtworkFormView formulario = ArtworkFormView.forEdit(
                artworkService,
                obra,
                guardada -> vista.popSubView(),
                vista::popSubView);
        ref[0] = formulario;

        vista.pushSubView(formulario, detalle::refrescar, () -> !ref[0].estaCopiando());
    }

    private void abrirNuevoRegistroDeObra(Artwork obra, DetailView detalle) {
        RecordFormView formulario = RecordFormView.forCreate(
                reviewService,
                obra,
                guardado -> vista.popSubView(),
                vista::popSubView);
        vista.pushSubView(formulario, detalle::refrescar, () -> true);
    }

    private void alPulsarNuevoRegistro() {
        if (!vista.puedeCerrarSubVistas()) {
            return;
        }
        ReviewState estadoInicial = vista.getBotonPendientes().isSelected()
                ? ReviewState.PENDING
                : ReviewState.DONE;

        RecordFormView[] refRegistro = new RecordFormView[1];
        RecordFormView formularioRegistro = RecordFormView.forCreateFromCatalog(
                artworkService,
                reviewService,
                estadoInicial,
                () -> abrirNuevaObraDesdeRegistro(refRegistro[0]),
                obraAEditar -> abrirEditarObraDesdeRegistro(obraAEditar, refRegistro[0]),
                guardado -> vista.popSubView(),
                vista::popSubView);
        refRegistro[0] = formularioRegistro;

        vista.pushSubView(formularioRegistro, () -> {
            recargarOpcionesFiltros();
            recargar();
        }, () -> true);
    }

    private void abrirNuevaObraDesdeRegistro(RecordFormView formularioRegistro) {
        ArtworkFormView[] refObra = new ArtworkFormView[1];
        ArtworkFormView formularioObra = ArtworkFormView.forCreate(
                artworkService,
                obtenerTipoActivo(),
                creada -> {
                    formularioRegistro.seleccionarObraCreada(creada);
                    vista.popSubView();
                },
                vista::popSubView);
        refObra[0] = formularioObra;

        vista.pushSubView(formularioObra, null, () -> !refObra[0].estaCopiando());
    }

    private void abrirEditarObraDesdeRegistro(Artwork obra, RecordFormView formularioRegistro) {
        ArtworkFormView[] refObra = new ArtworkFormView[1];
        ArtworkFormView formularioObra = ArtworkFormView.forEdit(
                artworkService,
                obra,
                editada -> {
                    formularioRegistro.refrescarObrasTrasEdicion(editada);
                    vista.popSubView();
                },
                vista::popSubView);
        refObra[0] = formularioObra;

        vista.pushSubView(formularioObra, null, () -> !refObra[0].estaCopiando());
    }
}
