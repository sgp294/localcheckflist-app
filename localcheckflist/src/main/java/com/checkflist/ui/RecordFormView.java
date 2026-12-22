package com.checkflist.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.ReviewRecord;
import com.checkflist.service.ReviewService;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Vista integrada en la ventana principal para crear un registro de consumo.
 * En modo catálogo muestra a la izquierda una lista filtrable de obras (con
 * «+ Añadir obra» arriba y «← Volver» abajo) y a la derecha la tarjeta del
 * registro con sus acciones integradas.
 */
public class RecordFormView extends BorderPane {

    private static final double ANCHO_COLUMNA_OBRAS = 350;
    private static final double ANCHO_MAXIMO_SIMPLE = 720;

    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final ReviewState defaultState;
    private final boolean modoCatalogo;
    private final Runnable alSolicitarNuevaObra;
    private final Consumer<Artwork> alSolicitarEditarObra;
    private final Consumer<ReviewRecord> alGuardar;
    private final Runnable alVolver;

    private final List<Artwork> todasLasObras = new ArrayList<>();
    private final TextField campoBuscarObra = new TextField();
    private final ComboBox<ArtworkType> filtroTipoObra = new ComboBox<>();
    private final VBox listaObras = new VBox(8);

    private Artwork obraSeleccionada;
    private final TextField campoObraElegida = new TextField();
    private final RecordEditorPane editor = new RecordEditorPane();

    private RecordFormView(
            ArtworkService artworkService,
            ReviewService reviewService,
            Artwork artwork,
            ReviewState defaultState,
            boolean modoCatalogo,
            Runnable alSolicitarNuevaObra,
            Consumer<Artwork> alSolicitarEditarObra,
            Consumer<ReviewRecord> alGuardar,
            Runnable alVolver) {
        this.artworkService = artworkService;
        this.reviewService = Objects.requireNonNull(reviewService, "El servicio de registros es obligatorio");
        this.obraSeleccionada = artwork;
        this.defaultState = defaultState == null ? ReviewState.DONE : defaultState;
        this.modoCatalogo = modoCatalogo;
        this.alSolicitarNuevaObra = alSolicitarNuevaObra;
        this.alSolicitarEditarObra = alSolicitarEditarObra;
        this.alGuardar = Objects.requireNonNull(alGuardar, "El callback de guardado es obligatorio");
        this.alVolver = Objects.requireNonNull(alVolver, "El callback de volver es obligatorio");

        construirEstructura();
    }

    /** Abre la vista desde el catálogo permitiendo elegir obra o crear/editar obras. */
    public static RecordFormView forCreateFromCatalog(
            ArtworkService artworkService,
            ReviewService reviewService,
            ReviewState defaultState,
            Runnable alSolicitarNuevaObra,
            Consumer<Artwork> alSolicitarEditarObra,
            Consumer<ReviewRecord> alGuardar,
            Runnable alVolver) {
        Objects.requireNonNull(artworkService, "El servicio de obras es obligatorio");
        return new RecordFormView(
                artworkService,
                reviewService,
                null,
                defaultState,
                true,
                alSolicitarNuevaObra,
                alSolicitarEditarObra,
                alGuardar,
                alVolver);
    }

    /** Crea la vista para añadir un registro nuevo a una obra concreta. */
    public static RecordFormView forCreate(
            ReviewService reviewService,
            Artwork artwork,
            Consumer<ReviewRecord> alGuardar,
            Runnable alVolver) {
        Objects.requireNonNull(artwork, "La obra es obligatoria");
        return new RecordFormView(
                null,
                reviewService,
                artwork,
                ReviewState.DONE,
                false,
                null,
                null,
                alGuardar,
                alVolver);
    }

    /** Recarga la lista de obras y selecciona la obra recién creada. */
    public void seleccionarObraCreada(Artwork obra) {
        if (modoCatalogo && obra != null) {
            recargarObras(obra.getArtworkId());
        }
    }

