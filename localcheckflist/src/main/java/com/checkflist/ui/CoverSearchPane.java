package com.checkflist.ui;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import com.checkflist.model.ArtworkType;
import com.checkflist.service.CoverSearchService;
import com.checkflist.service.WebCoverResult;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

/**
 * Panel integrado en la columna izquierda del formulario de obra para buscar
 * portadas en internet (o pegar una URL directa) y previsualizar miniaturas de
 * forma asíncrona sin abrir una ventana modal.
 */
public class CoverSearchPane extends VBox {

    private static final double ANCHO_MINIATURA = 98;
    private static final double ALTO_MINIATURA = 142;
    private static final int HILOS_MINIATURAS = 4;
    private static final String FUENTE_URL_DIRECTA = "URL directa";

    private final CoverSearchService searchService;
    private final BiConsumer<WebCoverResult, Image> alSeleccionar;

    private final TextField campoBusqueda = new TextField();
    private final Button botonBuscar = new Button("Buscar");
    private final Label etiquetaEstado = new Label();
    private final FlowPane cuadriculaResultados = new FlowPane(8, 8);

    private ArtworkType artworkType = ArtworkType.FILM;
    private Task<List<WebCoverResult>> tareaActual;
    private ExecutorService executorMiniaturas;
    private int generacionBusqueda;
    private String ultimaConsulta = "";
    private Button tarjetaSeleccionada;

    /**
     * Crea el panel de búsqueda integrada, inicialmente oculto.
     *
     * @param searchService servicio público de búsqueda de portadas
     * @param alSeleccionar callback invocado al elegir una miniatura
     */
    public CoverSearchPane(
            CoverSearchService searchService,
            BiConsumer<WebCoverResult, Image> alSeleccionar) {
        super(8);
        this.searchService = Objects.requireNonNull(searchService, "El servicio de búsqueda es obligatorio");
        this.alSeleccionar = Objects.requireNonNull(alSeleccionar, "El callback de selección es obligatorio");

        getStyleClass().addAll("formulario-panel", "panel-busqueda-web-integrado");
        setVisible(false);
        setManaged(false);
        setMinHeight(0);

        construirEstructura();
    }

    private void construirEstructura() {
        Label titulo = new Label("Buscar en internet");
        titulo.getStyleClass().add("subtitulo-seccion");
        titulo.setMinWidth(0);

        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        Button botonCerrar = new Button("Cerrar");
        botonCerrar.getStyleClass().add("boton-item-editar");
        botonCerrar.setMinWidth(Region.USE_PREF_SIZE);
        botonCerrar.setAccessibleText("Cerrar búsqueda de portadas");
        botonCerrar.setOnAction(evento -> cerrar());

        HBox cabecera = new HBox(8, titulo, espaciador, botonCerrar);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        campoBusqueda.setPromptText("Título o URL de imagen");
        campoBusqueda.setAccessibleText("Buscar portada por título o URL");
        campoBusqueda.setOnAction(evento -> ejecutarBusqueda());
        HBox.setHgrow(campoBusqueda, Priority.ALWAYS);

        botonBuscar.getStyleClass().add("boton-principal");
        botonBuscar.setMinWidth(Region.USE_PREF_SIZE);
        botonBuscar.setOnAction(evento -> ejecutarBusqueda());

        HBox filaBusqueda = new HBox(6, campoBusqueda, botonBuscar);
        filaBusqueda.setAlignment(Pos.CENTER_LEFT);

        etiquetaEstado.setWrapText(true);
        etiquetaEstado.getStyleClass().add("texto-atenuado");

        cuadriculaResultados.setAlignment(Pos.TOP_CENTER);
        cuadriculaResultados.getStyleClass().add("cuadricula-portadas-integrada");

        ScrollPane scroll = new ScrollPane(cuadriculaResultados);
        scroll.setFitToWidth(true);
        scroll.setFocusTraversable(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("zona-desplazamiento");
        scroll.setMinHeight(120);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        getChildren().addAll(cabecera, filaBusqueda, etiquetaEstado, scroll);
    }

    /** Abre el panel y lanza automáticamente la búsqueda si hay texto inicial. */
    public void abrir(ArtworkType tipo, String consultaInicial) {
        this.artworkType = tipo == null ? ArtworkType.FILM : tipo;
        String texto = consultaInicial == null ? "" : consultaInicial.trim();
        campoBusqueda.setText(texto);

        setVisible(true);
        setManaged(true);

        if (!texto.isEmpty()) {
            ejecutarBusqueda();
        } else {
            cancelar();
            limpiarResultados();
            mostrarEstado("Escribe un título o pega una URL de imagen.", false);
            campoBusqueda.requestFocus();
        }
    }

    /** Actualiza el tipo de obra usado en futuras búsquedas sin cerrar el panel. */
    public void setArtworkType(ArtworkType tipo) {
        this.artworkType = tipo == null ? ArtworkType.FILM : tipo;
    }

    /** Cierra el panel y detiene cualquier petición de red o carga de miniaturas. */
    public void cerrar() {
        cancelar();
        setVisible(false);
        setManaged(false);
    }

    /** Indica si el panel integrado de búsqueda está visible. */
    public boolean estaAbierto() {
        return isVisible();
    }

    /** Cancela tareas de búsqueda y descargas de miniaturas en curso. */
    public void cancelar() {
        generacionBusqueda++;
        if (tareaActual != null) {
            tareaActual.cancel(true);
            tareaActual = null;
        }
        if (executorMiniaturas != null) {
            executorMiniaturas.shutdownNow();
            executorMiniaturas = null;
        }
        botonBuscar.setDisable(false);
    }

    private void ejecutarBusqueda() {
        String consulta = campoBusqueda.getText();
        if (consulta == null || consulta.isBlank()) {
            mostrarEstado("Escribe un título o pega una URL de imagen.", true);
            campoBusqueda.requestFocus();
            return;
        }

        ultimaConsulta = consulta.trim();
        cancelar();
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
            if (tareaActual != tarea || generacion != generacionBusqueda) {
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
            if (tareaActual != tarea || generacion != generacionBusqueda) {
                return;
            }
            botonBuscar.setDisable(false);
            mostrarEstado("No se pudo conectar. Revisa tu conexión o pega una URL directa.", true);
        });

        Thread hilo = new Thread(tarea, "busqueda-portadas-panel");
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
        clip.setArcWidth(8);
        clip.setArcHeight(8);
        contenedorImg.setClip(clip);

        Label placeholder = new Label("Cargando…");
        placeholder.getStyleClass().add("texto-atenuado");
        contenedorImg.getChildren().add(placeholder);

        Label titulo = new Label(resultado.title());
        titulo.getStyleClass().add("tarjeta-portada-titulo");
        titulo.setWrapText(true);
        titulo.setTextOverrun(OverrunStyle.ELLIPSIS);
        titulo.setMaxHeight(32);
        titulo.setMaxWidth(ANCHO_MINIATURA);

        Label fuente = new Label(resultado.source());
        fuente.getStyleClass().add("texto-secundario");
        fuente.setTextOverrun(OverrunStyle.ELLIPSIS);
        fuente.setMaxWidth(ANCHO_MINIATURA);

        VBox contenido = new VBox(4, contenedorImg, titulo, fuente);
        contenido.setAlignment(Pos.TOP_LEFT);

        Button tarjeta = new Button();
        tarjeta.setGraphic(contenido);
        tarjeta.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        tarjeta.getStyleClass().add("tarjeta-portada-web");
        tarjeta.setAccessibleText(resultado.title() + ", fuente " + resultado.source());

        Image[] imagenCargada = new Image[1];
        tarjeta.setOnAction(evento -> {
            seleccionarTarjeta(tarjeta);
            alSeleccionar.accept(resultado, imagenCargada[0]);
        });

        cargarMiniaturaAsync(tarjeta, contenedorImg, placeholder, resultado, executor, generacion, imagenCargada);
        return tarjeta;
    }

