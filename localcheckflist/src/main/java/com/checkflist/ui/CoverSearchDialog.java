package com.checkflist.ui;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.checkflist.model.ArtworkType;
import com.checkflist.service.CoverSearchService;
import com.checkflist.service.WebCoverResult;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Diálogo modal para buscar portadas en internet (o pegar una URL directa),
 * previsualizar miniaturas de forma asíncrona mediante {@link CoverSearchService}
 * y seleccionar una para guardarla localmente en {@code covers/}.
 */
public final class CoverSearchDialog extends Stage {

    private static final double ANCHO_MINIATURA = 110;
    private static final double ALTO_MINIATURA = 158;
    private static final int HILOS_MINIATURAS = 4;
    private static final String FUENTE_URL_DIRECTA = "URL directa";

    private final CoverSearchService searchService;
    private final ArtworkType artworkType;

    private final TextField campoBusqueda = new TextField();
    private final Button botonBuscar = new Button("Buscar");
    private final Label etiquetaEstado = new Label();
    private final FlowPane cuadriculaResultados = new FlowPane(12, 12);
    private final Button botonUsar = new Button("Usar portada");

    private Task<List<WebCoverResult>> tareaActual;
    private ExecutorService executorMiniaturas;
    private int generacionBusqueda;
    private String ultimaConsulta = "";
    private boolean cerrado;

    private Button tarjetaSeleccionada;
    private WebCoverResult resultadoSeleccionado;
    private WebCoverResult resultadoConfirmado;

    /**
     * Crea el diálogo de búsqueda de portadas.
     *
     * @param owner ventana propietaria
     * @param searchService servicio de búsqueda de portadas
     * @param artworkType tipo de obra para priorizar fuentes adecuadas
     * @param initialQuery título inicial para buscar automáticamente
     */
    public CoverSearchDialog(
            Window owner,
            CoverSearchService searchService,
            ArtworkType artworkType,
            String initialQuery) {
        this.searchService = Objects.requireNonNull(searchService, "El servicio de búsqueda es obligatorio");
        this.artworkType = artworkType == null ? ArtworkType.FILM : artworkType;

        initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            initOwner(owner);
        }
        setTitle("Buscar portada en internet");
        setMinWidth(560);
        setMinHeight(440);