    /** Recarga la lista tras editar una obra preservando el filtro y la selección. */
    public void refrescarObrasTrasEdicion(Artwork editada) {
        if (!modoCatalogo) {
            return;
        }
        Integer idSeleccion = obraSeleccionada != null ? obraSeleccionada.getArtworkId() : null;
        if (editada != null && idSeleccion != null && idSeleccion.equals(editada.getArtworkId())) {
            obraSeleccionada = editada;
        }
        recargarObras(idSeleccion);
    }

    private void construirEstructura() {
        VBox panelFormulario = construirPanelFormulario();
        Label encabezado = new Label("Nuevo registro");
        encabezado.getStyleClass().add("titulo-modal");
        VBox.setVgrow(panelFormulario, Priority.ALWAYS);

        if (modoCatalogo) {
            VBox columnaDerecha = new VBox(12, encabezado, panelFormulario);
            columnaDerecha.setMinWidth(0);
            columnaDerecha.setMinHeight(0);
            HBox.setHgrow(columnaDerecha, Priority.ALWAYS);

            HBox maestroDetalle = new HBox(16, construirColumnaObras(), columnaDerecha);
            maestroDetalle.getStyleClass().add("ficha-maestro-detalle");
            maestroDetalle.setMinHeight(0);

            setCenter(maestroDetalle);
            recargarObras(null);
        } else {
            Button botonVolver = new Button("← Volver");
            botonVolver.setAccessibleText("Volver a la ficha de la obra");
            botonVolver.setOnAction(evento -> alVolver.run());

            HBox barraNavegacion = new HBox(botonVolver);
            barraNavegacion.setAlignment(Pos.CENTER_LEFT);

            VBox cuerpo = new VBox(14, barraNavegacion, encabezado, panelFormulario);
            cuerpo.setMaxWidth(ANCHO_MAXIMO_SIMPLE);
            cuerpo.getStyleClass().add("ficha-cuerpo");
            cuerpo.setMinHeight(0);
            HBox.setHgrow(cuerpo, Priority.ALWAYS);

            HBox envoltura = new HBox(cuerpo);
            envoltura.setAlignment(Pos.TOP_CENTER);
            envoltura.getStyleClass().add("ficha-envoltura");
            setCenter(envoltura);
        }
    }

    private VBox construirColumnaObras() {
        Button botonAnadirObra = new Button("+ Añadir obra");
        botonAnadirObra.getStyleClass().add("boton-principal");
        botonAnadirObra.setMaxWidth(Double.MAX_VALUE);
        botonAnadirObra.setAccessibleText("Añadir una nueva obra al catálogo");
        botonAnadirObra.setOnAction(evento -> {
            if (alSolicitarNuevaObra != null) {
                alSolicitarNuevaObra.run();
            }
        });

        campoBuscarObra.setPromptText("Buscar obra por título");
        campoBuscarObra.setAccessibleText("Filtrar obras por título");
        campoBuscarObra.textProperty().addListener((obs, anterior, nuevo) -> renderizarListaObras());
        HBox.setHgrow(campoBuscarObra, Priority.ALWAYS);

        configurarFiltroTipoObra();

        HBox filaFiltros = new HBox(8, campoBuscarObra, filtroTipoObra);
        filaFiltros.setAlignment(Pos.CENTER_LEFT);

        ScrollPane scrollObras = UiUtils.createVerticalScroll(listaObras, false);
        VBox.setVgrow(scrollObras, Priority.ALWAYS);

        Button botonVolver = new Button("← Volver");
        botonVolver.setMaxWidth(Double.MAX_VALUE);
        botonVolver.setAccessibleText("Volver a la lista de obras");
        botonVolver.setOnAction(evento -> alVolver.run());

        VBox columna = new VBox(10, botonAnadirObra, filaFiltros, scrollObras, botonVolver);
        columna.getStyleClass().add("ficha-columna-registros");
        columna.setMinWidth(ANCHO_COLUMNA_OBRAS);
        columna.setPrefWidth(ANCHO_COLUMNA_OBRAS);
        columna.setMaxWidth(ANCHO_COLUMNA_OBRAS);
        columna.setMinHeight(0);
        return columna;
    }