    private void cargarMiniaturaAsync(
            Button tarjeta,
            StackPane contenedor,
            Label placeholder,
            WebCoverResult resultado,
            ExecutorService executor,
            int generacion,
            Image[] imagenCargada) {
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
                if (generacion != generacionBusqueda) {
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
                imagenCargada[0] = imagen;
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
        }
        actualizarEstadoResultados();
    }

    private void actualizarEstadoResultados() {
        int total = cuadriculaResultados.getChildren().size();
        if (total == 0) {
            mostrarMensajeSinResultados();
        } else if (total == 1) {
            mostrarEstado("1 resultado. Pulsa la portada para seleccionarla.", false);
        } else {
            mostrarEstado(total + " resultados. Pulsa una portada para seleccionarla.", false);
        }
    }

    private void mostrarMensajeSinResultados() {
        mostrarEstado("No se encontraron portadas para «" + ultimaConsulta + "». Prueba otro título o una URL.", false);
    }

    private void seleccionarTarjeta(Button tarjeta) {
        if (tarjetaSeleccionada != null) {
            tarjetaSeleccionada.getStyleClass().remove("tarjeta-portada-web-seleccionada");
        }
        tarjetaSeleccionada = tarjeta;
        if (!tarjeta.getStyleClass().contains("tarjeta-portada-web-seleccionada")) {
            tarjeta.getStyleClass().add("tarjeta-portada-web-seleccionada");
        }
    }

    private void limpiarResultados() {
        cuadriculaResultados.getChildren().clear();
        tarjetaSeleccionada = null;
    }

    private void mostrarEstado(String mensaje, boolean esError) {
        etiquetaEstado.setText(mensaje);
        etiquetaEstado.getStyleClass().removeAll("texto-atenuado", "mensaje-error");
        etiquetaEstado.getStyleClass().add(esError ? "mensaje-error" : "texto-atenuado");
    }

    private ExecutorService crearExecutorMiniaturas() {
        AtomicInteger contador = new AtomicInteger(1);
        return Executors.newFixedThreadPool(HILOS_MINIATURAS, runnable -> {
            Thread hilo = new Thread(runnable, "miniatura-portada-panel-" + contador.getAndIncrement());
            hilo.setDaemon(true);
            return hilo;
        });
    }
}