        BorderPane raiz = construirEstructura(initialQuery);
        Scene scene = new Scene(raiz, 680, 560);
        ThemeManager.apply(scene, this);

        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ESCAPE) {
                evento.consume();
                cerrarDialogo();
            }
        });

        setOnCloseRequest(evento -> {
            cerrado = true;
            cancelarTrabajoEnCurso();
        });
        setScene(scene);

        if (initialQuery != null && !initialQuery.isBlank()) {
            ejecutarBusqueda();
        } else {
            mostrarEstado("Escribe un título (o su título original en inglés) o pega una URL directa de imagen y pulsa «Buscar».", false);
        }
    }

    /** Muestra el diálogo y devuelve la portada seleccionada si se confirmó. */
    public Optional<WebCoverResult> showAndReturn() {
        showAndWait();
        return Optional.ofNullable(resultadoConfirmado);
    }

    private BorderPane construirEstructura(String initialQuery) {
        Label encabezado = new Label("Buscar portada en internet");
        encabezado.getStyleClass().add("titulo-modal");

        campoBusqueda.setPromptText("Buscar por título o pegar URL de imagen");
        campoBusqueda.setAccessibleText("Buscar portada por título o URL");
        campoBusqueda.setText(initialQuery == null ? "" : initialQuery.trim());
        HBox.setHgrow(campoBusqueda, Priority.ALWAYS);

        botonBuscar.getStyleClass().add("boton-principal");
        botonBuscar.setDefaultButton(true);
        botonBuscar.setOnAction(evento -> ejecutarBusqueda());

        HBox filaBusqueda = new HBox(8, campoBusqueda, botonBuscar);
        filaBusqueda.setAlignment(Pos.CENTER_LEFT);

        etiquetaEstado.setWrapText(true);
        etiquetaEstado.getStyleClass().add("texto-atenuado");

        VBox cabecera = new VBox(10, encabezado, filaBusqueda, etiquetaEstado);
        cabecera.getStyleClass().add("modal-contenedor");

        cuadriculaResultados.setAlignment(Pos.TOP_LEFT);
        cuadriculaResultados.getStyleClass().add("cuadricula-portadas-web");

        ScrollPane scroll = new ScrollPane(cuadriculaResultados);
        scroll.setFitToWidth(true);
        scroll.setFocusTraversable(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("zona-desplazamiento");

        Button botonCancelar = new Button("Cancelar");
        botonCancelar.setCancelButton(true);
        botonCancelar.setOnAction(evento -> cerrarDialogo());

        botonUsar.getStyleClass().add("boton-principal");
        botonUsar.setDisable(true);
        botonUsar.setOnAction(evento -> confirmarSeleccion());

        HBox pie = new HBox(10, botonCancelar, botonUsar);
        pie.setAlignment(Pos.CENTER_RIGHT);
        pie.getStyleClass().add("ficha-pie");

        BorderPane raiz = new BorderPane();
        raiz.setTop(cabecera);
        raiz.setCenter(scroll);
        raiz.setBottom(pie);
        return raiz;
    }

    private void ejecutarBusqueda() {
        String consulta = campoBusqueda.getText();
        if (consulta == null || consulta.isBlank()) {
            mostrarEstado("Escribe un título o pega una URL de imagen.", true);
            campoBusqueda.requestFocus();
            return;
        }

        ultimaConsulta = consulta.trim();
        cancelarTrabajoEnCurso();
        limpiarResultados();
        int generacion = ++generacionBusqueda;

        mostrarEstado("Buscando portadas…", false);
        botonBuscar.setDisable(true);

        Task<List<WebCoverResult>> tarea = new Task<>() {
            @Override
            protected List<WebCoverResult> call() throws Exception {
                return searchService.search(ultimaConsulta, artworkType);
            }
        };
        tareaActual = tarea;

        tarea.setOnSucceeded(evento -> {
            if (cerrado || tareaActual != tarea || generacion != generacionBusqueda) {
                return;
            }
            botonBuscar.setDisable(false);
            List<WebCoverResult> resultados = tarea.getValue();
            if (resultados == null || resultados.isEmpty()) {
                mostrarMensajeSinResultados();
                return;
            }
            mostrarResultados(resultados, generacion);
            actualizarEstadoResultados();
        });

        tarea.setOnFailed(evento -> {
            if (cerrado || tareaActual != tarea || generacion != generacionBusqueda) {
                return;
            }
            botonBuscar.setDisable(false);
            mostrarEstado("No se pudo conectar para buscar portadas. Revisa tu conexión o pega una URL directa.", true);
        });

        Thread hilo = new Thread(tarea, "busqueda-portadas");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void mostrarResultados(List<WebCoverResult> resultados, int generacion) {
        ExecutorService executor = crearExecutorMiniaturas();
        executorMiniaturas = executor;
        for (WebCoverResult resultado : resultados) {
            Button tarjeta = crearTarjetaResultado(resultado, executor, generacion);
            cuadriculaResultados.getChildren().add(tarjeta);
        }
    }

    private Button crearTarjetaResultado(WebCoverResult resultado, ExecutorService executor, int generacion) {
        StackPane contenedorImg = new StackPane();
        contenedorImg.setMinSize(ANCHO_MINIATURA, ALTO_MINIATURA);
        contenedorImg.setPrefSize(ANCHO_MINIATURA, ALTO_MINIATURA);
        contenedorImg.setMaxSize(ANCHO_MINIATURA, ALTO_MINIATURA);
        contenedorImg.getStyleClass().add("portada-obra");

        Rectangle clip = new Rectangle(ANCHO_MINIATURA, ALTO_MINIATURA);
        clip.setArcWidth(10);
        clip.setArcHeight(10);
        contenedorImg.setClip(clip);

        Label placeholder = new Label("Cargando…");
        placeholder.getStyleClass().add("texto-atenuado");
        contenedorImg.getChildren().add(placeholder);

        Label titulo = new Label(resultado.title());
        titulo.getStyleClass().add("tarjeta-portada-titulo");
        titulo.setWrapText(true);
        titulo.setTextOverrun(OverrunStyle.ELLIPSIS);
        titulo.setMaxHeight(36);
        titulo.setMaxWidth(ANCHO_MINIATURA);

        Label fuente = new Label(resultado.source());
        fuente.getStyleClass().add("tarjeta-fecha");
        fuente.setTextOverrun(OverrunStyle.ELLIPSIS);
        fuente.setMaxWidth(ANCHO_MINIATURA);

        VBox contenido = new VBox(5, contenedorImg, titulo, fuente);
        contenido.setAlignment(Pos.TOP_LEFT);

        Button tarjeta = new Button();
        tarjeta.setGraphic(contenido);
        tarjeta.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        tarjeta.getStyleClass().add("tarjeta-portada-web");
        tarjeta.setAccessibleText(resultado.title() + ", fuente " + resultado.source());

        tarjeta.setOnMouseClicked(evento -> {
            seleccionarTarjeta(tarjeta, resultado);
            if (evento.getClickCount() == 2) {
                confirmarSeleccion();
            }
        });
        tarjeta.setOnAction(evento -> seleccionarTarjeta(tarjeta, resultado));

        cargarMiniaturaAsync(tarjeta, contenedorImg, placeholder, resultado, executor, generacion);
        return tarjeta;
    }

    private void cargarMiniaturaAsync(
            Button tarjeta,
            StackPane contenedor,
            Label placeholder,
            WebCoverResult resultado,
            ExecutorService executor,
            int generacion) {
        boolean esUrlDirecta = FUENTE_URL_DIRECTA.equals(resultado.source());
        String thumbUrl = resultado.thumbnailUrl();
        String fallbackUrl = resultado.fallbackUrl();
        if ((thumbUrl == null || thumbUrl.isBlank()) && (fallbackUrl == null || fallbackUrl.isBlank())) {
            manejarMiniaturaFallida(tarjeta, placeholder, esUrlDirecta);
            return;
        }

        executor.submit(() -> {
            if (Thread.currentThread().isInterrupted()) {
                return;
            }
            byte[] bytes = null;
            try {
                bytes = searchService.fetchImageBytes(thumbUrl, fallbackUrl);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                bytes = null;
            }

            if (Thread.currentThread().isInterrupted()) {
                return;
            }
            byte[] finalBytes = bytes;
            Platform.runLater(() -> {
                if (cerrado || generacion != generacionBusqueda) {
                    return;
                }
                if (finalBytes == null || finalBytes.length == 0) {
                    manejarMiniaturaFallida(tarjeta, placeholder, esUrlDirecta);
                    return;
                }
                Image imagen = new Image(
                        new ByteArrayInputStream(finalBytes),
                        ANCHO_MINIATURA * 2,
                        ALTO_MINIATURA * 2,
                        true,
                        true);
                if (imagen.isError() || imagen.getWidth() <= 0) {
                    manejarMiniaturaFallida(tarjeta, placeholder, esUrlDirecta);
                    return;
                }
                ImageView vista = new ImageView(imagen);
                vista.setFitWidth(ANCHO_MINIATURA);
                vista.setFitHeight(ALTO_MINIATURA);
                vista.setPreserveRatio(true);
                vista.setSmooth(true);
                contenedor.getChildren().setAll(vista);
            });
        });
    }

    private void manejarMiniaturaFallida(Button tarjeta, Label placeholder, boolean esUrlDirecta) {
        if (esUrlDirecta) {
            placeholder.setText("Sin vista previa");
            return;
        }
        cuadriculaResultados.getChildren().remove(tarjeta);
        if (tarjetaSeleccionada == tarjeta) {
            tarjetaSeleccionada = null;
            resultadoSeleccionado = null;
            botonUsar.setDisable(true);
        }
        actualizarEstadoResultados();
    }

    private void actualizarEstadoResultados() {
        int total = cuadriculaResultados.getChildren().size();
        if (total == 0) {
            mostrarMensajeSinResultados();
        } else if (total == 1) {
            mostrarEstado("1 portada encontrada. Selecciónala y pulsa «Usar portada».", false);
        } else {
            mostrarEstado(total + " portadas encontradas. Selecciona una o haz doble clic.", false);
        }
    }

    private void mostrarMensajeSinResultados() {
        mostrarEstado(
                "No se encontraron portadas para «" + ultimaConsulta
                        + "». Prueba con el título original o en inglés, o pega una URL directa de imagen.",
                false);
    }

    private void seleccionarTarjeta(Button tarjeta, WebCoverResult resultado) {
        if (tarjetaSeleccionada != null) {
            tarjetaSeleccionada.getStyleClass().remove("tarjeta-portada-web-seleccionada");
        }
        tarjetaSeleccionada = tarjeta;
        resultadoSeleccionado = resultado;
        if (!tarjeta.getStyleClass().contains("tarjeta-portada-web-seleccionada")) {
            tarjeta.getStyleClass().add("tarjeta-portada-web-seleccionada");
        }
        botonUsar.setDisable(false);
    }

    private void confirmarSeleccion() {
        if (resultadoSeleccionado == null) {
            return;
        }
        cerrado = true;
        cancelarTrabajoEnCurso();
        resultadoConfirmado = resultadoSeleccionado;
        close();
    }

    private void cerrarDialogo() {
        cerrado = true;
        cancelarTrabajoEnCurso();
        close();
    }

    private void limpiarResultados() {
        cuadriculaResultados.getChildren().clear();
        tarjetaSeleccionada = null;
        resultadoSeleccionado = null;
        botonUsar.setDisable(true);
    }

    private void mostrarEstado(String mensaje, boolean esError) {
        etiquetaEstado.setText(mensaje);
        etiquetaEstado.getStyleClass().removeAll("texto-atenuado", "mensaje-error");
        etiquetaEstado.getStyleClass().add(esError ? "mensaje-error" : "texto-atenuado");
    }

    private ExecutorService crearExecutorMiniaturas() {
        AtomicInteger contador = new AtomicInteger(1);
        return Executors.newFixedThreadPool(HILOS_MINIATURAS, runnable -> {
            Thread hilo = new Thread(runnable, "miniatura-portada-" + contador.getAndIncrement());
            hilo.setDaemon(true);
            return hilo;
        });
    }

    private void cancelarTrabajoEnCurso() {
        if (tareaActual != null) {
            tareaActual.cancel(true);
            tareaActual = null;
        }
        if (executorMiniaturas != null) {
            executorMiniaturas.shutdownNow();
            executorMiniaturas = null;
        }
    }
}