    private void configurarFiltroTipoObra() {
        filtroTipoObra.getItems().setAll(
                null,
                ArtworkType.FILM,
                ArtworkType.SERIE,
                ArtworkType.VIDEOGAME,
                ArtworkType.BOOK);
        UiUtils.configureComboBox(filtroTipoObra, tipo -> tipo == null ? "Todo" : Formats.formatArtworkType(tipo));
        filtroTipoObra.setValue(null);
        filtroTipoObra.setMinWidth(108);
        filtroTipoObra.setPrefWidth(120);
        filtroTipoObra.setAccessibleText("Filtrar obras por tipo");
        filtroTipoObra.valueProperty().addListener((obs, anterior, nuevo) -> renderizarListaObras());
    }

    private VBox construirPanelFormulario() {
        campoObraElegida.setEditable(false);
        campoObraElegida.setFocusTraversable(false);
        campoObraElegida.setPromptText("Elige la obra que vas a valorar");
        campoObraElegida.setAccessibleText("Obra seleccionada");
        actualizarCampoObraElegida();

        editor.setMinReviewHeight(56);
        editor.initForNew(defaultState);

        Button botonCancelar = new Button("Cancelar");
        botonCancelar.setOnAction(evento -> alVolver.run());

        Button botonGuardar = new Button("Guardar registro");
        botonGuardar.getStyleClass().add("boton-principal");
        botonGuardar.setOnAction(evento -> guardar());

        HBox filaBotones = new HBox(10, botonCancelar, botonGuardar);
        filaBotones.setAlignment(Pos.CENTER_RIGHT);

        VBox panel = new VBox(12,
                UiUtils.createFieldGroup("Obra", campoObraElegida),
                editor,
                filaBotones);
        panel.getStyleClass().add("formulario-panel");
        panel.setMinHeight(0);
        return panel;
    }

    private void recargarObras(Integer idASeleccionar) {
        todasLasObras.clear();
        if (artworkService != null) {
            for (Artwork obra : artworkService.listAll()) {
                if (!reviewService.isCurrentlyPending(obra.getArtworkId())) {
                    todasLasObras.add(obra);
                }
            }
        }
        Integer objetivo = idASeleccionar != null
                ? idASeleccionar
                : (obraSeleccionada != null ? obraSeleccionada.getArtworkId() : null);
        obraSeleccionada = objetivo == null ? null : todasLasObras.stream()
                .filter(o -> objetivo.equals(o.getArtworkId()))
                .findFirst()
                .orElse(null);
        actualizarCampoObraElegida();
        renderizarListaObras();
    }

    private void renderizarListaObras() {
        String filtro = UiUtils.normalizeKey(campoBuscarObra.getText());
        ArtworkType tipoFiltro = filtroTipoObra.getValue();
        List<Artwork> visibles = todasLasObras.stream()
                .filter(o -> tipoFiltro == null || o.getType() == tipoFiltro)
                .filter(o -> filtro.isEmpty() || UiUtils.normalizeKey(o.getTitle()).contains(filtro))
                .toList();

        listaObras.getChildren().clear();
        if (visibles.isEmpty()) {
            boolean hayFiltro = !filtro.isEmpty() || tipoFiltro != null;
            Label vacio = new Label(hayFiltro
                    ? "No hay obras que coincidan con los filtros."
                    : "Todavía no hay obras. Pulsa «Añadir obra».");
            vacio.getStyleClass().add("texto-atenuado");
            vacio.setWrapText(true);
            listaObras.getChildren().add(vacio);
            return;
        }

        for (Artwork obra : visibles) {
            listaObras.getChildren().add(crearItemObra(obra));
        }
    }

