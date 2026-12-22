package com.checkflist.ui;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.AudioVisual;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.RepeatAction;
import com.checkflist.service.ReviewRecord;
import com.checkflist.service.ReviewService;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * Vista integrada en la ventana principal para crear o editar un registro de
 * consumo. En modo catálogo muestra a la izquierda una lista filtrable de obras
 * (con «Añadir obra» arriba y «← Volver» abajo) y a la derecha la tarjeta del
 * registro con sus acciones integradas.
 */
public class RecordFormView extends BorderPane {

    private static final double ANCHO_COLUMNA_OBRAS = 350;
    private static final double ANCHO_MAXIMO_SIMPLE = 720;

    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final ReviewState defaultState;
    private final boolean modoCatalogo;
    private final ReviewRecord registroExistente;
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
    private final StateSelector selectorEstado = new StateSelector();
    private final PartialDateField campoInicio = new PartialDateField();
    private final PartialDateField campoFin = new PartialDateField();
    private final StarRatingControl selectorValoracion = new StarRatingControl();
    private final TextArea areaResena = new TextArea();
    private final Label etiquetaError = new Label();
    private final Button botonGuardar = new Button("Guardar registro");

    private RecordFormView(
            ArtworkService artworkService,
            ReviewService reviewService,
            Artwork artwork,
            ReviewState defaultState,
            boolean modoCatalogo,
            ReviewRecord registroExistente,
            Runnable alSolicitarNuevaObra,
            Consumer<Artwork> alSolicitarEditarObra,
            Consumer<ReviewRecord> alGuardar,
            Runnable alVolver) {
        this.artworkService = artworkService;
        this.reviewService = Objects.requireNonNull(reviewService, "El servicio de registros es obligatorio");
        this.obraSeleccionada = artwork;
        this.defaultState = defaultState == null ? ReviewState.DONE : defaultState;
        this.modoCatalogo = modoCatalogo;
        this.registroExistente = registroExistente;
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
                null,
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
                null,
                alGuardar,
                alVolver);
    }

    /** Crea la vista para editar un registro existente. */
    public static RecordFormView forEdit(
            ReviewService reviewService,
            Artwork artwork,
            ReviewRecord existing,
            Consumer<ReviewRecord> alGuardar,
            Runnable alVolver) {
        Objects.requireNonNull(artwork, "La obra es obligatoria");
        Objects.requireNonNull(existing, "El registro a editar es obligatorio");
        return new RecordFormView(
                null,
                reviewService,
                artwork,
                existing.state(),
                false,
                existing,
                null,
                null,
                alGuardar,
                alVolver);
    }

    /** Recarga la lista de obras y selecciona la obra recién creada. */
    public void seleccionarObraCreada(Artwork obra) {
        if (!modoCatalogo || obra == null) {
            return;
        }
        recargarObras(obra.getArtworkId());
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

        if (modoCatalogo) {
            VBox columnaIzquierda = construirColumnaObras();

            Label encabezado = new Label("Nuevo registro");
            encabezado.getStyleClass().add("titulo-modal");

            VBox.setVgrow(panelFormulario, Priority.ALWAYS);
            VBox columnaDerecha = new VBox(12, encabezado, panelFormulario);
            columnaDerecha.setMinWidth(0);
            columnaDerecha.setMinHeight(0);
            HBox.setHgrow(columnaDerecha, Priority.ALWAYS);

            HBox maestroDetalle = new HBox(16, columnaIzquierda, columnaDerecha);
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

            Label encabezado = new Label(registroExistente != null ? "Editar registro" : "Nuevo registro");
            encabezado.getStyleClass().add("titulo-modal");

            VBox.setVgrow(panelFormulario, Priority.ALWAYS);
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

        validarBloqueoPendiente();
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

        ScrollPane scrollObras = new ScrollPane(listaObras);
        scrollObras.setFitToWidth(true);
        scrollObras.setFocusTraversable(false);
        scrollObras.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollObras.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollObras.getStyleClass().add("zona-desplazamiento");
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
        filtroTipoObra.setConverter(new StringConverter<>() {
            @Override
            public String toString(ArtworkType tipo) {
                return tipo == null ? "Todo" : Formats.formatArtworkType(tipo);
            }

            @Override
            public ArtworkType fromString(String text) {
                return null;
            }
        });
        filtroTipoObra.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(ArtworkType item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : (item == null ? "Todo" : Formats.formatArtworkType(item)));
            }
        });
        filtroTipoObra.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(ArtworkType item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : (item == null ? "Todo" : Formats.formatArtworkType(item)));
            }
        });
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

        selectorEstado.setFullWidth(true);
        selectorEstado.setOnChange(() -> {
            ocultarErrorSiNoBloqueado();
            if (registroExistente == null) {
                ajustarFechasPorDefectoSiVacias(selectorEstado.getState());
            }
        });
        campoInicio.setOnChange(this::ocultarErrorSiNoBloqueado);
        campoFin.setOnChange(this::ocultarErrorSiNoBloqueado);
        selectorValoracion.setOnChange(this::ocultarErrorSiNoBloqueado);

        GridPane rejillaFechas = new GridPane();
        rejillaFechas.setHgap(16);
        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(50);
        col1.setHgrow(Priority.ALWAYS);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(50);
        col2.setHgrow(Priority.ALWAYS);
        rejillaFechas.getColumnConstraints().addAll(col1, col2);
        rejillaFechas.add(crearGrupoCampo("Fecha de inicio", campoInicio, campoInicio.getFocusControl()), 0, 0);
        rejillaFechas.add(crearGrupoCampo("Fecha de fin", campoFin, campoFin.getFocusControl()), 1, 0);

        selectorValoracion.setAlignment(Pos.CENTER);
        selectorValoracion.setMaxWidth(Double.MAX_VALUE);

        areaResena.setPrefRowCount(3);
        areaResena.setMinHeight(56);
        areaResena.setWrapText(true);
        areaResena.setPromptText("Escribe tu reseña o notas personales (opcional)");
        VBox.setVgrow(areaResena, Priority.ALWAYS);

        VBox grupoResena = crearGrupoCampo("Reseña privada", areaResena, areaResena);
        VBox.setVgrow(grupoResena, Priority.ALWAYS);

        if (registroExistente != null) {
            selectorEstado.setState(registroExistente.state());
            campoInicio.setDateValue(registroExistente.beginDate());
            campoFin.setDateValue(registroExistente.endDate());
            selectorValoracion.setRating(registroExistente.rating());
            areaResena.setText(registroExistente.review());
        } else {
            selectorEstado.setState(defaultState);
            inicializarFechasParaNuevo(defaultState);
            selectorValoracion.setRating(null);
            areaResena.clear();
        }

        etiquetaError.getStyleClass().add("mensaje-error");
        etiquetaError.setWrapText(true);
        ocultarError();

        Button botonCancelar = new Button("Cancelar");
        botonCancelar.setOnAction(evento -> alVolver.run());

        botonGuardar.getStyleClass().add("boton-principal");
        botonGuardar.setOnAction(evento -> guardar());

        HBox filaBotones = new HBox(10, botonCancelar, botonGuardar);
        filaBotones.setAlignment(Pos.CENTER_RIGHT);

        VBox panel = new VBox(12,
                crearGrupoCampo("Obra", campoObraElegida, campoObraElegida),
                crearGrupoCampo("Estado", selectorEstado, selectorEstado.getFocusControl()),
                rejillaFechas,
                crearGrupoCampo("Valoración", selectorValoracion, selectorValoracion.getFocusControl()),
                grupoResena,
                etiquetaError,
                filaBotones);
        panel.getStyleClass().add("formulario-panel");
        panel.setMinHeight(0);
        return panel;
    }

    private void recargarObras(Integer idASeleccionar) {
        todasLasObras.clear();
        if (artworkService != null) {
            todasLasObras.addAll(artworkService.listAll());
        }
        if (idASeleccionar != null) {
            obraSeleccionada = todasLasObras.stream()
                    .filter(o -> idASeleccionar.equals(o.getArtworkId()))
                    .findFirst()
                    .orElse(null);
        } else if (obraSeleccionada != null) {
            Integer actualId = obraSeleccionada.getArtworkId();
            obraSeleccionada = todasLasObras.stream()
                    .filter(o -> actualId.equals(o.getArtworkId()))
                    .findFirst()
                    .orElse(null);
        }
        actualizarCampoObraElegida();
        renderizarListaObras();
        validarBloqueoPendiente();
    }

    private void renderizarListaObras() {
        String filtro = normalizarClave(campoBuscarObra.getText());
        ArtworkType tipoFiltro = filtroTipoObra.getValue();
        List<Artwork> visibles = todasLasObras.stream()
                .filter(o -> tipoFiltro == null || o.getType() == tipoFiltro)
                .filter(o -> filtro.isEmpty() || normalizarClave(o.getTitle()).contains(filtro))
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

        // Fila a: Título - Botón de editar obra pegado al borde derecho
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

        // Fila b: Tipo de obra - Franquicia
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

        // Fila c: Dónde ver, plataforma o formato del libro (icono + nombre)
        List<Node> capsulas = buildOriginPills(obra);
        if (!capsulas.isEmpty()) {
            FlowPane filaPlataformas = new FlowPane(5, 5);
            filaPlataformas.setAlignment(Pos.CENTER_LEFT);
            filaPlataformas.getChildren().setAll(capsulas);
            columnaInfo.getChildren().add(filaPlataformas);
        }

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
            validarBloqueoPendiente();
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

    private List<Node> buildOriginPills(Artwork artwork) {
        List<Node> nodes = new ArrayList<>();
        if (artwork instanceof AudioVisual audioVisual && audioVisual.getWhereToSee() != null) {
            for (WhereToSee service : audioVisual.getWhereToSee()) {
                if (service != null && service.getWhereToSee() != null && !service.getWhereToSee().isBlank()) {
                    nodes.add(PlatformBadge.createPill(service.getWhereToSee(), service.getImage()));
                }
            }
        } else if (artwork instanceof Videogame videogame && videogame.getPlatform() != null) {
            for (GamePlatform platform : videogame.getPlatform()) {
                if (platform != null && platform.getGameplatform() != null && !platform.getGameplatform().isBlank()) {
                    nodes.add(PlatformBadge.createPill(platform.getGameplatform(), platform.getImage()));
                }
            }
        } else if (artwork instanceof Book book && book.getFormats() != null) {
            for (BookFormat format : book.getFormats()) {
                if (format != null) {
                    nodes.add(PlatformBadge.createBookFormatPill(format));
                }
            }
        }
        return nodes;
    }

    private void actualizarCampoObraElegida() {
        if (obraSeleccionada == null) {
            campoObraElegida.clear();
        } else {
            campoObraElegida.setText(obraSeleccionada.getTitle()
                    + " (" + Formats.formatArtworkType(obraSeleccionada.getType()) + ")");
        }
    }

    private void inicializarFechasParaNuevo(ReviewState estado) {
        String hoy = LocalDate.now().toString();
        switch (estado) {
            case PENDING -> {
                campoInicio.setDateValue("");
                campoFin.setDateValue("");
            }
            case WATCHING -> {
                campoInicio.setDateValue(hoy);
                campoFin.setDateValue("");
            }
            case DONE -> {
                campoInicio.setDateValue("");
                campoFin.setDateValue(hoy);
            }
        }
    }

    private void ajustarFechasPorDefectoSiVacias(ReviewState nuevoEstado) {
        String hoy = LocalDate.now().toString();
        if (nuevoEstado == ReviewState.WATCHING && campoInicio.getDateValue().isEmpty()) {
            campoInicio.setDateValue(hoy);
        } else if (nuevoEstado == ReviewState.DONE && campoFin.getDateValue().isEmpty()) {
            campoFin.setDateValue(hoy);
        }
    }

    private boolean estaBloqueadoPorPendiente() {
        return registroExistente == null
                && obraSeleccionada != null
                && reviewService.isCurrentlyPending(obraSeleccionada.getArtworkId());
    }

    private void validarBloqueoPendiente() {
        if (registroExistente != null) {
            botonGuardar.setDisable(false);
            return;
        }
        if (obraSeleccionada == null) {
            botonGuardar.setDisable(false);
            ocultarError();
            return;
        }
        if (estaBloqueadoPorPendiente()) {
            botonGuardar.setDisable(true);
            mostrarError(
                    "Esta obra ya tiene un registro pendiente o en curso. Edítalo desde su ficha antes de añadir otro.",
                    null);
        } else {
            botonGuardar.setDisable(false);
            ocultarError();
        }
    }

    private void ocultarErrorSiNoBloqueado() {
        if (!estaBloqueadoPorPendiente()) {
            ocultarError();
        }
    }

    private VBox crearGrupoCampo(String textoEtiqueta, Node contenido, Node nodoDestinoEtiqueta) {
        Label etiqueta = new Label(textoEtiqueta);
        etiqueta.getStyleClass().add("etiqueta-campo");
        etiqueta.setLabelFor(nodoDestinoEtiqueta);
        return new VBox(5, etiqueta, contenido);
    }

    private void guardar() {
        if (obraSeleccionada == null) {
            mostrarError("Elige una obra de la lista de la izquierda o pulsa «Añadir obra».", campoBuscarObra);
            return;
        }
        if (estaBloqueadoPorPendiente()) {
            mostrarError(
                    "Esta obra ya tiene un registro pendiente o en curso. Edítalo desde su ficha antes de añadir otro.",
                    null);
            return;
        }

        ocultarError();

        Optional<String> errorInicio = campoInicio.validate("la fecha de inicio");
        if (errorInicio.isPresent()) {
            mostrarError(errorInicio.get(), campoInicio.getFocusControl());
            return;
        }
        Optional<String> errorFin = campoFin.validate("la fecha de fin");
        if (errorFin.isPresent()) {
            mostrarError(errorFin.get(), campoFin.getFocusControl());
            return;
        }

        Optional<LocalDate> inicioCompleto = campoInicio.getFullDate();
        Optional<LocalDate> finCompleta = campoFin.getFullDate();
        if (inicioCompleto.isPresent()
                && finCompleta.isPresent()
                && finCompleta.get().isBefore(inicioCompleto.get())) {
            mostrarError("La fecha de fin no puede ser anterior a la de inicio.", campoFin.getFocusControl());
            return;
        }

        ReviewState estado = selectorEstado.getState();
        String inicio = campoInicio.getDateValue();
        String fin = campoFin.getDateValue();
        Integer valoracion = selectorValoracion.getRating();
        String resena = areaResena.getText() == null ? "" : areaResena.getText().trim();

        ReviewRecord guardado;
        if (registroExistente != null) {
            guardado = reviewService.update(
                    registroExistente.id(),
                    estado,
                    inicio,
                    fin,
                    valoracion,
                    resena);
        } else {
            guardado = reviewService.create(
                    obraSeleccionada.getArtworkId(),
                    estado,
                    inicio,
                    fin,
                    valoracion,
                    resena,
                    RepeatAction.ADD);
        }

        alGuardar.accept(guardado);
    }

    private void mostrarError(String mensaje, Node enfocar) {
        etiquetaError.setText(mensaje);
        etiquetaError.setVisible(true);
        etiquetaError.setManaged(true);
        if (enfocar != null) {
            enfocar.requestFocus();
        }
    }

    private void ocultarError() {
        etiquetaError.setText("");
        etiquetaError.setVisible(false);
        etiquetaError.setManaged(false);
    }

    private static String normalizarClave(String texto) {
        return texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
    }
}