    private HBox crearItemObra(Artwork obra) {
        CoverView portada = new CoverView(
                obra.getTitle(),
                obra.getType(),
                obra.getImage(),
                CoverView.Size.COMPACT);

        Label titulo = new Label(obra.getTitle());
        titulo.getStyleClass().add("registro-estado");
        titulo.setTextOverrun(OverrunStyle.ELLIPSIS);
        titulo.setMinWidth(0);
        titulo.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(titulo, Priority.ALWAYS);

        Button botonEditar = new Button("Editar");
        botonEditar.getStyleClass().add("boton-item-editar");
        botonEditar.setMinWidth(Region.USE_PREF_SIZE);
        botonEditar.setAccessibleText("Editar obra " + obra.getTitle());
        botonEditar.setOnAction(evento -> {
            evento.consume();
            if (alSolicitarEditarObra != null) {
                alSolicitarEditarObra.accept(obra);
            }
        });
        botonEditar.addEventFilter(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);

        HBox filaTitulo = new HBox(8, titulo, botonEditar);
        filaTitulo.setAlignment(Pos.CENTER_LEFT);
        filaTitulo.setMaxWidth(Double.MAX_VALUE);

        Label chipTipo = new Label(Formats.formatArtworkType(obra.getType()));
        chipTipo.getStyleClass().addAll("chip-tipo", Formats.typeChipStyleClass(obra.getType()));
        chipTipo.setMinWidth(Region.USE_PREF_SIZE);

        HBox filaMeta = new HBox(6, chipTipo);
        filaMeta.setAlignment(Pos.CENTER_LEFT);
        if (obra.getFranchises() != null && !obra.getFranchises().isEmpty()) {
            Label franquicia = new Label(obra.getFranchises().get(0).getFranchise());
            franquicia.getStyleClass().add("tarjeta-franquicia");
            franquicia.setTextOverrun(OverrunStyle.ELLIPSIS);
            franquicia.setMinWidth(0);
            HBox.setHgrow(franquicia, Priority.ALWAYS);
            filaMeta.getChildren().add(franquicia);
        }

        VBox columnaInfo = new VBox(5, filaTitulo, filaMeta);
        columnaInfo.setAlignment(Pos.TOP_LEFT);
        columnaInfo.setMinWidth(0);
        HBox.setHgrow(columnaInfo, Priority.ALWAYS);

        HBox item = new HBox(10, portada, columnaInfo);
        item.setAlignment(Pos.TOP_LEFT);
        item.getStyleClass().add("obra-lista-item");
        item.setFocusTraversable(true);
        if (obraSeleccionada != null && Objects.equals(obraSeleccionada.getArtworkId(), obra.getArtworkId())) {
            item.getStyleClass().add("obra-lista-item-seleccionado");
        }

        Runnable seleccionar = () -> {
            obraSeleccionada = obra;
            actualizarCampoObraElegida();
            renderizarListaObras();
            editor.hideError();
        };

        item.setOnMouseClicked(evento -> seleccionar.run());
        item.setOnKeyPressed(evento -> {
            if (evento.getCode() == KeyCode.ENTER || evento.getCode() == KeyCode.SPACE) {
                evento.consume();
                seleccionar.run();
            }
        });
        return item;
    }

    private void actualizarCampoObraElegida() {
        if (obraSeleccionada == null) {
            campoObraElegida.clear();
        } else {
            campoObraElegida.setText(obraSeleccionada.getTitle()
                    + " (" + Formats.formatArtworkType(obraSeleccionada.getType()) + ")");
        }
    }

    private void guardar() {
        if (obraSeleccionada == null) {
            editor.showError("Elige una obra de la lista de la izquierda o pulsa «Añadir obra».", campoBuscarObra);
            return;
        }
        Optional<RecordEditorPane.Values> valoresOpt = editor.validateAndCollect();
        if (valoresOpt.isEmpty()) {
            return;
        }
        RecordEditorPane.Values v = valoresOpt.get();
        ReviewRecord guardado = reviewService.create(
                obraSeleccionada.getArtworkId(),
                v.state(),
                v.beginDate(),
                v.endDate(),
                v.rating(),
                v.review());
        alGuardar.accept(guardado);
    }
}
